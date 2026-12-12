package com.maat.legal.lessons

/**
 * المحاضرات: نشر محاضرة أو ملف، وقايمة المحاضرات، وقراءة جزء من الصوت، وحذف محاضرة.
 * Lectures: publishing a lecture or a file, listing them, reading a chunk of the audio, deleting one.
 *
 * التنفيذ الافتراضي اللي بيرجع فشل واضح جاي من [BackendBase]، فالواجهة دي بتتنفذ لوحدها.
 * The default that returns a clear failure comes from [BackendBase], so this interface stands alone.
 */
interface LessonsBackend : BackendBase {

    // ------------------------------------------------------------- lectures

    /**
     * Publishes one lecture: the audio is split into [Lecture.CHUNK_BYTES] chunks
     * and written under the lecture, and the lecture document itself is written
     * last, so a student never sees a lecture whose audio is incomplete.
     * [onProgress] gets (chunks written, chunks total).
     */
    fun publishLecture(
        title: String,
        audio: ByteArray,
        durationSeconds: Int,
        onProgress: ((Int, Int) -> Unit)?,
        done: (Result<Lecture>) -> Unit
    ) { done(Result.failure(UnsupportedOperationException("NO_CLOUD"))) }

    /**
     * نشر محاضرة من ملف على القرص من غير تحميله كله في الذاكرة مرة واحدة.
     * Publishes a lecture from a file without holding the whole audio in memory at once.
     * الافتراضي بيقرا الملف مرة واحدة ويستعمل مسار البايتات، فأي باك إند قديم يفضل شغال.
     * The default reads the file once and uses the byte path, so an older backend still works.
     */
    fun publishLectureFile(
        title: String,
        sizeBytes: Long,
        open: () -> java.io.InputStream,
        durationSeconds: Int,
        onProgress: ((Int, Int) -> Unit)?,
        done: (Result<Lecture>) -> Unit
    ) {
        val bytes = try { open().use { it.readBytes() } } catch (e: Throwable) { return done(Result.failure(e)) }
        publishLecture(title, bytes, durationSeconds, onProgress, done)
    }

    /** Newest first. */
    fun listLectures(done: (Result<List<Lecture>>) -> Unit) = noBackend(done)

    /** One chunk of a lecture's audio, by index. */
    fun fetchLectureChunk(lectureId: String, index: Int, done: (Result<ByteArray>) -> Unit) {
        done(Result.failure(UnsupportedOperationException("NO_CLOUD")))
    }

    fun deleteLecture(id: String, done: (Result<Unit>) -> Unit)
}
