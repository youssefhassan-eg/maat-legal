package com.maat.legal.record

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Turns a recording into samples the denoiser can read, and writes the result back out.
 *
 * Recordings are AAC in an MP4 container (mono, 48 kHz). A fifteen-minute recording is far too large
 * to hold in memory as floats, so everything streams through a temporary PCM file on disk:decode to
 * 16-bit samples, denoise frame by frame, encode back to AAC. Both directions use the platform
 * codecs, so no new decoder ships in the app.
 */
object AudioCodec {

    /** A codec that does nothing at all for this long is stuck: the pass gives up instead of spinning. */
    private const val STALL_NS = 15_000_000_000L

    class Pcm(val file: File, val sampleRate: Int, val frames: Long)

    /** Decodes the first audio track of [source] to a temporary mono 16-bit PCM file. */
    fun decodeToPcm(source: File, target: File, beat: () -> Unit = {}): Pcm? {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var out: DataOutputStream? = null
        try {
            extractor.setDataSource(source.absolutePath)
            var track = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) { track = i; format = f; break }
            }
            if (track < 0 || format == null) return null
            extractor.selectTrack(track)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1

            val codec = MediaCodec.createDecoderByType(mime)
            decoder = codec
            codec.configure(format, null, null, 0)
            codec.start()

            val stream = DataOutputStream(BufferedOutputStream(target.outputStream(), 1 shl 16))
            out = stream
            var frames = 0L
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var lastActivity = System.nanoTime()
            while (!outputDone) {
                if (System.nanoTime() - lastActivity > STALL_NS) throw java.io.IOException("decoder stalled")
                // Input goes in whenever the codec has room. A decoder may swallow several input
                // blocks before it produces output (priming), so waiting for one output per input
                // would stop feeding it and spin forever.
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val buf = codec.getInputBuffer(inIndex)!!
                        val size = extractor.readSampleData(buf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                        lastActivity = System.nanoTime(); beat()
                    }
                }
                val outIndex = codec.dequeueOutputBuffer(info, 10_000)
                if (outIndex >= 0) {
                    lastActivity = System.nanoTime(); beat()
                    if (info.size > 0) {
                        val buf = codec.getOutputBuffer(outIndex)!!
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        val shorts = buf.order(ByteOrder.nativeOrder()).asShortBuffer()
                        val n = shorts.remaining()
                        val step = if (channels > 1) channels else 1
                        var i = 0
                        while (i < n) {
                            stream.writeShort(shorts.get(i).toInt())
                            frames++
                            i += step
                        }
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone =true
                }
            }
            stream.flush()
            stream.close()
            out = null
            if (frames == 0L) return null
            return Pcm(target, sampleRate, frames)
        } catch (e: Throwable) {
            return null
        } finally {
            try { out?.close() } catch (e: Throwable) { }
            try { decoder?.stop() } catch (e: Throwable) { }
            try { decoder?.release() } catch (e: Throwable) { }
            try { extractor.release() } catch (e: Throwable) { }
        }
    }

    /** Reads [frames] 16-bit samples from a PCM file as floats in -1..1. */
    fun readFrames(input: DataInputStream, frames: Int): FloatArray? {
        val floats = FloatArray(frames)
        var read = 0
        while (read < frames) {
            val v = try { input.readShort() } catch (e: Throwable) { return null }
            floats[read++] = v / 32768f
        }
        return floats
    }

    fun openPcm(file: File): DataInputStream =DataInputStream(BufferedInputStream(file.inputStream(), 1 shl 16))

    /** Writes mono floats into an open PCM file. */
    fun writePcm(out: DataOutputStream, samples: FloatArray, count: Int) {
        for (i in 0 until count) {
            val v = (samples[i].coerceIn(-1f, 1f) * 32767f).toInt()
            out.writeShort(v)
        }
    }

    /** Encodes a 16-bit PCM file to an AAC .m4a file. Returns false when the platform encoder refuses. */
    fun encodePcm(pcm: File, frames: Long, sampleRate: Int, target: File, beat: () -> Unit ={}): Boolean {
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var input: DataInputStream? = null
        var track = -1
        var muxerStarted = false
        var ok = false
        try {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32768)
            }
            val c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec = c
            c.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            c.start()
            val m = MediaMuxer(target.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = m
            val src = openPcm(pcm)
            input = src
            val info = MediaCodec.BufferInfo()
            var offset = 0L
            var inputDone = false
            var outputDone = false
            val chunk = 2048
            val bytes = ByteBuffer.allocateDirect(chunk * 2).order(ByteOrder.nativeOrder())
            var lastActivity = System.nanoTime()
            while (!outputDone) {
                if (System.nanoTime() - lastActivity > STALL_NS) throw java.io.IOException("encoder stalled")
                if (!inputDone) {
                    val inIndex = c.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val buf = c.getInputBuffer(inIndex)!!
                        buf.clear()
                        if (offset >= frames) {
                            c.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val want = minOf(chunk.toLong(), frames - offset).toInt()
                            bytes.clear()
                            var got = 0
                            while (got < want) {
                                // A negative sample is ordinary audio; only the end of the file stops the copy.
                                val v: Short = try { src.readShort() } catch (e:java.io.EOFException) { break }
                                bytes.putShort(v)
                                got++
                            }
                            if (got == 0) {
                                c.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                bytes.flip()
                                buf.clear()
                                buf.put(bytes)
                                val pts = (offset * 1_000_000L) / sampleRate
                                c.queueInputBuffer(inIndex, 0, got * 2, pts, 0)
                                offset += got
                            }
                            lastActivity = System.nanoTime(); beat()
                        }
                    }
                }
                val outIndex = c.dequeueOutputBuffer(info, 10_000)
                if (outIndex != MediaCodec.INFO_TRY_AGAIN_LATER) { lastActivity =System.nanoTime(); beat() }
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = m.addTrack(c.outputFormat)
                    m.start()
                    muxerStarted = true
                } else if (outIndex >= 0) {
                    val buf = c.getOutputBuffer(outIndex)!!
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) {
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        if (muxerStarted) m.writeSampleData(track, buf, info)
                    }
                    c.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone =true
                }
            }
            ok = true
        } catch (e: Throwable) {
            try { target.delete() } catch (x: Throwable) { }
            return false
        } finally {
            try { input?.close() } catch (e: Throwable) { }
            try { codec?.stop() } catch (e: Throwable) { }
            try { codec?.release() } catch (e: Throwable) { }
            try { if (muxerStarted) muxer?.stop() } catch (e: Throwable) { }
            try { muxer?.release() } catch (e: Throwable) { }
        }
        // الحجم بيتقاس بعد ما stop() بيكتب ترويسة الملف، وإلا ممكن نقول نجح لملف تالف.
        // Size is measured after stop() writes the file header; otherwise a corrupt file can look good.
        return ok && target.length() > 0L
    }
}
