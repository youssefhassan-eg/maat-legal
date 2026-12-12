package com.maat.legal.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.maat.legal.ui.compose.ReportLine
import com.maat.legal.ui.compose.StudentFileScreen
import com.maat.legal.R
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.StudentReport
import com.maat.legal.lessons.StudentReportBuilder
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.util.dp
import com.maat.legal.util.toArabicDigits
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * One student's file for the teacher: the lessons he handed in, the exam result worked out from
 * his own answers, his essay state, the assignments he finished and his last activity.
 * Every number is spoken as a full sentence and says what it was computed from.
 * The teacher-only read is enforced by the Firestore rules, not by this screen.
 */
@AndroidEntryPoint
class StudentFileActivity : BaseActivity() {

    /** صاحب القراءة: الثلاث قراءات ونتيجتها، فلفّ الشاشة مش بيعيد القراءة. */
    /** The owner of the read: the three reads and their result, so a rotation does not read again. */
    private val viewModel: StudentFileViewModel by viewModels()


    companion object {
        const val EXTRA_UID = "student_uid"
        const val EXTRA_NAME = "student_name"
        const val EXTRA_EMAIL = "student_email"
    }

    /** مكان دراسة الطالب زي ما هو على مستنده. */
    private var place = com.maat.legal.lessons.UserPlace()
    /** سطر الكود: موثّق بكود طالب أو خريج، أو حساب قديم، أو لسه محتاج كود. */
    private var verifyLine = ""
    /** سطور الملف زي ما الشاشة بترسمها، عشان الاختبارات تقرا اللي قارئ الشاشة بيقراه. */
    val rendered = LinkedHashMap<String, String>()
    private val header = mutableStateOf<List<String>>(emptyList())
    private val status = mutableStateOf("")
    private val lines = mutableStateOf<List<ReportLine>>(emptyList())

    /**
     * اسم زرار المحادثة ووصفه زي ما الشاشة بتعرضهم؛ الاختبار بيقراهم عشان يتأكد إن اللي بيتقال
     * للقارئ الصوتي هو اللي إحنا عايزينه بالظبط.
     * The conversation button's text and description as the screen shows them; the test reads them to
     * check that what reaches the screen reader is exactly what is meant.
     */
    internal val messageLabel = mutableStateOf("")
    internal val messageHint = mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: backdrop, bar and content in a single composition.
        setScreenContent {
            StudentFileScreen(
                                    header = header.value,
                                    status = status.value,
                                    lines = lines.value,
                                    messageLabel = messageLabel.value,
                                    messageHint = messageHint.value,
                                    onMessage = if (messageLabel.value.isBlank()) null else ::openMessage
                                )
        }
        title = getString(R.string.student_file_title)
        val me = SubmissionService.backend.currentUser()
        if (!Accounts.isTeacher(this, me?.email)) {
            put("student_file_denied", getString(R.string.student_file_denied))
            header.value = listOf(getString(R.string.student_file_denied))
            return
        }
        val name = intent.getStringExtra(EXTRA_NAME).orEmpty().ifBlank { intent.getStringExtra(EXTRA_EMAIL).orEmpty() }
        val who = getString(R.string.student_file_who, name)
        val note = getString(R.string.student_file_note)
        // الشريط العلوي بيقول اسم الشاشة، فمفيش سطر تاني بيقول نفس الاسم.
        // The top bar already says the screen's name, so no second line repeats it.
        header.value = listOf(who, note)
        put("student_file_who", who)
        put("student_file_note", note)
        // زرار المحادثة: بيظهر لما الطالب معروف بمعرّفه، ووصفه بيقول لمين الرسالة بتروح.
        // The conversation button: it shows when the student is known by id, and its description says
        // who the message reaches.
        val uid = intent.getStringExtra(EXTRA_UID).orEmpty()
        if (uid.isNotBlank()) {
            messageLabel.value = getString(R.string.contacts_message)
            messageHint.value = getString(R.string.student_file_message_hint, name)
        }
        // القراءة مرة واحدة من صاحبها، والحالة اللي وصلها بتترسم فورًا قبل ما الشاشة تسمع.
        // The read happens once in its owner, and the state it already holds is drawn at once before
        // the screen starts listening.
        viewModel.load(uid)
        render(viewModel.state.value)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { render(it) }
            }
        }
    }

    /** السطر بيتحفظ بالاسم اللي الاختبار بيدور عليه، وبيظهر في الشاشة في نفس الوقت. */
    private fun put(tag: String, text: String) {
        rendered[tag] = text
        lines.value = lines.value + ReportLine(text)
    }

    /**
     * تحويل حالة القراءة لسطور الشاشة: فشل بكوده، أو تقرير مبني من التسليمات والتكليفات وسطر الحساب.
     * بناء التقرير بيحتاج Context (أسماء الدروس)، فمكانه هنا مش في الـViewModel.
     *
     * Turning the read state into the screen's lines: a failure with its code, or a report built from
     * the submissions, the done marks and the account row. Building the report needs a Context (the
     * lessons' names), so it belongs here rather than in the ViewModel.
     */
    private fun render(state: StudentFileState) {
        if (state.loading) {
            say(getString(R.string.student_file_loading))
            return
        }
        val code = state.failure
        if (code != null) {
            say(getString(R.string.student_file_failed, code))
            return
        }
        val uid = intent.getStringExtra(EXTRA_UID).orEmpty()
        val row = state.row
        // الكود ونوعه من مستند الحساب، والحساب اللي مالوش حقل بيتقري قديم مش موقوف.
        // The code and its type come from the account document; an account with no field reads as
        // old, never as blocked.
        verifyLine = when {
            row == null -> ""
            !row.verified -> getString(R.string.student_file_code_missing)
            row.codeType == com.maat.legal.lessons.AccessCode.TYPE_TEACHER ->
                getString(R.string.student_file_code_teacher, row.code)
            row.codeType == com.maat.legal.lessons.AccessCode.TYPE_GRADUATE ->
                getString(R.string.student_file_code_graduate, row.code)
            row.codeType == com.maat.legal.lessons.AccessCode.TYPE_STUDENT ->
                getString(R.string.student_file_code_student, row.code)
            else -> getString(R.string.student_file_code_legacy)
        }
        place = com.maat.legal.lessons.UserPlace(
            row?.governorate.orEmpty(), row?.university.orEmpty(), row?.faculty.orEmpty()
        )
        val report = StudentReportBuilder.build(
            this,
            uid,
            state.submissions,
            state.done,
            row?.lastSeenMillis
        )
        render(report)
    }

    private fun render(r: StudentReport) {
        rendered.clear()
        lines.value = emptyList()
        // المحافظة والجامعة والكلية بيظهروا الأول، وبعدهم الأرقام.
        // The governorate, university and faculty come first, then the numbers.
        if (place.governorate.isNotEmpty()) put("sf_governorate", getString(R.string.student_file_governorate, place.governorate))
        // الخريج بيتقري «خريج» بدل الكود المخزّن.
        // A graduate reads as "Graduate" rather than the stored code.
        val uniText = if (com.maat.legal.data.Universities.isGraduate(place.university)) getString(R.string.university_graduate) else place.university
        if (uniText.isNotEmpty()) put("sf_university", getString(R.string.student_file_university, uniText))
        if (place.faculty.isNotEmpty()) put("sf_faculty", getString(R.string.student_file_faculty, place.faculty))
        // سطر الكود بعد مكان الدراسة وقبل الأرقام: هو جزء من هوية الحساب.
        // The code line sits after the study place and before the numbers: it is part of the account's identity.
        if (verifyLine.isNotEmpty()) put("sf_code", verifyLine)
        if (r.lessons.isEmpty()) {
            put("student_file_no_data", getString(R.string.student_file_no_data))
        } else {
            put("sf_exams", getString(R.string.student_file_exams, r.examsTaken.toArabicDigits()))
            put("sf_questions", getString(R.string.student_file_questions, r.rightTotal.toArabicDigits(), r.questionTotal.toArabicDigits()))
            val avg = r.averagePercent
            if (avg == null) put("sf_average", getString(R.string.student_file_no_average))
            else put("sf_average", getString(R.string.student_file_average, avg.toArabicDigits(), r.examsTaken.toArabicDigits()))
            put("sf_essays", getString(R.string.student_file_essays, r.essaysSubmitted.toArabicDigits(), r.essaysGraded.toArabicDigits()))
            put("sf_assignments", getString(R.string.student_file_assignments, r.assignmentsDone.toArabicDigits()))
            val last = r.lastActivityMillis
            put(
                "sf_last",
                if (last == null) getString(R.string.student_file_last_none) else getString(R.string.student_file_last, date(last))
            )
            rendered["student_file_lessons_heading"] =getString(R.string.student_file_lessons_heading)
            lines.value = lines.value +ReportLine(getString(R.string.student_file_lessons_heading), isHeading = true)
            r.lessons.forEach { line ->
                val body = if (line.total > 0)
                    getString(R.string.student_file_lesson_line, line.title, line.right.toArabicDigits(), line.total.toArabicDigits(), line.percent.toArabicDigits())
                else getString(R.string.student_file_lesson_no_exam, line.title)
                val essay = when {
                    !line.essaySubmitted -> ""
                    line.essayScore != null -> " " +getString(R.string.student_file_lesson_essay_graded, line.essayScore.toArabicDigits())
                    else -> " " + getString(R.string.student_file_lesson_essay_waiting)
                }
                put("sf_lesson_${line.lessonId}", body + essay)
            }
        }
        say(getString(R.string.student_file_ready))
    }

    private fun date(ms: Long): String =
        SimpleDateFormat("d MMM yyyy، h:mm a", Locale("ar", "EG")).format(Date(ms)).toArabicDigits()

    /** سطر الحالة بيتعلن لوحده لما يتغير. */
    private fun say(s: String) {
        status.value = s
    }

    /**
     * محادثة مع الطالب من ملفه: شاشة الرسائل بتفتح على محادثة معاه هو، والرسالة بتروح له مش لصندوق
     * المعلمين.
     * A conversation with the student from his file: the messages screen opens on a conversation with
     * him, and the message goes to him, not to the teachers' inbox.
     */
    internal fun openMessage() {
        val uid = intent.getStringExtra(EXTRA_UID).orEmpty()
        if (uid.isBlank()) return
        val email = intent.getStringExtra(EXTRA_EMAIL).orEmpty()
        val name = intent.getStringExtra(EXTRA_NAME).orEmpty().ifBlank { email }
        startActivity(MessagesActivity.intentForStudent(this, uid, name, email))
    }

    @Suppress("unused")
    private fun openFrom(context: android.content.Context, uid: String, name: String, email:String) {
        context.startActivity(Intent(context, StudentFileActivity::class.java)
            .putExtra(EXTRA_UID, uid).putExtra(EXTRA_NAME, name).putExtra(EXTRA_EMAIL, email))
    }
}
