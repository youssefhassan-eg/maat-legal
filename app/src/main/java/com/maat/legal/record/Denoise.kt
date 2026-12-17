package com.maat.legal.record

import android.content.Context
import java.io.File

/**
 * The on-device denoise pass that runs after a recording is saved.
 *
 * الشغل الصوتي نفسه في [DenoiseEngine]، والملف ده بيمسك التتابع: worker واحد بيشتغل على تسجيل واحد
 * في المرة، والباقي بيستنى دوره في [DenoiseQueue]. التسجيل اللي بيدخل وهو التاني بيتقال له إنه في
 * الطابور، وبيتنقّى لوحده بعد اللي قبله، ومحدش بيرجع بصمت خلاص.
 *
 * The audio work itself lives in [DenoiseEngine]; this file holds the turn-taking: one worker cleans
 * one recording at a time and the rest wait their turn in [DenoiseQueue]. A recording that arrives
 * while another is being cleaned is told it is in the queue and is cleaned by itself after it. No
 * request comes back silently any more.
 *
 * The pass never touches the audio thread: it reads the finished file on its own low-priority
 * thread and writes a second file next to the original. The raw recording is always kept, so the user
 * can undo, and the app can always fall back to it.
 */
class DenoisePass(
    context: Context,
    private val engine: DenoiseEngine = SherpaDenoiseEngine(context)
) {

    /** Set when the pass could not run, in plain words for the log and the screen. */
    var lastError: String? = null; private set

    /** How far the pass has got, 0..100. Read from any thread while the worker runs. */
    @Volatile var progress: Int = 0; private set

    private val queue = DenoiseQueue()

    /** Last time any stage showed a sign of life. The watchdog gives up when it goes quiet. */
    @Volatile private var lastBeat = System.nanoTime()

    private fun beat() { lastBeat = System.nanoTime() }

    /** The denoised copy that belongs to [raw], if one was made. */
    fun cleanFileFor(raw: File): File = File(raw.parentFile, raw.nameWithoutExtension + "_clean.m4a")

    /** Whether a recording is being cleaned right now, or is waiting its turn. */
    fun isRunning(): Boolean = queue.isRunning()

    /**
     * Asks for [raw] to be denoised into a sibling file, and says what happened to the request: it
     * started, it is waiting behind another recording, or it is already being handled. [onProgress]
     * is called from the worker thread with a percentage, a handful of times, and [onDone] exactly
     * once with the denoised file, or null when the pass could not finish.
     */
    fun run(
        raw: File,
        attenuationLimitDb: Float,
        onProgress: (Int) -> Unit,
        onDone: (File?) -> Unit
    ): DenoiseOutcome {
        val submission = queue.submit(DenoiseJob(raw, attenuationLimitDb, onProgress, onDone))
        if (submission.startWorker) startWorker()
        return submission.outcome
    }

    private fun startWorker() {
        lastBeat = System.nanoTime()
        val generation = queue.generation
        val t = Thread({ work(generation) }, "maat-denoise")
        t.priority = Thread.MIN_PRIORITY + 2
        t.start()
        // Watchdog: a stage that shows no sign of life for this long is stuck (a codec or the model
        // that never answers). The pass is abandoned, the raw recording stays as it was, and every
        // recording waiting its turn is answered with a failure instead of waiting forever.
        val dog = Thread({
            while (t.isAlive) {
                try { Thread.sleep(2000) } catch (e: InterruptedException) { return@Thread }
                if (System.nanoTime() - lastBeat > STUCK_NS) {
                    lastError = "TIMEOUT"
                    val owed = queue.abandon(generation)
                    quietly { t.interrupt() }
                    owed.forEach { it.complete(null) }
                    return@Thread
                }
            }
        }, "maat-denoise-watch")
        dog.isDaemon = true
        dog.start()
    }

    /** The worker: takes the next recording, cleans it, answers it, and goes on until the queue is empty. */
    private fun work(generation: Long) {
        var job = queue.next(generation) ?: return
        while (true) {
            progress = 0
            lastError = null
            beat()
            val target = cleanFileFor(job.raw)
            // الملف بيتكتب باسم خاص بالعملية دي، وبياخد اسمه النهائي لما تخلص بس. عملية اتسابت متعلّقة
            // ما بتقدرش تكتب فوق النسخة اللي عملية تانية عملتها، والملف الناقص ما بيبانش كنسخة منقّاة.
            // The cleaned file is written under a name of this run's own and only takes its final name
            // when the run really finished. A run that was given up on cannot land on top of the copy a
            // later run made, and a half-written file never shows up as a cleaned copy.
            val part = File(target.parentFile, target.name + "." + System.nanoTime() + ".part")
            val error = try {
                engine.process(
                    job.raw, part, job.attenuationLimitDb,
                    { pct -> progress = pct; job.progress(pct) },
                    { beat() }
                )
            } catch (e: Throwable) {
                e.javaClass.simpleName + ": " + (e.message ?: "")
            }
            queue.finished(job)
            // job.isAnswered() معناه إن المراقب ساب العملية: النتيجة بتتشال، ومحدش بياخد عليها إجابة تانية.
            // job.isAnswered() means the watchdog gave up on this run: its result is thrown away, and
            // nobody is told anything about it twice.
            val cleaned = error == null && !job.isAnswered() && part.renameTo(target)
            if (cleaned) {
                progress = 100
                lastError = null
            } else {
                if (error != null) lastError = error else if (!job.isAnswered()) lastError = "RENAME_FAILED"
                quietly { part.delete() }
            }
            // الدور الجاي بيتاخد قبل الإجابة: الطابور بيعرف إنه فاضي (أو إن فيه شغل مستني) قبل ما
            // الشاشة تسمع «خلصت». قبل كده الإجابة كانت بتوصل والطابور لسه بيقول «شغال»، فطالب بيسأل
            // بعد آخر تسجيل بياخد إجابة غلط.
            // The next turn is taken before the answer: the queue knows it is idle, or that work is
            // waiting, before the screen hears "done". Before this, the answer arrived while the queue
            // still said it was running, so a caller asking right after the last recording got a wrong
            // answer.
            val next = queue.next(generation)
            // الإجابة بتروح للشاشة، واستثناء فيها مايعلّقش الدور اللي اتاخد بالفعل.
            // The answer goes to the screen; an exception in it must not strand the turn already taken.
            try {
                job.complete(if (cleaned) target else null)
            } catch (e: Throwable) {
                lastError = e.javaClass.simpleName + ": " + (e.message ?: "")
            }
            job = next ?: return
        }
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
