package com.maat.legal.ui

import android.os.Bundle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.maat.legal.R
import com.maat.legal.lessons.LessonRepository
import com.maat.legal.lessons.SubmissionRow
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.failureCode
import com.maat.legal.ui.compose.TeacherDetail
import com.maat.legal.ui.compose.TeacherRow
import com.maat.legal.ui.compose.TeacherScreen
import com.maat.legal.util.toArabicDigitsOf

/**
 * شاشة المعلم بقت Compose: لستة التسليمات، والتسليم المفتوح بخانتي الملاحظة والدرجة والحفظ.
 * القراءة والكتابة في فايربيز زي ما هي، والتحقق من إن الحساب معلم لسه زي الأول.
 *
 * The teacher's screen is Compose now: the list of submissions, and the open submission with its
 * note and grade fields and the save button. Reading and writing in Firebase are unchanged, and so
 * is the check that the account is the teacher's.
 */
class TeacherActivity : BaseActivity() {

    private var rows: List<SubmissionRow> = emptyList()
    private var loading = false
    private var saving = false
    private var announceVerified = false

    /** الشاشة بترسم: سطر الحالة، واللستة أو التسليم المفتوح. */
    /** What the screen draws: the status line, and either the list or the open submission. */
    private val status = mutableStateOf("")
    private val listRows = mutableStateOf<List<TeacherRow>?>(emptyList())
    private val detail = mutableStateOf<TeacherDetail?>(null)

    // خانتي التسليم المفتوح: بيتكتبوا في الحالة وبيتقروا عند الحفظ.
    // The open submission's two fields: written in state and read on save.
    private var noteText = ""
    private var gradeText = ""

    /** سطور الشاشة بالاسم، عشان الاختبارات تقرا اللي قارئ الشاشة بيقراه. */
    /** The screen's lines by name, so tests read what a screen reader reads. */
    val rendered = LinkedHashMap<String, String>()
    /** فتح تسليم من اللستة بالاسم، وكتابة الخانتين، والضغط على حفظ — للاختبارات. */
    /** Opening a submission by name, typing in the two fields, and pressing save — for the tests. */
    private val rowOpen = LinkedHashMap<String, () -> Unit>()
    val statusText: String get() = status.value
    val saveStatusText: String get() = rendered["teacher_save_status"].orEmpty()
    val hasSaveAction: Boolean get() = detail.value != null
    fun openRow(docId: String) { rowOpen[docId]?.invoke() }
    fun typeNote(v: String) { noteText = v; detail.value = detail.value?.copyWithNote(v) }
    fun typeGrade(v: String) { gradeText = v; detail.value = detail.value?.copyWithGrade(v) }
    fun pressSave() { detail.value?.onSave?.invoke() }
    fun pressRefresh() { refreshThenLoad() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: backdrop, bar and content in a single composition.
        setScreenContent {
            TeacherScreen(
                                    heading = getString(R.string.teacher_heading),
                                    status = status.value,
                                    refreshLabel = getString(R.string.teacher_refresh),
                                    onRefresh = { refreshThenLoad() },
                                    rows = listRows.value,
                                    detail = detail.value
                                )
        }
        title = getString(R.string.teacher_heading)
        refreshThenLoad(pressed = false)
    }

    /** Asks Firebase for the account state again (reload and a fresh token) before reading the list. */
    private fun refreshThenLoad(pressed: Boolean = true) {
        if (loading) return
        say(getString(R.string.teacher_loading))
        val wasVerified = SubmissionService.backend.isEmailVerified()
        SubmissionService.backend.reloadUser { r ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                announceVerified = !wasVerified
                val ok = r.isSuccess && SubmissionService.backend.isEmailVerified()
                if (!ok) {
                    detail.value = null
                    listRows.value = emptyList()
                    say((if (pressed) getString(R.string.teacher_still_unverified) + " " else "") + getString(R.string.teacher_need_verified))
                } else load()
            }
        }
    }

    private fun load() {
        if (loading) return
        if (!SubmissionService.backend.isEmailVerified()) {
            detail.value = null
            listRows.value = emptyList()
            say(getString(R.string.teacher_need_verified))
            return
        }
        loading = true
        say(getString(R.string.teacher_loading))
        SubmissionService.backend.listSubmissions { r ->
            runOnUiThread {
                loading = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                r.fold({ list ->
                    // المدرّس مابيظهرش في لستة الطلاب: تسليماته هو (لو فيه قديم من قبل ما يبقى مدرّس)
                    // مش شغل اللوحة، ومكانها مش هنا.
                    // A teacher does not appear in the students' list: their own submissions (if any are
                    // left from before they became a teacher) are not the panel's work and do not belong
                    // in that list.
                    val me = SubmissionService.backend.currentUser()
                    val others = list.filter {
                        !it.userId.equals(me?.uid) && !it.email.equals(me?.email, true)
                    }
                    rows = others.sortedByDescending { it.lessonId }
                    renderList()
                    if (announceVerified) {
                        announceVerified = false
                        say(getString(R.string.teacher_now_verified) + " " + status.value)
                    }
                }, { e ->
                    val code = failureCode(e)
                    say(
                        getString(R.string.teacher_load_failed) + " (" + code + ")" +
                            if (code.contains("PERMISSION_DENIED")) ". " +getString(R.string.teacher_denied_hint) else ""
                    )
                })
            }
        }
    }

    private fun lessonName(id: String): String = try {
        LessonRepository.lesson(this, id)?.title?.takeIf { it.isNotBlank() } ?: id
    } catch (e: Throwable) {
        id
    }

    private fun summary(row: SubmissionRow): String {
        val derived = com.maat.legal.lessons.ExamScorer.score(this, row)
        val exam = if (derived != null)
            getString(R.string.teacher_row_desc_exam, toArabicDigitsOf(derived.first), toArabicDigitsOf(derived.second))
        else getString(R.string.teacher_exam_none_short)
        val essay = when {
            row.essay.isNullOrBlank() -> getString(R.string.teacher_essay_missing)
            row.essayScore != null -> getString(R.string.teacher_essay_graded, toArabicDigitsOf(row.essayScore))
            else -> getString(R.string.teacher_essay_ungraded)
        }
        return getString(R.string.teacher_row_desc, row.email, lessonName(row.lessonId), exam, essay)
    }

    private fun renderList() {
        detail.value = null
        rendered.clear()
        rowOpen.clear()
        if (rows.isEmpty()) {
            say(getString(R.string.teacher_empty))
            listRows.value = emptyList()
            return
        }
        say(getString(R.string.teacher_count, toArabicDigitsOf(rows.size)))
        listRows.value = rows.map { row ->
            val line = summary(row)
            rendered["row_" + row.docId] = line
            rowOpen[row.docId] = { showDetail(row) }
            TeacherRow(line) { showDetail(row) }
        }
    }

    private fun showDetail(row: SubmissionRow) {
        listRows.value = null
        rendered.clear()
        say(row.email + " — " + lessonName(row.lessonId))

        val exam = com.maat.legal.lessons.ExamScorer.score(this, row)
        val examLine = if (exam != null && exam.second > 0) {
            val pct = exam.first * 100 / exam.second
            getString(R.string.teacher_exam_line, toArabicDigitsOf(exam.first), toArabicDigitsOf(exam.second), toArabicDigitsOf(pct))
        } else getString(R.string.teacher_exam_none)
        rendered["detail_exam"] = examLine

        val answerLines = ArrayList<String>()
        if (row.answers.isNotEmpty()) {
            val bank = try { LessonRepository.lesson(this, row.lessonId)?.bank.orEmpty() } catch (e: Throwable) { emptyList() }
            row.answers.forEachIndexed { i, a ->
                val verdict = getString(if (com.maat.legal.lessons.ExamScorer.isRight(bank, a)) R.string.summary_right else R.string.summary_wrong)
                val line = getString(R.string.teacher_answer_line, toArabicDigitsOf(i + 1), verdict, a.question, a.chosen)
                rendered["detail_answer_$i"] = line
                answerLines += line
            }
        }

        val essayText = row.essay?.takeIf { it.isNotBlank() } ?:getString(R.string.teacher_essay_missing)
        rendered["detail_essay"] = essayText

        noteText = row.note.orEmpty()
        gradeText = row.essayScore?.let { toArabicDigitsOf(it) }.orEmpty()
        rendered["teacher_save_status"] = ""
        rendered["teacher_grade_label"] = getString(R.string.teacher_grade_label) + ". " +getString(R.string.teacher_grade_expect)
        rendered["teacher_note_label"] = getString(R.string.teacher_note_label)

        detail.value = TeacherDetail(
            examLine = examLine,
            answerLines = answerLines,
            essayHeading = getString(R.string.teacher_essay_heading),
            essayText = essayText,
            gradeHeading = getString(R.string.teacher_grade_heading),
            noteLabel = getString(R.string.teacher_note_label),
            note = noteText,
            gradeLabel = getString(R.string.teacher_grade_label) + ". " +getString(R.string.teacher_grade_expect),
            grade = gradeText,
            saveStatus = "",
            saveLabel = getString(R.string.teacher_save),
            // الزرار ده بيرجّع للستة جوّه الشاشة، وسهم الشريط العلوي هو اللي بيخرج منها، فاسمه
            // بيقول اللي بيعمله بدل ما يقول «رجوع» تاني.
            // This button returns to the list inside the screen, while the top bar arrow is what
            // leaves it, so its name says what it does instead of saying "back" a second time.
            backLabel = getString(R.string.teacher_back_to_list),
            onNote = { v ->
                noteText = v
                detail.value = detail.value?.copyWithNote(v)
            },
            onGrade = { v ->
                gradeText = v
                detail.value = detail.value?.copyWithGrade(v)
            },
            onSave = { save(row) },
            onBack = { renderList() }
        )
    }

    /** Accepts Arabic-Indic or Latin digits. Empty means no essay grade; -1 means invalid. */
    private fun parseGrade(text: String): Int? {
        val latin = text.trim().map { c -> if (c in '٠'..'٩') ('0' + (c - '٠')) else c }.joinToString("")
        if (latin.isEmpty()) return null
        val n = latin.toIntOrNull() ?: return -1
        return if (n in 0..100) n else -1
    }

    private fun save(row: SubmissionRow) {
        if (saving) return
        val g = parseGrade(gradeText)
        if (g == -1) {
            saySave(getString(R.string.teacher_grade_invalid))
            return
        }
        saving = true
        saySave(getString(R.string.teacher_saving))
        SubmissionService.backend.saveGrade(row, noteText.trim(), g, graderEmail) { r ->
            runOnUiThread {
                saving = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                r.fold({ saySave(getString(R.string.teacher_saved)) }, { e ->
                    val code = failureCode(e)
                    saySave(
                        getString(R.string.teacher_save_failed) + " (" + code + ")" +
                            if (code.contains("PERMISSION_DENIED")) ". " +getString(R.string.teacher_denied_hint) else ""
                    )
                })
            }
        }
    }

    /** سطر الحالة بيتعلن لوحده لما يتغير. */
    /** The status line is announced on its own when it changes. */
    private fun say(s: String) {
        status.value = s
    }

    /** نتيجة الحفظ بتتقال في سطر التسليم المفتوح، ومحفوظة للاختبار. */
    /** The save result is spoken in the open submission's own line, and kept for the test. */
    private fun saySave(s: String) {
        rendered["teacher_save_status"] = s
        detail.value = detail.value?.copyWithSaveStatus(s)
    }

    /** اللي صحّح هو الحساب اللي مسجّل دخول، مش إيميل مكتوب في الكود. */
    /** Whoever graded is the signed-in account, not an email written in the code. */
    private val graderEmail: String get() =SubmissionService.backend.currentUser()?.email.orEmpty()
}

private fun TeacherDetail.copyWithNote(v: String) = TeacherDetail(
    examLine, answerLines, essayHeading, essayText, gradeHeading, noteLabel, v, gradeLabel, grade,
    saveStatus, saveLabel, backLabel, onNote, onGrade, onSave, onBack
)

private fun TeacherDetail.copyWithGrade(v: String) = TeacherDetail(
    examLine, answerLines, essayHeading, essayText, gradeHeading, noteLabel, note, gradeLabel, v,
    saveStatus, saveLabel, backLabel, onNote, onGrade, onSave, onBack
)

private fun TeacherDetail.copyWithSaveStatus(v: String) = TeacherDetail(
    examLine, answerLines, essayHeading, essayText, gradeHeading, noteLabel, note, gradeLabel, grade,
    v, saveLabel, backLabel, onNote, onGrade, onSave, onBack
)
