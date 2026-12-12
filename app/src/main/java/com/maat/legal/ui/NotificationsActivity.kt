package com.maat.legal.ui

import android.os.Bundle
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.maat.legal.R
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.LessonRepository
import com.maat.legal.lessons.SubmissionRow
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.compose.NoticeRowUi
import com.maat.legal.ui.compose.NotificationsScreen
import com.maat.legal.ui.compose.NotificationsUiState
import com.maat.legal.util.toArabicDigits
import dagger.hilt.android.AndroidEntryPoint
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * صندوق إشعارات الطالب: الدرجة اللي حطها المعلم وملاحظته على كل درس، الأحدث الأول. دي حاجة غير
 * الرسائل: مفيش رد هنا، الرد مكانه شاشة الرسائل.
 *
 * The student's notices box: the grade the teacher put and their note on each lesson, newest first.
 * This is not the messages: there is no reply here, the reply lives in the messages screen.
 */
@AndroidEntryPoint
class NotificationsActivity : BaseActivity() {

    internal lateinit var uiState: NotificationsUiState

    /** صاحب الحالة: بيقرا التسليمات ويصفّيها ويرتبها، والشاشة بترسم اللي بيوصله. */
    /** The owner of the state: it reads the submissions, filters and orders them, and the screen draws it. */
    private val viewModel: NotificationsViewModel by viewModels()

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
        // صندوق إشعارات الطالب: حساب المدرّس مالوش نتائج طالب، فالصندوق بيفضل فاضي ومفيش قراءة أصلًا.
        // The student's notices box: a teacher's account has no student results, so the box stays empty
        // and nothing is read at all.
        val user = SubmissionService.backend.currentUser()
        if (user != null && !Accounts.isTeacher(this, user.email)) viewModel.load()
        render(viewModel.state.value)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { render(it) }
            }
        }
    }

    /**
     * تحويل الحالة لنصوص الشاشة: اسم الدرس، وصيغة الدرجة، وصيغة الوقت كلها هنا، والـViewModel مالوش
     * دعوة بيها.
     *
     * Turning the state into the screen's text: the lesson's name, the grade's shape and the time's
     * shape all live here, and the ViewModel has nothing to do with them.
     */
    private fun render(state: NotificationsState) {
        uiState.rows = state.rows.map { s -> row(s) }
    }

    /** صف إشعار واحد من تسليمة. / One notice row from one submission. */
    private fun row(s: SubmissionRow): NoticeRowUi {
        // اسم الدرس من التطبيق؛ ولو مش معروف بنقول كده بدل ما نطبع رقم داخلي.
        // The lesson's name from the app; when it is unknown the row says so instead of printing an
        // internal id.
        val title = try { LessonRepository.lesson(this, s.lessonId)?.title } catch (e: Throwable) { null }
            ?: getString(R.string.notice_unknown_lesson)
        return NoticeRowUi(
            id = s.docId,
            title = title,
            gradeLine = s.essayScore?.let {
                getString(R.string.notice_essay_grade, it.toArabicDigits(), com.maat.legal.lessons.ESSAY_MAX_SCORE.toArabicDigits())
            },
            noteLine = s.note?.takeIf { it.isNotBlank() }?.let { getString(R.string.notice_teacher_note, it) },
            whenLine = whenLine(s.gradedAtMillis ?: s.createdAtMillis)
        )
    }

    private fun whenLine(ms: Long?): String {
        if (ms == null) return getString(R.string.notice_no_date)
        val c = Calendar.getInstance().also { it.timeInMillis = ms }
        val time = SimpleDateFormat("HH:mm", Locale.US).format(Date(ms))
        return getString(
            R.string.msg_when,
            (c.get(Calendar.DAY_OF_MONTH)).toArabicDigits(),
            (c.get(Calendar.MONTH) + 1).toArabicDigits(),
            (c.get(Calendar.YEAR)).toArabicDigits(),
            time.toArabicDigits()
        )
    }
}
