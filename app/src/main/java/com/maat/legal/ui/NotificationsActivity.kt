package com.maat.legal.ui

import android.os.Bundle
import com.maat.legal.R
import com.maat.legal.lessons.LessonRepository
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.compose.NoticeRowUi
import com.maat.legal.ui.compose.NotificationsScreen
import com.maat.legal.ui.compose.NotificationsUiState
import com.maat.legal.util.toArabicDigits
import com.maat.legal.util.toArabicDigitsOf
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * صندوق إشعارات الطالب: الدرجة اللي حطها المعلم وملاحظته على كل درس، الأحدث الأول. دي حاجة غير
 * الرسائل: مفيش رد هنا، الرد مكانه شاشة الرسائل.
 *
 * The student's notifications: the grade a teacher gave and the note on each lesson, newest first.
 * This is not the messages screen: nothing is answered here, replies belong there.
 */
class NotificationsActivity : BaseActivity() {

    internal lateinit var uiState: NotificationsUiState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.notice_title)
        uiState = NotificationsUiState(
            heading = getString(R.string.notice_title),
            emptyLine = getString(R.string.notice_empty)
        )
        // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: backdrop, bar and content in a single composition.
        setScreenContent { NotificationsScreen(uiState) }
        val user = SubmissionService.backend.currentUser()
        if (user == null) { uiState.rows = emptyList(); return }
        // صندوق إشعارات الطالب: حساب المدرّس مالوش نتائج طالب، فالصندوق بيفضل فاضي.
        // The student's notices box: a teacher's account has no student results, so the box stays empty.
        if (com.maat.legal.lessons.Accounts.isTeacher(this, user.email)) { uiState.rows = emptyList(); return }
        SubmissionService.backend.listMySubmissions(user) { r ->
            runOnUiThread {
                r.fold({ subs ->
                    val rows = subs
                        .filter { !it.note.isNullOrBlank() || it.essayScore != null }
                        .sortedByDescending { it.gradedAtMillis ?: it.createdAtMillis ?: 0L }
                        .map { s ->
                            // اسم الدرس من التطبيق؛ ولو مش معروف بنقول كده بدل ما نطبع رقم داخلي.
                            // The lesson's name from the app; when it is unknown the row says so
                            // instead of printing an internal id.
                            val title = try { LessonRepository.lesson(this, s.lessonId)?.title } catch (e: Throwable) { null }
                                ?: getString(R.string.notice_unknown_lesson)
                            NoticeRowUi(
                                id = s.docId,
                                title = title,
                                gradeLine = s.essayScore?.let { getString(R.string.notice_essay_grade, toArabicDigitsOf(it), toArabicDigitsOf(com.maat.legal.lessons.ESSAY_MAX_SCORE)) },
                                noteLine = s.note?.takeIf { it.isNotBlank() }?.let { getString(R.string.notice_teacher_note, it) },
                                whenLine = whenLine(s.gradedAtMillis ?: s.createdAtMillis)
                            )
                        }
                    uiState.rows = rows
                }, { uiState.rows = emptyList() })
            }
        }
    }

    private fun whenLine(ms: Long?): String {
        if (ms == null) return getString(R.string.notice_no_date)
        val c = Calendar.getInstance().also { it.timeInMillis = ms }
        val time = SimpleDateFormat("HH:mm", Locale.US).format(Date(ms))
        return getString(
            R.string.msg_when,
            toArabicDigitsOf(c.get(Calendar.DAY_OF_MONTH)),
            toArabicDigitsOf(c.get(Calendar.MONTH) + 1),
            toArabicDigitsOf(c.get(Calendar.YEAR)),
            time.toArabicDigits()
        )
    }
}
