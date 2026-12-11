package com.maat.legal.record

import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineSpeechDenoiserDpdfNetModelConfig
import com.k2fsa.sherpa.onnx.OfflineSpeechDenoiserModelConfig
import com.k2fsa.sherpa.onnx.OnlineSpeechDenoiser
import com.k2fsa.sherpa.onnx.OnlineSpeechDenoiserConfig
import java.io.BufferedOutputStream
import java.io.DataOutputStream
import java.io.File

/**
 * The on-device denoise pass that runs after a recording is saved.
 *
 * The model is DPDFNet2 at 48 kHz (high resolution), run through sherpa-onnx on the phone itself.
 * Nothing leaves the device and nothing is uploaded. The pass never touches the audio thread:it
 * reads the finished file on its own low-priority thread, streams it through the model in frames,
 * and writes a second file next to the original. The raw recording is always kept, so the user can
 * undo, and the app can always fall back to it.
 */
class DenoisePass(private val context: Context) {

    /** Set when the pass could not run, in plain words for the log and the screen. */
    var lastError: String? = null; private set

    /** How far the pass has got, 0..100. Read from any thread while [run] works. */
    @Volatile var progress: Int = 0; private set

    private var thread: Thread? = null

    /** Last time any stage showed a sign of life. The watchdog gives up when it goes quiet.*/
    @Volatile private var lastBeat = System.nanoTime()
    @Volatile private var abandoned = false
    private fun beat() { lastBeat = System.nanoTime() }

    /** The denoised copy that belongs to [raw], if one was made. */
    fun cleanFileFor(raw: File): File = File(raw.parentFile, raw.nameWithoutExtension +"_clean.m4a")

    fun isRunning(): Boolean = !abandoned && thread?.let { it.isAlive } == true

    /**
     * Denoises [raw] into a sibling file. [onProgress] is called from the worker thread with a
     * percentage, a handful of times. [onDone] is called once, from the worker thread, with the
     * denoised file, or null when the pass could not finish.
     */
    fun run(raw: File, attenuationLimitDb: Float, onProgress: (Int) -> Unit, onDone: (File?) -> Unit) {
        if (isRunning()) return
        progress = 0
        lastError = null
        abandoned = false
        beat()
        // onDone is delivered exactly once, whether the worker finishes or the watchdog gives up.
        val finished = java.util.concurrent.atomic.AtomicBoolean(false)
        val finish: (File?) -> Unit = { f -> if (finished.compareAndSet(false, true)) onDone(f) }
        val t = Thread({
            // ملفات مؤقتة باسم خاص بكل عملية، عشان عملية قديمة انتهت مهلتها ما تدخلش في اللي بعدها.
            // Temp files named per run, so a run that timed out cannot collide with the next one.
            val stamp = System.nanoTime()
            val inPcm = File(context.cacheDir, "denoise_in_$stamp.pcm")
            val outPcm = File(context.cacheDir, "denoise_out_$stamp.pcm")
            var denoiser: OnlineSpeechDenoiser? = null
            var outStream: DataOutputStream? = null
            try {
                onProgress(0)
                val pcm = AudioCodec.decodeToPcm(raw, inPcm) { beat() }
                if (pcm == null) {
                    lastError = "DECODE_FAILED"
                    finish(null)
                    return@Thread
                }
                // النموذج بيتنزّل عند الطلب (DenoiseModel)، فلو مش موجود التنقية بتقول إنها فشلت
                // والتسجيل الأصل بيفضل زي ما هو.
                // The model is downloaded on demand (DenoiseModel), so when it is missing the pass
                // reports a failure and the raw recording stays exactly as it was.
                val modelFile = DenoiseModel.file(context)
                if (!DenoiseModel.isReady(context)) {
                    lastError = "MODEL_MISSING"
                    finish(null)
                    return@Thread
                }
                val config = OnlineSpeechDenoiserConfig(
                    model = OfflineSpeechDenoiserModelConfig(
                        dpdfnet = OfflineSpeechDenoiserDpdfNetModelConfig(
                            model = modelFile.absolutePath,
                            attenuationLimitDb = attenuationLimitDb
                        ),
                        numThreads = 2,
                        debug = false,
                        provider = "cpu"
                    )
                )
                // assetManager = null: sherpa بيقرا النموذج من المسار اللي في الكونفيج بدل الأصول.
                // assetManager = null: sherpa reads the model from the path in the config, not assets.
                val d = OnlineSpeechDenoiser(null, config)
                denoiser = d
                val frame = if (d.frameShiftInSamples > 0) d.frameShiftInSamples else 512
                val source = AudioCodec.openPcm(pcm.file)
                val sink = DataOutputStream(BufferedOutputStream(outPcm.outputStream(), 1 shl 16))
                outStream = sink
                var done = 0L
                var outFrames = 0L
                var lastPct = 0
                while (done < pcm.frames) {
                    val want = minOf(frame.toLong(), pcm.frames - done).toInt()
                    val chunk = AudioCodec.readFrames(source, want)
                    if (chunk == null) break
                    beat()
                    val piece = d.run(chunk, pcm.sampleRate)
                    beat()
                    AudioCodec.writePcm(sink, piece.samples, piece.samples.size)
                    outFrames += piece.samples.size
                    done += want
                    val pct = ((done * 100L) / pcm.frames).toInt().coerceIn(0, 99)
                    if (pct >= lastPct + 10) { lastPct = pct; progress = pct; onProgress(pct) }
                }
                try { source.close() } catch (e: Throwable) { }
                val tail = d.flush()
                if (tail.samples.isNotEmpty()) {
                    AudioCodec.writePcm(sink, tail.samples, tail.samples.size)
                    outFrames += tail.samples.size
                }
                sink.flush()
                sink.close()
                outStream = null

                val target = cleanFileFor(raw)
                if (outFrames == 0L || !AudioCodec.encodePcm(outPcm, outFrames, pcm.sampleRate, target) { beat() }) {
                    lastError = "ENCODE_FAILED"
                    finish(null)
                    return@Thread
                }
                progress = 100
                onProgress(100)
                finish(target)
            } catch (e: Throwable) {
                if (lastError == null) lastError = e.javaClass.simpleName + ": " + (e.message ?: "")
                finish(null)
            } finally {
                try { outStream?.close() } catch (e: Throwable) { }
                try { denoiser?.release() } catch (e: Throwable) { }
                try { inPcm.delete() } catch (e: Throwable) { }
                try { outPcm.delete() } catch (e: Throwable) { }
            }
        }, "maat-denoise")
        t.priority = Thread.MIN_PRIORITY + 2
        thread = t
        t.start()
        // Watchdog: a stage that shows no sign of life for this long is stuck (a codec or the model
        // that never answers). The pass is abandoned, the raw recording stays as it was, and the
        // screen is told it failed instead of showing a bar that never moves.
        val dog = Thread({
            while (t.isAlive && !finished.get()) {
                try { Thread.sleep(2000) } catch (e: InterruptedException) { return@Thread }
                if (System.nanoTime() - lastBeat > STUCK_NS) {
                    lastError = "TIMEOUT"
                    abandoned = true
                    try { t.interrupt() } catch (e: Throwable) { }
                    finish(null)
                    return@Thread
                }
            }
        }, "maat-denoise-watch")
        dog.isDaemon = true
        dog.start()
    }

    companion object {
        /** No sign of life for this long means stuck. One model step on a slow phone is far shorter. */
        const val STUCK_NS = 60_000_000_000L

        /**
         * How much of the removed noise is allowed back in. 0 is the model's own choice; 12 dB keeps
         * a little room tone so speech does not sound like it was recorded in a vacuum.
         */
        const val ATTENUATION_LIMIT_DB = 0f
        const val ATTENUATION_LIMIT_DB_SOFT = 12f
    }
}
