package com.maat.legal.lessons

import android.content.Context

/**
 * The one gate in front of publishing a lecture.
 *
 * Hiding the button and guarding the screen are not enough on their own: any
 * path that reaches an upload comes through here, and a student account is
 * refused before a single byte leaves the phone. The Firestore rules refuse the
 * same write again on the server.
 */
object LecturePublisher {

    const val NOT_TEACHER = "NOT_TEACHER"
    const val NO_TITLE = "NO_TITLE"
    const val ALREADY_PUBLISHED = "ALREADY_PUBLISHED"

    fun publish(
        context: Context,
        backend: SubmissionBackend,
        title: String,
        audio: ByteArray,
        durationSeconds: Int,
        onProgress: ((Int, Int) -> Unit)?,
        recordingKey: String? = null,
        done: (Result<Lecture>) -> Unit
    ) {
        val user = try {
            backend.currentUser()
        } catch (e: Throwable) {
            null
        }
        if (!Accounts.isTeacher(context, user?.email)) {
            done(Result.failure(SecurityException(NOT_TEACHER)))
            return
        }
        if (title.isBlank()) {
            done(Result.failure(IllegalArgumentException(NO_TITLE)))
            return
        }
        // One publish per recording. The check is here, not in the screen, so no other path can
        // upload the same recording twice.
        if (recordingKey != null && RecordingPublishLog.isPublished(context, recordingKey)) {
            done(Result.failure(IllegalStateException(ALREADY_PUBLISHED)))
            return
        }
        val wrapped: (Result<Lecture>) -> Unit = { result ->
            if (result.isSuccess && recordingKey != null) {
                RecordingPublishLog.markPublished(context, recordingKey, result.getOrNull()?.id.orEmpty())
            }
            done(result)
        }
        backend.publishLecture(title, audio, durationSeconds, onProgress, wrapped)
    }

    /**
     * نفس البوابة بالظبط، بس من ملف على القرص: نفس فحص الحساب والعنوان ومنع النشر مرتين،
     * والصوت بيتقرا قطعة قطعة بدل ما الملف كله يدخل الذاكرة.
     * Exactly the same gate, but from a file on disk: the same account, title and one-publish
     * checks, and the audio is read chunk by chunk instead of the whole file in memory.
     */
    fun publishFile(
        context: Context,
        backend: SubmissionBackend,
        title: String,
        file: java.io.File,
        durationSeconds: Int,
        onProgress: ((Int, Int) -> Unit)?,
        recordingKey: String? = null,
        done: (Result<Lecture>) -> Unit
    ) {
        val user = try { backend.currentUser() } catch (e: Throwable) { null }
        if (!Accounts.isTeacher(context, user?.email)) {
            done(Result.failure(SecurityException(NOT_TEACHER)))
            return
        }
        if (title.isBlank()) {
            done(Result.failure(IllegalArgumentException(NO_TITLE)))
            return
        }
        if (recordingKey != null && RecordingPublishLog.isPublished(context, recordingKey)) {
            done(Result.failure(IllegalStateException(ALREADY_PUBLISHED)))
            return
        }
        val wrapped: (Result<Lecture>) -> Unit = { result ->
            if (result.isSuccess && recordingKey != null) {
                RecordingPublishLog.markPublished(context, recordingKey, result.getOrNull()?.id.orEmpty())
            }
            done(result)
        }
        backend.publishLectureFile(title, file.length(), { java.io.FileInputStream(file) }, durationSeconds, onProgress, wrapped)
    }
}
