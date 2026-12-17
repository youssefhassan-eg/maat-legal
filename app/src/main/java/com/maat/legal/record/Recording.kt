package com.maat.legal.record

import android.content.Context
import android.media.MediaRecorder
import java.io.File

/** Where audio comes from. Tests replace this; production uses the device microphone. */interface AudioCapture {
    fun start(file: File, maxMillis: Int, onLimit: () -> Unit)
    fun pause()
    fun resume()
    /** Stops and closes the file. Returns false when the recorder could not produce a usable file. */
    fun stop(): Boolean
    fun release()
}

/**
 * Mono AAC at 128 kbps, 48 kHz: full speech bandwidth, and still about 14 MB for the 15-minute cap.
 *
 * The audio source is tried in the order in [SOURCES]. The plain microphone is first: a lecture
 * recorded from the room should sound like the room. VOICE_COMMUNICATION is last, because the
 * platform's call processing on that source is what made recordings sound muffled and thin; it is
 * only used on a device that refuses the microphone and the default. Nothing is assumed, so a
 * recording never fails just because one source is missing.
 */
class MicCapture : AudioCapture {
    private var r: MediaRecorder? = null
    private var noise: android.media.audiofx.NoiseSuppressor? = null
    private var echo: android.media.audiofx.AcousticEchoCanceler? = null
    /** Which platform effects actually attached to the last recording. Read by tests and nothing else. */
    var effects: String = ""; private set
    /** Which source actually started the last recording. Read by tests and by nothing else.*/
    var lastSource: Int = 0; private set
    /** Test seam: builds a recorder for a source. Production leaves this null. */
    var factory: ((Int) -> MediaRecorder)? = null

    @Suppress("DEPRECATION")
    private fun newRecorder(): MediaRecorder =
        if (android.os.Build.VERSION.SDK_INT >= 31) MediaRecorder(appContext!!) else MediaRecorder()
    override fun start(file: File, maxMillis: Int, onLimit: () -> Unit) {
        var lastError: Throwable? = null
        for (source in SOURCES) {
            val m = try { factory?.invoke(source) ?: newRecorder() } catch (e: Throwable) { lastError = e; continue }
            try {
                m.setAudioSource(source)
                m.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                m.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                m.setAudioChannels(1)
                m.setAudioSamplingRate(48000)
                m.setAudioEncodingBitRate(128000)
                m.setMaxDuration(maxMillis)
                m.setOutputFile(file.absolutePath)
                m.setOnInfoListener { _, what, _ -> if (what ==MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) onLimit() }
                m.prepare()
                m.start()
                r = m
                lastSource = source
                attachEffects(sessionIdOf(m))
                return
            } catch (e: Throwable) {
                lastError = e
                try { m.reset() } catch (x: Throwable) {
                    // تحرير المسجل بعد الاستخدام: لو كان متحرر خلاص مفيش حاجة تتحرر.
                    // Releasing the recorder after use: already released means nothing left to release.
                }
                try { m.release() } catch (x: Throwable) {
                    // تحرير المسجل بعد الاستخدام: لو كان متحرر خلاص مفيش حاجة تتحرر.
                    // Releasing the recorder after use: already released means nothing left to release.
                }
            }
        }
        throw lastError ?: IllegalStateException("NO_AUDIO_SOURCE")
    }

    /** Peak level of the last moment, for the recording meter. Zero when nothing is recording. */
    fun maxAmplitude(): Int = try { r?.maxAmplitude ?: 0 } catch (e: Throwable) { 0 }

    /**
     * The platform's own speech chain on the recorder's session: noise suppression first, echo
     * cancellation when the device offers it. It costs nothing in file size and a little CPU, and
     * it is the strongest denoise an offline app can get without shipping a model.
     */
    /** The recorder's audio session, read reflectively: the getter is not in the public SDK stub. */
    private fun sessionIdOf(m: MediaRecorder): Int = try {
        (m.javaClass.getMethod("getAudioSessionId").invoke(m) as? Int) ?: 0
    } catch (e: Throwable) { 0 }

    private fun attachEffects(sessionId: Int) {
        if (sessionId == 0) return
        // المصدر غير المعالج معناه إننا بنعالج بنفسنا بعد التسجيل؛ تشغيل كاتم الضوضاء بتاع
        // النظام فوقه معناه الاتنين بيتخانقوا على نفس الصوت.
        // An unprocessed source means we clean up ourselves afterwards; adding the platform's
        // suppressor on top means the two fight over the same audio.
        if (lastSource == MediaRecorder.AudioSource.UNPROCESSED) { effects = ""; return }
        releaseEffects()
        val applied = ArrayList<String>()
        try {
            if (android.media.audiofx.NoiseSuppressor.isAvailable()) {
                noise = android.media.audiofx.NoiseSuppressor.create(sessionId)?.also {
                    it.enabled = true; applied.add("NoiseSuppressor")
                }
            }
        } catch (e: Throwable) {
            // تنقية الضوضاء تحسين اختياري: الجهاز مش بيدعمها أو رفضها، والتسجيل بيكمل من غيرها.
            // Noise suppression is optional: unsupported or refused by the device, and the recording goes on without it.
        }
        try {
            if (android.media.audiofx.AcousticEchoCanceler.isAvailable()) {
                echo = android.media.audiofx.AcousticEchoCanceler.create(sessionId)?.also {
                    it.enabled = true; applied.add("AcousticEchoCanceler")
                }
            }
        } catch (e: Throwable) {
            // إلغاء الصدى تحسين اختياري: الجهاز مش بيدعمه أو رفضه، والتسجيل بيكمل من غيره.
            // Echo cancellation is optional: unsupported or refused by the device, and the recording goes on without it.
        }
        effects = applied.joinToString("+")
    }

    private fun releaseEffects() {
        try { noise?.release() } catch (e: Throwable) {
            // تحرير تنقية الضوضاء: لو كانت متحررة خلاص مفيش حاجة تتحرر.
            // Releasing noise suppression: already released means nothing left to release.
        }
        try { echo?.release() } catch (e: Throwable) {
            // تحرير إلغاء الصدى: لو كان متحرر خلاص مفيش حاجة تتحرر.
            // Releasing echo cancellation: already released means nothing left to release.
        }
        noise = null
        echo = null
        effects = ""
    }

    override fun pause() { r?.pause() }
    override fun resume() { r?.resume() }
    override fun stop(): Boolean {
        val m = r ?: return false
        r = null
        return try { m.stop(); m.release(); releaseEffects(); true } catch (e: Throwable) {
            // تحرير المسجل بعد فشل التسجيل: لو كان متحرر خلاص مفيش حاجة تتحرر.
            // Releasing the recorder after a failed take: already released means nothing left to release.
            try { m.release() } catch (x: Throwable) { }; releaseEffects(); false
        }
    }
    override fun release() { r?.let { try { it.release() } catch (e: Throwable) {
        // تحرير المسجل: لو كان متحرر خلاص مفيش حاجة تتحرر.
        // Releasing the recorder: already released means nothing left to release.
    } }; r =null; releaseEffects() }

    companion object {
        var appContext: Context? = null

        /**
         * Audio sources in the order they are tried: the platform's voice-processing source first,
         * then the plain microphone, then the device default.
         */
        val SOURCES = intArrayOf(
            // UNPROCESSED keeps the vendor's own noise suppressor and AGC out of the file; the
            // denoise pass afterwards is deliberate and controllable. VOICE_COMMUNICATION is never
            // used: its call chain is what band-limits speech and sounds muffled.
            MediaRecorder.AudioSource.UNPROCESSED,
            MediaRecorder.AudioSource.DEFAULT,
            MediaRecorder.AudioSource.MIC
        )
    }
}

data class SavedRecording(val file: File, val startedAt: Long, val seconds: Int)

/**
 * تسجيل اتقطع: الملف لسه "_tmp" لأن التطبيق اتقفل أو العملية اتقتلت وهو بيسجل، فمفيش حد نادا الإنهاء.
 * الصوت موجود على الجهاز، والشاشة هي اللي بتقرر مصيره.
 *
 * An interrupted recording: the file is still "_tmp" because the app was closed or the process was
 * killed while recording, so nothing ever finalized it. The audio is on the device, and the screen
 * decides what happens to it.
 */
data class InterruptedRecording(val file: File, val startedAt: Long, val seconds: Int)

/**
 * The recordings folder. A file's name carries its start time and length, so the list needs no database.
 *
 * الدوال كترت لأن الملف بقى مسؤول عن دورة حياة التسجيل كلها: إنشاء، إنهاء، قايمة، وتنضيف، والتسجيل
 * اللي اتقطع. السبب واحد ومتماسك، فالتقسيم لمجرد العد مش هيفيد.
 *
 * The functions grew because this file now owns a recording's whole life: create, finalize, list,
 * prune, and the interrupted ones. It is one cohesive reason, so splitting only to hit a count would
 * not help.
 */
@Suppress("TooManyFunctions")
object RecordingStore {
    fun dir(context: Context): File = File(context.filesDir, "recordings").also { it.mkdirs() }

    fun newFile(context: Context, startedAt: Long): File = File(dir(context), "rec_${startedAt}_tmp.m4a")

    fun finalize(tmp: File, startedAt: Long, seconds: Int): File {
        val done = File(tmp.parentFile, "rec_${startedAt}_${seconds}.m4a")
        return if (tmp.renameTo(done)) done else tmp
    }

    fun list(context: Context): List<SavedRecording> =
        (dir(context).listFiles() ?: emptyArray()).mapNotNull { f ->
            val m = Regex("rec_(\\d+)_(\\d+)\\.m4a").matchEntire(f.name) ?: return@mapNotNull null
            SavedRecording(f, m.groupValues[1].toLong(), m.groupValues[2].toInt())
        }.sortedByDescending { it.startedAt }

    /**
     * Deletes leftover in-progress files. A recording interrupted by a crash, a rotation or the
     * system killing the app left its "_tmp" file behind forever: the list only shows finalized
     * names, so nothing ever removed them. No recording can be in progress for more than the
     * 15-minute cap, so anything older than [ORPHAN_AGE_MS] is certainly abandoned.
     *
     * سقفين على اللي لسه مستني قرار، عشان الصوت مايتضيّعش بصمت والمساحة ما تتسربش بصمت: أقصى
     * [MAX_KEPT_INTERRUPTED] ملفات (والرابع بيمسح الأقدم)، وأي ملف عدّى [KEEP_MS] من وقته بيتمسح حتى
     * لو مااتعرضش على المستخدم — تسجيل من شهر مش هيفيد حد.
     *
     * والسقف الزمني هنا هو [KEEP_MS] (نفس مدة التسجيلات النهائية) مش مدة التسجيل القصوى: التسجيل
     * المقطوع محتاج فرصة إن المستخدم يفتح التطبيق ويلاقيه، وربطه بربع ساعة معناه إنه يتمسح قبل ما
     * حد يشوفه.
     *
     * Two caps on what still waits for a decision, so audio is not lost silently and space does not
     * leak silently: at most [MAX_KEPT_INTERRUPTED] files (the fourth deletes the oldest), and a file
     * older than [KEEP_MS] goes even when the user never saw it - a month-old recording helps nobody.
     *
     * The time cap here is [KEEP_MS] (the same life the finalized recordings get), not the recording
     * length cap: an interrupted recording needs the chance that the user opens the app and finds it,
     * and tying it to fifteen minutes would delete it before anyone looked.
     */
    fun pruneOrphans(context: Context, now: Long = System.currentTimeMillis()): Int {
        var removed = 0
        // نسخة منقّاة اتقطعت في النص: عملية التنقية اتقتلت وهي بتكتب. دي مش تسجيل، ومش بتتعرض في
        // القايمة، فبتفضل محتلة مكانها للأبد من غير ما حد يشوفها.
        // A half-written cleaned copy: the denoise pass was killed while writing. It is not a
        // recording and never shows in the list, so it would sit there holding space forever.
        (dir(context).listFiles() ?: emptyArray())
            .filter { it.name.endsWith(".part") && now - it.lastModified() > ORPHAN_AGE_MS }
            .forEach { if (it.delete()) removed++ }
        var kept = 0
        val waiting = (dir(context).listFiles() ?: emptyArray())
            .filter { it.name.endsWith("_tmp.m4a") }
            .sortedByDescending { it.lastModified() }
        waiting.forEach { f ->
            if (now - f.lastModified() <= ORPHAN_AGE_MS) return@forEach
            val startedAt = startedAtOf(f)
            // سقف العمر أولًا: أقدم من مدة الاحتفاظ يعنى مش هيفيد حد، حتى لو المستخدم ما شافهوش.
            // The age cap first: older than the retention means it helps nobody, even unseen.
            if (startedAt != null && now - startedAt >= KEEP_MS) {
                if (delete(f)) removed++
                return@forEach
            }
            // اللي اتعرض ومحدش اختار بيتحفظ، مش بيتمسح: الصوت أهم من المساحة.
            // A file that was shown and never decided on is kept, not deleted: the audio matters more.
            if (wasOffered(f) && keepInterrupted(f, interruptedSeconds(f, now)) != null) return@forEach
            // سقف العدد: الأحدث [MAX_KEPT_INTERRUPTED] بيفضلوا، واللي بعدهم بيمسح الأقدم.
            // The count cap: the newest [MAX_KEPT_INTERRUPTED] stay, and the oldest goes past them.
            if (kept < MAX_KEPT_INTERRUPTED) {
                kept++
                return@forEach
            }
            if (delete(f)) removed++
        }
        return removed
    }

    /** مسح ملف "_tmp" وعلامته. / Deletes a "_tmp" file and its marker. */
    private fun delete(file: File): Boolean {
        offeredMarker(file).delete()
        return file.delete()
    }

    /**
     * الملفات اللي اتقطعت ولسه محتاجة قرار، الأحدث الأول. المدة من فرق وقت آخر كتابة عن وقت البدء
     * اللي في الاسم، ومحدودة بحد التسجيل الأقصى.
     *
     * The interrupted files that still need a decision, newest first. The length comes from the gap
     * between the last write and the start time carried in the name, capped at the recording limit.
     */
    fun interrupted(context: Context, now: Long = System.currentTimeMillis()): List<InterruptedRecording> =
        (dir(context).listFiles() ?: emptyArray()).mapNotNull { f ->
            val startedAt = startedAtOf(f) ?: return@mapNotNull null
            InterruptedRecording(f, startedAt, interruptedSeconds(f, now))
        }.sortedByDescending { it.startedAt }

    /** وقت البدء من اسم "_tmp"، أو null لو الملف مش من عندنا. / The start time from a "_tmp" name, or null. */
    fun startedAtOf(file: File): Long? {
        val m = Regex("rec_(\\d+)_tmp\\.m4a").matchEntire(file.name) ?: return null
        return m.groupValues[1].toLongOrNull()
    }

    private fun interruptedSeconds(file: File, now: Long): Int {
        val startedAt = startedAtOf(file) ?: return 0
        val ended = if (file.lastModified() > 0) file.lastModified() else now
        return (((ended - startedAt) / 1000L).toInt()).coerceIn(1, MAX_RECORDING_SECONDS)
    }

    /** علامة «اتعرض على المستخدم»: ملف جانبي جنب التسجيل، بيتمسح معاه. */
    /** The "shown to the user" marker: a side file next to the recording, deleted along with it. */
    private fun offeredMarker(file: File): File = File(file.parentFile, file.name + ".offered")

    fun wasOffered(file: File): Boolean = offeredMarker(file).exists()

    fun markOffered(file: File) {
        runCatching { offeredMarker(file).createNewFile() }
    }

    /** حفظ التسجيل اللي اتقطع: بيرجع في القايمة بالمدة، والعلامة بتتمسح. / Keeps it: it shows in the list, marker gone. */
    fun keepInterrupted(file: File, seconds: Int): File? {
        val startedAt = startedAtOf(file) ?: return null
        val done = finalize(file, startedAt, seconds.coerceIn(1, MAX_RECORDING_SECONDS))
        offeredMarker(file).delete()
        return if (done.name.endsWith("_tmp.m4a")) null else done
    }

    /** مسح التسجيل اللي اتقطع بطلب المستخدم. / Deletes the interrupted recording because the user asked. */
    fun discardInterrupted(file: File) {
        file.delete()
        offeredMarker(file).delete()
    }

    /**
     * Deletes finalized recordings once they are thirty days old.
     *
     * The recording's own start time decides, not the file's timestamp: the name carries it, so a
     * file copied or touched later still expires on the day it was recorded. Runs when the app
     * opens, never on a background timer, so nothing is deleted while the user is not looking.
     */
    fun pruneExpired(context: Context, now: Long = System.currentTimeMillis()): Int {
        var removed = 0
        list(context).forEach { rec ->
            if (now - rec.startedAt >= KEEP_MS && rec.file.delete()) removed++
        }
        return removed
    }

    /** Thirty days exactly: a lecture recording is kept a month, then it is gone. */
    const val KEEP_MS = 30L * 24L * 60L * 60L * 1000L

    /** Two hours: four times the cap, so a live recording is never touched. */
    private const val ORPHAN_AGE_MS = 2L * 60L * 60L * 1000L

    /** تلات تسجيلات مقطوعة محتاجة قرار كتير كفاية؛ الرابع بيمسح الأقدم. */
    /** Three interrupted recordings waiting for a decision is plenty; the fourth deletes the oldest. */
    private const val MAX_KEPT_INTERRUPTED = 3

    /** نفس حد التسجيل في المتحكم (١٥ دقيقة): أطول مدة ممكنة لملف لسه بيتسجل. */
    /** The controller's own recording cap (15 minutes): the longest a still-recording file can be. */
    private const val MAX_RECORDING_SECONDS = 15 * 60
}

enum class RecState { IDLE, RECORDING, PAUSED, STOPPED }

/** The recording state machine, with a 15-minute cap on recorded time (paused time does not count). */
class RecorderController(
    private val capture: AudioCapture,
    private val store: (Long) -> File,
    private val finalize: (File, Long, Int) -> File,
    private val now: () -> Long = { System.currentTimeMillis() },
    val maxSeconds: Int = 15 * 60
) {
    var state = RecState.IDLE; private set
    var lastSaved: File? = null; private set
    var failed = false; private set
    var hitLimit = false; private set
    /** Called after the recorder stopped itself at the cap, so the screen can say so. */
    var onAutoStop: (() -> Unit)? = null
    private var startedAt = 0L
    private var tmp: File? = null
    private var accumulatedMs = 0L
    private var segmentStart = 0L

    fun elapsedSeconds(): Int {
        val running = if (state == RecState.RECORDING) now() - segmentStart else 0L
        return ((accumulatedMs + running) / 1000L).toInt().coerceAtMost(maxSeconds)
    }

    fun start(): Boolean {
        if (state == RecState.RECORDING || state == RecState.PAUSED) return false
        failed = false; hitLimit = false; lastSaved = null
        startedAt = now(); accumulatedMs = 0L
        val f = store(startedAt); tmp = f
        return try {
            capture.start(f, maxSeconds * 1000) { hitLimit = true; finish(); onAutoStop?.invoke() }
            segmentStart = now(); state = RecState.RECORDING; true
        } catch (e: Throwable) {
            capture.release(); failed = true; state = RecState.IDLE; false
        }
    }

    fun pause(): Boolean {
        if (state != RecState.RECORDING) return false
        return try { capture.pause(); accumulatedMs += now() - segmentStart; state =RecState.PAUSED; true } catch (e: Throwable) { false }
    }

    fun resume(): Boolean {
        if (state != RecState.PAUSED) return false
        return try { capture.resume(); segmentStart = now(); state = RecState.RECORDING; true } catch (e: Throwable) { false }
    }

    /** Stops and saves. Returns the saved file, or null when nothing usable was recorded. */
    fun finish(): File? {
        if (state != RecState.RECORDING && state != RecState.PAUSED) return lastSaved
        val secs = elapsedSeconds().let { if (hitLimit) maxSeconds else it }
        if (state == RecState.RECORDING) accumulatedMs += now() - segmentStart
        state = RecState.STOPPED
        val ok = capture.stop()
        val t = tmp
        if (!ok || t == null || !t.exists()) { failed = true; return null }
        lastSaved = finalize(t, startedAt, secs)
        return lastSaved
    }
}
