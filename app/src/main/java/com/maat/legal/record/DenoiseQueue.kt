package com.maat.legal.record

import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/** What a request to clean a recording did. */
enum class DenoiseOutcome {
    /** The pass started on this recording now. */
    STARTED,

    /** Another recording is being cleaned, so this one waits its turn and starts by itself after it. */
    QUEUED,

    /** This recording is already being cleaned, or already waiting its turn. */
    DUPLICATE
}

/**
 * One request to clean one recording: what to clean, how hard, and who hears about it.
 *
 * [complete] is the only way [onDone] is ever called, and it answers once per request even when the
 * worker is given up on and the stuck thread also reaches its own end. That is the guarantee the
 * screen relies on: every request gets exactly one answer, so nothing fails silently.
 */
class DenoiseJob(
    val raw: File,
    val attenuationLimitDb: Float,
    private val onProgress: (Int) -> Unit,
    private val onDone: (File?) -> Unit
) {
    private val answered = AtomicBoolean(false)

    fun progress(pct: Int) {
        if (!answered.get()) onProgress(pct)
    }

    fun complete(cleaned: File?) {
        if (answered.compareAndSet(false, true)) onDone(cleaned)
    }

    fun isAnswered(): Boolean = answered.get()
}

/**
 * The turn-taking for the denoise pass: what a new request does while one is already running.
 *
 * كان النداء التاني بيرجع بصمت والتسجيل ما بيتنضفش. دلوقتي كل طلب بياخد واحد من تلاتة: يبدأ حالًا،
 * يستنى دوره في الطابور ويبدأ لوحده بعد اللي قبله، أو يترفض لأنه هو نفسه شغال بالفعل. مفيش رابع.
 *
 * The second request used to come back silently and its recording was never cleaned. Now every
 * request gets one of three answers: start now, wait in the queue and start by itself after the one
 * before it, or be told the same recording is already being handled. There is no fourth.
 *
 * القرار بيتاخد جوّه نفس القفل اللي بياخده الـworker وهو بيطلب شغله، فالطلب اللي بيوصل والشغل خلص
 * للتو ما بيضيعش: إما الـworker لسه شغال وهيلاقيه، أو الطلب نفسه بيفتح worker جديد.
 *
 * The decision is taken under the same lock the worker takes its next job with, so a request that
 * arrives just as the work ends can never be dropped: either the worker is still running and will
 * pick it up, or the request itself opens a new worker.
 */
class DenoiseQueue {

    /** What the caller should do with a request: the answer to give, and whether to open a worker. */
    class Submission(val outcome: DenoiseOutcome, val startWorker: Boolean)

    private val lock = Any()
    private val waiting = ArrayDeque<DenoiseJob>()
    private var current: DenoiseJob? = null
    private var running = false
    private var gen = 0L

    /** Which worker is allowed to take work. It goes up when a stuck worker is given up on. */
    val generation: Long get() = synchronized(lock) { gen }

    fun submit(job: DenoiseJob): Submission = synchronized(lock) {
        val same = current?.raw == job.raw || waiting.any { it.raw == job.raw }
        if (same) {
            Submission(DenoiseOutcome.DUPLICATE, false)
        } else {
            waiting.addLast(job)
            if (running) {
                Submission(DenoiseOutcome.QUEUED, false)
            } else {
                running = true
                Submission(DenoiseOutcome.STARTED, true)
            }
        }
    }

    /**
     * The next recording a worker of [generation] should clean, or null when there is nothing left and
     * that worker may stop. A worker from an older generation gets null and never touches the queue.
     */
    fun next(generation: Long): DenoiseJob? = synchronized(lock) {
        val job = if (generation == gen) waiting.removeFirstOrNull() else null
        if (job != null) {
            current = job
        } else if (generation == gen) {
            current = null
            running = false
        }
        job
    }

    /**
     * Everything still owed an answer when the worker is given up on: the recording being cleaned and
     * everything behind it. The caller answers each of them with a failure, so a queued recording
     * never stays quiet.
     */
    fun abandon(generation: Long): List<DenoiseJob> = synchronized(lock) {
        if (generation != gen) {
            emptyList()
        } else {
            gen++
            running = false
            val owed = ArrayList<DenoiseJob>(waiting.size + 1)
            current?.let { owed.add(it) }
            owed.addAll(waiting)
            waiting.clear()
            current = null
            owed
        }
    }

    /**
     * The worker has answered [job] and is about to take the next one. The recording stops counting as
     * "being cleaned" here, not when the worker next asks for work, so a request that arrives in that
     * gap is queued and picked up instead of being told it is already being cleaned.
     */
    fun finished(job: DenoiseJob) {
        synchronized(lock) { if (current === job) current = null }
    }

    fun isRunning(): Boolean = synchronized(lock) { running }
}
