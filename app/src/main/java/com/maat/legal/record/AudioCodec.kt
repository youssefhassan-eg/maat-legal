package com.maat.legal.record

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.IOException
import java.nio.ByteOrder

/**
 * Turns a recording into samples the denoiser can read, and writes the cleaned samples back out.
 *
 * الطرفين تدفّق مباشر: الديكودر بيسلّم فريم على الطلب، والموديل بينقّيه، والإنكودر بيكتبه في الملف
 * المضغوط على طول. مفيش ملف PCM وسيط على القرص خلاص، وده اللي كان بيكتب ٨٦ ميجا دخل و٨٦ ميجا خرج
 * في الكاش لتسجيل ربع ساعة.
 *
 * Both ends stream: the decoder hands out one frame on request, the model cleans it, and the encoder
 * writes it straight into the compressed file. There is no intermediate PCM file on disk any more,
 * and that is what used to put 86 MB in and 86 MB out in the cache for a fifteen-minute recording.
 *
 * Recordings are AAC in an MP4 container (mono, 48 kHz). Both directions use the platform codecs, so
 * no new decoder ships in the app, and the samples the model sees are exactly the same ones it saw
 * when the audio went through a file: same 16-bit conversion, same mono downmix, same frame sizes.
 */
object AudioCodec {

    /** A codec that does nothing at all for this long is stuck: the pass gives up instead of spinning. */
    private const val STALL_NS = 15_000_000_000L

    /** أكبر بلوك بيتاخد في مرة واحدة من العيّنات ويتبعت للإنكودر. */
    /** The largest block of samples taken in one go and handed to the encoder. */
    private const val MAX_BLOCK_SAMPLES = 2048

    /**
     * The first audio track of a recording, read as frames of mono samples on demand.
     *
     * The decoder is fed and drained a little at a time, only as frames are asked for, so at most one
     * frame of audio is ever held in memory and nothing is written to disk.
     */
    class Reader(source: File, private val beat: () -> Unit = {}) : AutoCloseable {

        private val extractor = MediaExtractor()
        private var decoder: MediaCodec? = null
        private val channels: Int
        private var pending = ShortArray(0)
        private var pendingCount = 0
        private var inputDone = false
        private var outputDone = false
        private var lastActivity = System.nanoTime()
        private val info = MediaCodec.BufferInfo()

        /** The recording's own sample rate, which is also the rate the model runs at. */
        val sampleRate: Int

        /** The length the container declares, or 0 when it does not say. Used for the progress bar only. */
        val totalFrames: Long

        init {
            extractor.setDataSource(source.absolutePath)
            val track = firstAudioTrack(extractor)
            if (track < 0) throw IOException("no audio track")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1
            val us = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
            totalFrames = if (us > 0L) us * sampleRate / 1_000_000L else 0L
            val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            decoder = codec
            codec.configure(format, null, null, 0)
            codec.start()
        }

        /** The index of the file's first audio track, or -1 when it has none. */
        private fun firstAudioTrack(from: MediaExtractor): Int {
            for (i in 0 until from.trackCount) {
                val mime = from.getTrackFormat(i).getString(MediaFormat.KEY_MIME)
                if (mime != null && mime.startsWith("audio/")) return i
            }
            return -1
        }

        /**
         * The next [frames] mono samples as floats in -1..1, or null at the end of the recording. The
         * very last chunk can be shorter than [frames].
         */
        fun read(frames: Int): FloatArray? {
            if (frames <= 0) return null
            while (pendingCount < frames && !outputDone) step()
            if (pendingCount == 0) return null
            val count = if (pendingCount < frames) pendingCount else frames
            val out = FloatArray(count)
            for (i in 0 until count) out[i] = pending[i] / 32768f
            val left = pendingCount - count
            if (left > 0) System.arraycopy(pending, count, pending, 0, left)
            pendingCount = left
            return out
        }

        /** One small turn of the decoder: put a block in when it has room, take what it produced. */
        private fun step() {
            if (System.nanoTime() - lastActivity > STALL_NS) throw IOException("decoder stalled")
            val codec = decoder ?: throw IOException("no decoder")
            // Input goes in whenever the codec has room. A decoder may swallow several input blocks
            // before it produces output (priming), so waiting for one output per input would stop
            // feeding it and spin forever.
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
                    val stride = if (channels > 1) channels else 1
                    ensure(pendingCount + (n / stride) + 1)
                    var i = 0
                    while (i < n) {
                        pending[pendingCount++] = shorts.get(i)
                        i += stride
                    }
                }
                codec.releaseOutputBuffer(outIndex, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
            }
        }

        private fun ensure(size: Int) {
            if (size <= pending.size) return
            var cap = if (pending.size == 0) 1024 else pending.size
            while (cap < size) cap *= 2
            pending = pending.copyOf(cap)
        }

        override fun close() {
            val codec = decoder
            decoder = null
            quietly { codec?.stop() }
            quietly { codec?.release() }
            quietly { extractor.release() }
        }
    }

    /**
     * The cleaned audio, written straight into an AAC .m4a file as the samples arrive.
     *
     * [write] takes floats from the model, queues them in the encoder, and muxes whatever the encoder
     * produces. [finish] ends the stream and closes the file; [close] gives up and leaves no usable
     * file behind.
     */
    class Writer(private val target: File, private val sampleRate: Int, private val beat: () -> Unit = {}) : AutoCloseable {

        /**
         * العيّنات اللي دخلت الإنكودر فعلًا. الصفر معناه مفيش صوت، مهما كان حجم الملف اللي على القرص.
         *
         * The samples that really went into the encoder. Zero means there is no audio, whatever the
         * size of the file on disk.
         */
        var samplesWritten: Long = 0L; private set

        private var codec: MediaCodec? = null
        private var muxer: MediaMuxer? = null
        private var track = -1
        private var muxerStarted = false
        private var written = 0L
        private var outputDone = false
        private var lastActivity = System.nanoTime()
        private val info = MediaCodec.BufferInfo()

        init {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32768)
            }
            val c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec = c
            c.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            c.start()
            muxer = MediaMuxer(target.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        }

        /** Queues [count] samples. Throws when the encoder stops answering. */
        fun write(samples: FloatArray, count: Int) {
            var i = 0
            while (i < count) {
                if (System.nanoTime() - lastActivity > STALL_NS) throw IOException("encoder stalled")
                val codec = codec ?: throw IOException("no encoder")
                val inIndex = codec.dequeueInputBuffer(10_000)
                if (inIndex >= 0) {
                    val buf = codec.getInputBuffer(inIndex)!!
                    buf.clear()
                    val shorts = buf.order(ByteOrder.nativeOrder()).asShortBuffer()
                    var n = 0
                    // نفس حجم البلوك اللي المسار القديم كان بيبعته للإنكودر، عشان ما يتغيرش أي حاجة في
                    // طريقة تعامل الإنكودر مع الصوت.
                    // The same block size the old path handed the encoder, so nothing about the way the
                    // encoder handles the audio changes.
                    val room = minOf(shorts.capacity(), MAX_BLOCK_SAMPLES)
                    while (n < room && i < count) {
                        shorts.put((samples[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort())
                        i++
                        n++
                    }
                    val pts = written * 1_000_000L / sampleRate
                    codec.queueInputBuffer(inIndex, 0, n * 2, pts, 0)
                    written += n
                    samplesWritten = written
                    lastActivity = System.nanoTime(); beat()
                }
                // Output is taken after every block, so the encoder never sits full while we wait.
                drain(0)
            }
        }

        /** Ends the stream, closes the file, and says whether what landed on disk is usable. */
        fun finish(): Boolean {
            var ok = false
            try {
                val codec = codec ?: return false
                var ended = false
                val deadline = System.nanoTime() + STALL_NS
                while (!ended) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        ended = true
                    }
                    drain(10_000)
                    if (System.nanoTime() > deadline) throw IOException("encoder stalled")
                }
                while (!outputDone) {
                    drain(10_000)
                    if (System.nanoTime() - lastActivity > STALL_NS) throw IOException("encoder stalled")
                }
                ok = true
            } catch (e: Throwable) {
                ok = false
            } finally {
                val c = codec
                val m = muxer
                codec = null
                muxer = null
                quietly { c?.stop() }
                quietly { c?.release() }
                if (muxerStarted) quietly { m?.stop() }
                quietly { m?.release() }
            }
            // الحجم بيتقاس بعد ما stop() بيكتب ترويسة الملف، وإلا ممكن نقول نجح لملف تالف. والملف
            // اللي فيه ترويسة بس طوله أكبر من صفر، فهو مش دليل على صوت: العيّنات هي الدليل.
            // Size is measured after stop() writes the file header; otherwise a corrupt file can look
            // good. A header-only file is still longer than zero bytes, so the sample count, not the
            // length, is what says there is audio in it.
            return ok && written > 0L && target.length() > 0L
        }

        /** Takes whatever the encoder has ready. [timeoutUs] 0 means "do not wait". */
        private fun drain(timeoutUs: Long) {
            val codec = codec ?: return
            while (true) {
                val outIndex = codec.dequeueOutputBuffer(info, timeoutUs)
                if (outIndex == MediaCodec.INFO_TRY_AGAIN_LATER) return
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    startMuxer(codec)
                } else if (outIndex >= 0 && writeOutput(codec, outIndex)) {
                    return
                }
                // أي كود سالب تاني (INFO_OUTPUT_BUFFERS_CHANGED) مالوش شغل هنا: بنسأل تاني.
                // Any other negative code (INFO_OUTPUT_BUFFERS_CHANGED) has no work here: ask again.
            }
        }

        /** Starts the muxer on the format the encoder chose. */
        private fun startMuxer(codec: MediaCodec) {
            val m = muxer ?: return
            track = m.addTrack(codec.outputFormat)
            m.start()
            muxerStarted = true
        }

        /** Muxes one encoded buffer, and says whether it was the end of the stream. */
        private fun writeOutput(codec: MediaCodec, index: Int): Boolean {
            lastActivity = System.nanoTime(); beat()
            val buf = codec.getOutputBuffer(index)!!
            if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) {
                buf.position(info.offset)
                buf.limit(info.offset + info.size)
                if (muxerStarted) muxer?.writeSampleData(track, buf, info)
            }
            codec.releaseOutputBuffer(index, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM == 0) return false
            outputDone = true
            return true
        }

        override fun close() {
            val c = codec
            val m = muxer
            codec = null
            muxer = null
            quietly { c?.stop() }
            quietly { c?.release() }
            quietly { m?.release() }
        }
    }
}
