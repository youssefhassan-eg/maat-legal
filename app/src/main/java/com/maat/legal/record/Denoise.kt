package com.maat.legal.record

import android.content.Context
import java.io.File

/**
 * The on-device denoise pass that runs after a recording is saved.
 *
 * الشغل الصوتي نفسه في [DenoiseEngine]، والملف ده بيمسك الخيط والمراقبة: التنقية بتشتغل على خيط
 * لوحده أولوية واطية، ومراقب بيوقفها لو سكتت.
 *
 * The audio work itself lives in [DenoiseEngine]; this file holds the thread and the watchdog. The
 * pass never touches the audio thread: it reads the finished file on its own low-priority thread and
 * writes a second file next to the original. The raw recording is always kept, so the user can undo,
 * and the app can always fall back to it.
 */
class DenoisePass(
    context: Context,
    private val engine: DenoiseEngine = SherpaDenoiseEngine(context)
) {

    /** Set when the pass could not run, in plain words for the log and the screen. */
    var lastError: String? = null; private set

    /** How far the pass has got, 0..100. Read from any thread while [run] works. */
    @Volatile var progress: Int = 0; private set

    private var thread: Thread? = null

    /** Last time any stage showed a sign of life. The watchdog gives up when it goes quiet. */
    @Volatile private var lastBeat = System.nanoTime()
    @Volatile private var abandoned = false
    private fun beat() { lastBeat = System.nanoTime() }

    /** The denoised copy that belongs to [raw], if one was made. */
    fun cleanFileFor(raw: File): File = File(raw.parentFile, raw.nameWithoutExtension + "_clean.m4a")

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
            val target = cleanFileFor(raw)
            try {
                val error = engine.process(
                    raw, target, attenuationLimitDb,
                    { pct -> progress = pct; onProgress(pct) },
                    { beat() }
                )
                lastError = error
                if (error != null) {
                    try { target.delete() } catch (e: Throwable) { }
                    finish(null)
                } else {
                    progress = 100
                    finish(target)
                }
            } catch (e: Throwable) {
                if (lastError == null) lastError = e.javaClass.simpleName + ": " + (e.message ?: "")
                finish(null)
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
