package com.maat.legal.ui

import android.os.Bundle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.maat.legal.R
import com.maat.legal.lessons.LessonRepository
import com.maat.legal.lessons.SubmissionGroup
import com.maat.legal.lessons.SubmissionRow
import com.maat.legal.lessons.groupSubmissions
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.failureCode
import com.maat.legal.ui.compose.TeacherDetail
import com.maat.legal.ui.compose.TeacherRow
import com.maat.legal.ui.compose.TeacherScreen
import com.maat.legal.util.toArabicDigits

/**
 * شاشة المعلم بقت Compose: لستة التسليمات، والتسليم المفتوح بخانتي الملاحظة والدرجة والحفظ.
 * القراءة والكتابة في فايربيز زي ما هي، والتحقق من إن الحساب معلم لسه زي الأول.
 */
class TeacherActivity : BaseActivity() {

    private var groups: List<SubmissionGroup> = emptyList()
    private var loading = false
    private var saving = false
    private var announceVerified = false

    /** الشاشة بترسم: سطر الحالة، واللستة أو التسليم المفتوح. */
    private val status = mutableStateOf("")
    private val listRows = mutableStateOf<List<TeacherRow>?>(emptyList())
    private val detail = mutableStateOf<TeacherDetail?>(null)

    // خانتي التسليم المفتوح: بيتكتبوا في الحالة وبيتقروا عند الحفظ.
    // The open submission's two fields: written in state and read on save.
    private var noteText = ""
    private var gradeText = ""

    /** سطور الشاشة بالاسم، عشان الاختبارات تقرا اللي قارئ الشاشة بيقراه. */
    val rendered = LinkedHashMap<String, String>()
    /** فتح تسليم من اللستة بالاسم، وكتابة الخانتين، والضغط على حفظ — للاختبارات. */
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
                    groups = groupSubmissions(others)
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

    private fun rowSummary(row: SubmissionRow, score: Int?): String {
        val derived = com.maat.legal.lessons.ExamScorer.score(this, row)
        val exam = if (derived != null)
            getString(R.string.teacher_row_desc_exam, derived.first.toArabicDigits(), derived.second.toArabicDigits())
        else getString(R.string.teacher_exam_none_short)
        val essay = when {
            row.essay.isNullOrBlank() && score == null -> getString(R.string.teacher_essay_missing)
            score != null -> getString(R.string.teacher_essay_graded, score.toArabicDigits())
            else -> getString(R.string.teacher_essay_ungraded)
        }
        return getString(R.string.teacher_row_desc, row.email, lessonName(row.lessonId), exam, essay)
    }

    private fun summary(group: SubmissionGroup): String {
        // الدرجة اللي بتتعرض بتاعة آخر محاولة صححها المعلم، مش المحاولة الجديدة اللي لسه مستنية.
        // The grade shown is the newest attempt the teacher graded, not the new one still waiting.
        val line = rowSummary(group.target, group.graded?.essayScore ?: group.target.essayScore)
        // عدد المحاولات بيتقال لما يبقى فيه أكتر من واحدة، عشان المعلم يعرف إن الطالب سلّم تاني.
        // The attempt count is said once there is more than one, so the teacher knows the student
        // handed in again.
        return if (group.attempts > 1)
            line + " " + getString(R.string.teacher_row_attempts, group.attempts.toArabicDigits())
        else line
    }

    private fun renderList() {
        detail.value = null
        rendered.clear()
        rowOpen.clear()
        if (groups.isEmpty()) {
            say(getString(R.string.teacher_empty))
            listRows.value = emptyList()
            return
        }
        say(getString(R.string.teacher_count, groups.size.toArabicDigits()))
        val lines = ArrayList<TeacherRow>()
        for (group in groups) {
            val line = summary(group)
            val row = group.target
            rendered["row_" + row.docId] = line
            rowOpen[row.docId] = { showDetail(row) }
            lines.add(TeacherRow(line) { showDetail(row) })
            // المحاولة اللي اتصححت بتفضل مفتوحة من صف تحتها، عشان التجميع مايخبّيش النص اللي
            // المعلم قرأه ولا ملاحظته.
            // The graded attempt stays reachable from a row under it, so grouping never hides the text
            // the teacher read or their note.
            val graded = group.graded
            if (graded != null && graded.docId != row.docId) {
                val earlier = getString(
                    R.string.teacher_row_previous_attempt,
                    rowSummary(graded, graded.essayScore)
                )
                rendered["row_" + graded.docId] = earlier
                rowOpen[graded.docId] = { showDetail(graded) }
                lines.add(TeacherRow(earlier) { showDetail(graded) })
            }
        }
        listRows.value = lines
    }

    private fun showDetail(row: SubmissionRow) {
        listRows.value = null
        rendered.clear()
        say(row.email + " — " + lessonName(row.lessonId))

        val exam = com.maat.legal.lessons.ExamScorer.score(this, row)
        val examLine = if (exam != null && exam.second > 0) {
            val pct = exam.first * 100 / exam.second
            getString(R.string.teacher_exam_line, exam.first.toArabicDigits(), exam.second.toArabicDigits(), pct.toArabicDigits())
        } else getString(R.string.teacher_exam_none)
        rendered["detail_exam"] = examLine

        val answerLines = ArrayList<String>()
        if (row.answers.isNotEmpty()) {
            val bank = try { LessonRepository.lesson(this, row.lessonId)?.bank.orEmpty() } catch (e: Throwable) { emptyList() }
            row.answers.forEachIndexed { i, a ->
                val verdict = getString(if (com.maat.legal.lessons.ExamScorer.isRight(bank, a)) R.string.summary_right else R.string.summary_wrong)
                val line = getString(R.string.teacher_answer_line, (i + 1).toArabicDigits(), verdict, a.question, a.chosen)
                rendered["detail_answer_$i"] = line
                answerLines += line
            }
        }

        val essayText = row.essay?.takeIf { it.isNotBlank() } ?:getString(R.string.teacher_essay_missing)
        rendered["detail_essay"] = essayText

        noteText = row.note.orEmpty()
        gradeText = row.essayScore?.let { it.toArabicDigits() }.orEmpty()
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
    private fun say(s: String) {
        status.value = s
    }

    /** نتيجة الحفظ بتتقال في سطر التسليم المفتوح، ومحفوظة للاختبار. */
    private fun saySave(s: String) {
        rendered["teacher_save_status"] = s
        detail.value = detail.value?.copyWithSaveStatus(s)
    }

    /** اللي صحّح هو الحساب اللي مسجّل دخول، مش إيميل مكتوب في الكود. */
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
