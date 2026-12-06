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
                try { m.reset() } catch (x: Throwable) { }
                try { m.release() } catch (x: Throwable) { }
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
        } catch (e: Throwable) { }
        try {
            if (android.media.audiofx.AcousticEchoCanceler.isAvailable()) {
                echo = android.media.audiofx.AcousticEchoCanceler.create(sessionId)?.also {
                    it.enabled = true; applied.add("AcousticEchoCanceler")
                }
            }
        } catch (e: Throwable) { }
        effects = applied.joinToString("+")
    }

    private fun releaseEffects() {
        try { noise?.release() } catch (e: Throwable) { }
        try { echo?.release() } catch (e: Throwable) { }
        noise = null
        echo = null
        effects = ""
    }

    override fun pause() { r?.pause() }
    override fun resume() { r?.resume() }
    override fun stop(): Boolean {
        val m = r ?: return false
        r = null
        return try { m.stop(); m.release(); releaseEffects(); true } catch (e: Throwable) { try { m.release() } catch (x: Throwable) { }; releaseEffects(); false }
    }
    override fun release() { r?.let { try { it.release() } catch (e: Throwable) { } }; r =null; releaseEffects() }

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

/** The recordings folder. A file's name carries its start time and length, so the list needs no database. */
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
     */
    fun pruneOrphans(context: Context, now: Long = System.currentTimeMillis()): Int {
        var removed = 0
        (dir(context).listFiles() ?: emptyArray()).forEach { f ->
            if (!f.name.endsWith("_tmp.m4a")) return@forEach
            if (now - f.lastModified() > ORPHAN_AGE_MS && f.delete()) removed++
        }
        return removed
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
