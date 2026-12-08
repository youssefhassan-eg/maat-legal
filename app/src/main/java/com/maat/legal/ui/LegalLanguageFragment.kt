package com.maat.legal.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.maat.legal.R
import com.maat.legal.databinding.FragmentLessonsBinding
import com.maat.legal.lessons.LessonRepository
import com.maat.legal.ui.compose.CurriculumScreen
import com.maat.legal.ui.compose.MaatTheme

/**
 * شاشة المنهج بقت Compose: سطر الطالب، وتنبيه المعلم لو محتاج تأكيد، وسطر الأعداد، وبعدهم
 * الوحدات والدروس. المحتوى نفسه لسه من LessonRepository، والحالة بتتحدث زي الأول.
 *
 * The curriculum is Compose now: the student's line, the teacher's note when it applies, the
 * counts line, then the units and lessons. The content still comes from LessonRepository and the
 * state is refreshed the same way it was.
 */
class LegalLanguageFragment : BaseFragment() {

    private var _binding: FragmentLessonsBinding? = null
    private val binding get() = _binding!!

    /** اللي الشاشة بترسمه: سطر الطالب، سطر الأعداد، وتنبيه المعلم لما يلزم. */
    /** What the screen draws: the student's line, the counts line, and the teacher note when it applies. */
    private val paragraph = mutableStateOf("")
    private val passedLine = mutableStateOf("")
    private val passed = mutableStateOf(0)
    private val lessonTotal = mutableStateOf(0)
    private val profileLine = mutableStateOf("")
    private val hint = mutableStateOf("")
    private val teacherNote = mutableStateOf<String?>(null)
    /** سطر المدرّس بدل شريط التقدّم، وفاضي لأي حساب تاني. / The teacher's line instead of the bar. */
    private val teacherLine = mutableStateOf<String?>(null)
    private val rows = mutableStateOf<List<Row>>(emptyList())

    /** الصفوف وسطور الشاشة زي ما اترسموا، عشان الاختبارات تقرا اللي قارئ الشاشة بيقراه. */
    /** The rows and lines as they were drawn, so tests read what a screen reader reads. */
    val renderedRows: List<Row> get() = rows.value
    val renderedParagraph: String get() = paragraph.value
    val renderedPassedLine: String get() = passedLine.value
    val renderedPassed: Int get() = passed.value
    val renderedLessonTotal: Int get() = lessonTotal.value
    val renderedProfile: String get() = profileLine.value
    val renderedHint: String get() = hint.value
    val renderedTeacherNote: String? get() = teacherNote.value
    /** سطر المدرّس بدل شريط التقدّم، وفاضي لأي حساب تاني. / The teacher's line instead of the bar, null otherwise. */
    val renderedTeacherLine: String? get() = teacherLine.value

    override val headingView: View? get() = _binding?.heading

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state:Bundle?): View {
        _binding = FragmentLessonsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        buildRows()

binding.compose.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        binding.compose.setContent {
            MaatTheme {
                CurriculumScreen(
                    paragraph = paragraph.value,
                    passedLine = passedLine.value,
                    passed = passed.value,
                    lessonTotal = lessonTotal.value,
                    profileLine = profileLine.value,
                    teacherNote = teacherNote.value,
                    teacherNoteLine = teacherNote.value.orEmpty(),
                    hint = hint.value,
                    rows = rows.value,
                    teacherLine = teacherLine.value,
                    onVerifySend = { verify(send = true) },
                    onVerifyCheck = { verify(send = false) }
                )
            }
        }
        refreshProfile()
    }

    private fun buildRows() {
        val ctx = requireContext()
        val out = ArrayList<Row>()
        // الخريج مالوش دروس: القايمة بتفضل فاضية والسطر بيقول السبب، وده نفس سطر شاشة الدرس.
        // A graduate has no lessons: the list stays empty and the line says why, the same line the
        // lesson screen shows.
        val signedIn = com.maat.legal.lessons.SubmissionService.backend.currentUser()
        if (com.maat.legal.lessons.StudentProfile.isGraduate(ctx, signedIn?.uid, signedIn?.email)) {
            hint.value = getString(R.string.lesson_graduate_none)
            rows.value = emptyList()
            return
        }
        try {
            val units = LessonRepository.curriculum(ctx)
            val all = units.flatMap { it.lessons }
            val uid = com.maat.legal.lessons.SubmissionService.backend.currentUser()?.uid
            for (unit in units) {
                out.add(Row(text = unit.title, isHeader = true))
                for (l in unit.lessons) {
                    val id = l.lessonId
                    val locked = if (id != null && uid != null) com.maat.legal.lessons.LessonGate.blocker(ctx, uid, id) != null else false
                    // A signed-in account is never told to sign in: the status says what the tap does.
                    // الحالة كلمة واحدة، لأن الشرح مكتوب مرة واحدة فوق القائمة.
                    // One word per state, since the explanation sits once above the list.
                    val status = getString(
                        when {
                            !l.available -> R.string.lesson_state_soon
                            locked -> R.string.lesson_state_locked
                            else -> R.string.lesson_state_open
                        }
                    )
                    val open = l.available && !locked
                    out.add(Row(
                        text = "${l.label}: ${l.title}\n$status",
                        description = "${l.label}، ${l.title}، $status",
                        kind = RowKind.TILE,
                        tone = if (open) 1 else 0,
                        icon = if (!l.available) 0 else if (locked) R.drawable.ic_lock else R.drawable.ic_book_open,
                        onClick = when {
                            id == null -> null
                            locked -> ({ Toast.makeText(ctx, R.string.lesson_locked_message, Toast.LENGTH_SHORT).show() })
                            else -> ({ startActivity(Intent(ctx, LessonActivity::class.java).putExtra(LessonActivity.EXTRA_LESSON_ID, id)) })
                        }
                    ))
                }
            }
        } catch (e: Exception) { /* an unreadable curriculum shows an empty list, not a crash */ }
        rows.value = out
    }

    /** زرار تأكيد حساب المعلم: يبعت التحقق أو يعيد قراءة الحساب، والنتيجة بتتقال في التنبيه. */
    /** The teacher's verification buttons: send the check or read the account again, and say the result. */
    private fun verify(send: Boolean) {
        val backend = com.maat.legal.lessons.SubmissionService.backend
        if (send) {
            backend.sendVerification { r ->
                teacherNote.value = r.fold({ getString(R.string.verify_sent) }, { getString(R.string.verify_failed) })
            }
        } else {
            backend.reloadUser { r ->
                if (r.isSuccess) refreshProfile() else teacherNote.value =getString(R.string.verify_still)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshProfile()
        // الدرس اللي اتاجتاز للتو لازم يفتح اللي بعده من غير ما الشاشة تتعاد.
        // A lesson just passed must unlock the next one without the screen being recreated.
        if (_binding != null) buildRows()
    }

    /**
     * The line above the curriculum. The sentence about signing in appears only when nobody is signed in,
     * so a signed-in student never reads a contradiction above his own email.
     */
    private fun hintFor(total: Int, units: Int, available: Int, signedIn: Boolean): String {
        val t = com.maat.legal.util.toArabicDigitsOf(total)
        val u = com.maat.legal.util.toArabicDigitsOf(units)
        val a = com.maat.legal.util.toArabicDigitsOf(available)
        return when {
            signedIn && available == total -> getString(R.string.lessons_hint_all_signed, t, u)
            signedIn -> getString(R.string.lessons_hint_counts_signed, t, u, a)
            available == total -> getString(R.string.lessons_hint_all, t, u)
            else -> getString(R.string.lessons_hint_counts, t, u, a)
        }
    }

    /** بعد ما الدور يتحدّث من السحابة: القايمة وسطر الملف بيترسموا تاني على الدور الجديد. */
    /** After the role is refreshed from the cloud: the list and the profile line are drawn again on the new role. */
    internal fun refreshRole() {
        if (_binding == null) return
        buildRows()
        refreshProfile()
    }

    /** The student's own line: passed lessons, average and level, plus why the teacher panel is missing when it is. */
    private fun refreshProfile() {
        if (_binding == null) return
        val ctx = context ?: return
        val backend = com.maat.legal.lessons.SubmissionService.backend
        val user = backend.currentUser()
        val units = try { LessonRepository.curriculum(ctx) } catch (e: Exception) { emptyList() }
        val all = units.flatMap { it.lessons }
        hint.value = hintFor(all.size, units.size, all.count { it.available }, user != null)
        val r = com.maat.legal.lessons.StudentProfile.compute(ctx, user?.uid.orEmpty())
        paragraph.value = getString(R.string.curriculum_paragraph)
        passed.value = r.passed
        lessonTotal.value = all.size
        passedLine.value = getString(
            R.string.lessons_passed_line,
            com.maat.legal.util.toArabicDigitsOf(r.passed),
            com.maat.legal.util.toArabicDigitsOf(all.size)
        )
        val average = if (r.attempted == 0) getString(R.string.profile_no_average)
        else getString(R.string.profile_percent, com.maat.legal.util.toArabicDigitsOf(r.average))
        // المدرّس مش طالب: مفيش شريط تقدّم ولا عدّ دروس ناجحة، وبدالهم سطره هو.
        // A teacher is not a student: no progress bar and no passed-lesson count, and their own line
        // stands in their place.
        val email = user?.email
        val isTeacher = com.maat.legal.lessons.Accounts.isTeacher(ctx, email)
        teacherLine.value = if (isTeacher) getString(R.string.exam_teacher_only) else null
        profileLine.value = if (isTeacher) getString(
            R.string.profile_line_teacher,
            com.maat.legal.lessons.StudentProfile.roleName(ctx, email, user?.uid),
            (email ?: getString(R.string.account_signed_out)).trimEnd('.')
        ) else getString(
            R.string.profile_line,
            com.maat.legal.lessons.StudentProfile.roleName(ctx, user?.email, user?.uid),
            // النقطة في آخر «لم يسجّل الدخول.» كانت بتطلع نقطتين ورا بعض في السطر.
            // The full stop on "signed out." used to leave two dots in the line.
            (user?.email ?: getString(R.string.account_signed_out)).trimEnd('.'),
            com.maat.legal.util.toArabicDigitsOf(r.passed),
            com.maat.legal.util.toArabicDigitsOf(all.size),
            average,
            com.maat.legal.lessons.StudentProfile.levelName(ctx, r.level)
        )
        val unverified = isTeacher && !backend.isEmailVerified()
        teacherNote.value = if (unverified) getString(R.string.teacher_note_unverified, email) else null
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
