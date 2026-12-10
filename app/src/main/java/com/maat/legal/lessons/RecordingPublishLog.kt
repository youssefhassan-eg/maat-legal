package com.maat.legal.lessons

import android.content.Context

/**
 * Which recording has already been published, and as which lecture.
 *
 * Publishing is once per recording. The check lives here, next to the upload, so it does not depend
 * on a button being hidden: any path that tries to publish the same recording again is refused
 * before a byte leaves the phone. Removing the lecture from the published list clears the entry, so
 * the recording can be published again on purpose.
 */
object RecordingPublishLog {
    private const val PREFS = "maat_publish_log"

    // applicationContext زي Db.kt وVerifyResend.kt: النسخة دي بتعيش مع العملية، فمفيش حاجة بتتسرب
    // لو الـContext اللي وصل كان شاشة اتقفلت.
    // applicationContext as Db.kt and VerifyResend.kt do: this instance lives with the process, so
    // nothing is leaked when the Context that arrived belonged to a screen that has closed.
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isPublished(c: Context, recordingKey: String): Boolean =
        prefs(c).getString(recordingKey, null) != null

    fun lectureIdFor(c: Context, recordingKey: String): String? =
        prefs(c).getString(recordingKey, null)

    fun markPublished(c: Context, recordingKey: String, lectureId: String) {
        prefs(c).edit().putString(recordingKey, lectureId).apply()
    }

    /** Called when a lecture is deleted from the published list: its recording may be published again. */
    fun clearByLectureId(c: Context, lectureId: String) {
        val all = prefs(c).all
        val edit = prefs(c).edit()
        for ((key, value) in all) if (value == lectureId) edit.remove(key)
        edit.apply()
    }

    fun clearAll(c: Context) { prefs(c).edit().clear().apply() }
}
