package com.maat.legal.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.maat.legal.R
import com.maat.legal.lessons.ExamQuestion
import com.maat.legal.lessons.Lesson
import com.maat.legal.lessons.LessonGate
import com.maat.legal.ui.compose.LessonAccountUi
import com.maat.legal.ui.compose.LessonActions
import com.maat.legal.ui.compose.LessonChoiceUi
import com.maat.legal.ui.compose.LessonEssayUi
import com.maat.legal.ui.compose.LessonExamUi
import com.maat.legal.ui.compose.LessonExerciseUi
import com.maat.legal.ui.compose.LessonFeedbackUi
import com.maat.legal.ui.compose.LessonModelUi
import com.maat.legal.ui.compose.LessonNoticeAction
import com.maat.legal.ui.compose.LessonNoticeUi
import com.maat.legal.ui.compose.LessonQuestionUi
import com.maat.legal.ui.compose.LessonResultRowUi
import com.maat.legal.ui.compose.LessonResultUi
import com.maat.legal.ui.compose.LessonScreen
import com.maat.legal.ui.compose.LessonSectionUi
import com.maat.legal.ui.compose.LessonSentenceUi
import com.maat.legal.ui.compose.LessonSummaryUi
import com.maat.legal.ui.compose.LessonUiState
import com.maat.legal.ui.compose.LessonVerifyUi
import com.maat.legal.util.AccessibilityHelper
import com.maat.legal.util.toArabicDigits
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * شاشة الدرس: مضيف واحد على كومبوز، والحالة كلها عند الـ[LessonViewModel]. الشاشة بتحوّل الحالة
 * لنصوص (اللغة والأرقام والجُمَل اللي قارئ الشاشة بيقولها) وبترسم، ومابتقراش من السحابة ولا من
 * الجهاز بنفسها.
 *
 * The lesson screen: one Compose host, and the whole state lives in [LessonViewModel]. The screen
 * turns the state into text (the language, the digits and the sentences the screen reader says) and
 * draws it, and never reads from the cloud or the device itself.
 */
@AndroidEntryPoint
class LessonActivity : BaseActivity() {

    /** اللي الشاشة بترسمه دلوقتي. / What the screen draws right now. */
    internal var ui by mutableStateOf(LessonUiState())

    /** اللي الشاشة بتطلبه من صاحبها، زي باقي الشاشات اللي اتحولت. / What the screen asks of its owner, like the other converted screens. */
    internal lateinit var actions: LessonActions

    private val viewModel: LessonViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actions = Actions()
        setScreenContent { LessonScreen(ui, actions) }
        viewModel.start(intent.getStringExtra(EXTRA_LESSON_ID).orEmpty(), intent.getBooleanExtra(EXTRA_EXAM, false))
        render(viewModel.state.value)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { render(it) }
            }
        }
    }

    override fun onPause() {
        viewModel.saveDraft()
        super.onPause()
    }

    // ------------------------------------------------------------- the state as text

    /**
     * الحالة لنصوص: كل جملة هنا، والـViewModel مالوش دعوة باللغة ولا بالأرقام.
     * The state as text: every sentence is here, and the ViewModel has nothing to do with the
     * language or the digits.
     */
    private fun render(state: LessonState) {
        val stage = state.stage
        val lesson = state.lesson
        val newTitle = when {
            stage == LessonStage.MISSING || lesson == null -> getString(R.string.tab_lessons)
            stage == LessonStage.EXAM || stage == LessonStage.RESULT -> getString(R.string.lesson_exercises_heading)
            else -> lesson.title
        }
        if (title != newTitle) title = newTitle
        ui = ui.copy(
            stage = stage,
            lessonId = state.lessonId,
            title = newTitle,
            notice = noticeFor(state),
            // الشرح بيتبني في وضع القراءة بس: الحالة اللي الشاشة بترسمها هي اللي بتتحمل، مش أكتر.
            // The explanation is built in reading mode only: the state carries what the screen draws,
            // and nothing more.
            sectionsHeading = if (stage == LessonStage.READING) getString(R.string.lesson_sections_heading) else "",
            sections = if (stage == LessonStage.READING) sections(lesson) else emptyList(),
            summary = summaryFor(state, lesson),
            exercise = exerciseFor(state, lesson),
            teacherNote = if (stage == LessonStage.READING && state.isTeacher) getString(R.string.exam_teacher_only) else null,
            examTitle = if (stage == LessonStage.EXAM || stage == LessonStage.RESULT) lesson?.title.orEmpty() else "",
            exam = examFor(state),
            result = resultFor(state),
            essay = essayFor(state, lesson),
            feedback = feedbackFor(state),
            account = accountFor(state),
            summaryEditing = state.summaryEditing,
            summaryReady = state.summaryReady
        )
    }

    private fun noticeFor(state: LessonState): LessonNoticeUi? {
        return when (state.stage) {
            LessonStage.MISSING -> LessonNoticeUi(
                heading = getString(R.string.lesson_load_failed),
                lines = emptyList(),
                actionLabel = "",
                tag = "lesson_load_failed",
                actionTag = "",
                action = LessonNoticeAction.NONE
            )
            LessonStage.GATE -> LessonNoticeUi(
                heading = getString(R.string.gate_heading),
                lines = listOf(getString(R.string.gate_text)),
                actionLabel = getString(R.string.account_sign_in),
                tag = "gate_heading",
                actionTag = "gate_button",
                action = LessonNoticeAction.SIGN_IN
            )
            LessonStage.SUSPENDED -> LessonNoticeUi(
                heading = getString(R.string.account_suspended_msg),
                lines = emptyList(),
                actionLabel = getString(R.string.teacher_back_to_lessons),
                tag = "account_suspended",
                actionTag = "suspended_back"
            )
            LessonStage.LOCKED -> LessonNoticeUi(
                heading = getString(R.string.lesson_locked),
                lines = listOfNotNull(state.blocker?.let { lockedDetail(it) }),
                actionLabel = getString(R.string.teacher_back_to_lessons),
                tag = "lesson_locked",
                actionTag = "lesson_locked_back"
            )
            LessonStage.TEACHER_ONLY -> LessonNoticeUi(
                heading = getString(R.string.exam_teacher_only),
                lines = emptyList(),
                actionLabel = getString(R.string.teacher_back_to_lessons),
                tag = "exam_teacher_only",
                actionTag = "exam_teacher_back"
            )
            LessonStage.NEEDS_CODE -> LessonNoticeUi(
                heading = getString(R.string.exam_needs_code),
                lines = emptyList(),
                actionLabel = getString(R.string.exam_needs_code_button),
                tag = "exam_needs_code",
                actionTag = "exam_needs_code_open",
                action = LessonNoticeAction.ACCESS_CODE
            )
            LessonStage.GRADUATE -> LessonNoticeUi(
                heading = getString(R.string.lesson_graduate_none),
                lines = emptyList(),
                actionLabel = getString(R.string.teacher_back_to_lessons),
                tag = "lesson_graduate_none",
                actionTag = "graduate_back"
            )
            else -> null
        }
    }

    private fun lockedDetail(blocked: LessonGate.Blocker): String = if (blocked.achieved < 0) {
        getString(
            R.string.lesson_locked_no_exam,
            blocked.previous.label,
            blocked.previous.title,
            blocked.needed.toArabicDigits()
        )
    } else {
        getString(
            R.string.lesson_locked_low,
            blocked.previous.label,
            blocked.previous.title,
            blocked.needed.toArabicDigits(),
            blocked.achieved.toArabicDigits()
        )
    }

    /**
     * الشرح: جملة في كل بلاطة، والقسم بعنوانه الذهبي فوق جمله، وجمل «احفظ» بتتجمّع في الخلاصة.
     * The explanation: one sentence per tile, the section's gold title above its sentences, and the
     * "remember this" sentences gathered into the summary.
     */
    private fun sections(lesson: Lesson?): List<LessonSectionUi> {
        if (lesson == null) return emptyList()
        return lesson.sections.mapIndexed { i, section ->
            LessonSectionUi(
                title = getString(R.string.lesson_section_line, (i + 1).toArabicDigits(), section.heading),
                tag = "section_$i",
                sentences = section.paragraphs.mapIndexedNotNull { j, paragraph ->
                    if (paragraph.startsWith("احفظ")) null
                    else LessonSentenceUi(paragraph, "sentence_${i}_$j")
                }
            )
        }
    }

    private fun summaryFor(state: LessonState, lesson: Lesson?): LessonSummaryUi? {
        if (lesson == null || state.stage != LessonStage.READING) return null
        val remembered = lesson.sections.flatMap { section -> section.paragraphs.filter { it.startsWith("احفظ") } }
        return LessonSummaryUi(
            heading = getString(R.string.lesson_summary_heading),
            saved = state.summary,
            emptyLine = getString(R.string.lesson_summary_empty),
            sentences = remembered.mapIndexed { i, text -> LessonSentenceUi(text, "summary_$i") },
            editLabel = getString(R.string.lesson_summary_edit),
            sheetHeading = getString(R.string.lesson_summary_heading),
            hint = getString(R.string.lesson_summary_hint),
            saveLabel = getString(R.string.note_save),
            closeDesc = getString(R.string.sheet_close_desc)
        )
    }

    private fun exerciseFor(state: LessonState, lesson: Lesson?): LessonExerciseUi? {
        if (lesson == null || state.stage != LessonStage.READING || state.isTeacher) return null
        return LessonExerciseUi(
            label = getString(R.string.lesson_exercises_open),
            spoken = getString(R.string.lesson_exercises_open_hint)
        )
    }

    private fun examFor(state: LessonState): LessonExamUi? {
        if (state.stage != LessonStage.EXAM) return null
        val total = state.exam.size
        val answered = state.answers.size
        val progress = getString(R.string.exam_progress, answered.toArabicDigits(), total.toArabicDigits())
        return LessonExamUi(
            rules = getString(R.string.exam_rules, total.toArabicDigits()),
            // السطر المرئي واللي بيتقال نفس الجملة: رقم واحد بمعنى واحد.
            // The visible line and the spoken one are the same sentence: one number, one meaning.
            progress = progress,
            dashesSpoken = progress,
            questions = state.exam.mapIndexed { qi, question -> question(qi, total, question, state.answers) },
            finishLabel = getString(R.string.exam_finish),
            message = examMessage(state)
        )
    }

    private fun question(qi: Int, total: Int, question: ExamQuestion, answers: Map<String, Int>): LessonQuestionUi {
        val kind = getString(if (question.q.isTrueFalse) R.string.exam_kind_tf else R.string.exam_kind_mcq)
        val chosenOriginal = answers[question.q.id]
        return LessonQuestionUi(
            numberLine = getString(R.string.exam_question_number, (qi + 1).toArabicDigits(), total.toArabicDigits(), kind),
            numberTag = "exam_qn_$qi",
            text = question.q.text,
            textTag = "exam_q_$qi",
            choices = question.order.mapIndexed { pos, original ->
                val text = question.q.options[original]
                val letter = if (question.q.isTrueFalse) "" else LETTERS.getOrElse(pos) { "" }
                val chosen = original == chosenOriginal
                LessonChoiceUi(
                    original = original,
                    letter = letter,
                    text = text,
                    spoken = choiceSpoken(question.q.isTrueFalse, letter, text, chosen),
                    chosen = chosen
                )
            }
        )
    }

    /**
     * اللي قارئ الشاشة بيقوله للاختيار: وصفه، أو «اخترت ...» للمختار. الاختيار ما بيكشفش صح ولا غلط.
     * What the screen reader says for an option: its description, or "you chose ..." for the chosen
     * one. A choice never reveals right or wrong.
     */
    private fun choiceSpoken(trueFalse: Boolean, letter: String, text: String, chosen: Boolean): String {
        val plain = if (trueFalse) getString(R.string.exam_option_tf_desc, text)
        else getString(R.string.exam_option_desc, letter, text)
        if (!chosen) return plain
        val named = if (trueFalse) text else getString(R.string.exam_option_name, letter, text)
        return getString(R.string.exam_chosen_desc, named)
    }

    private fun examMessage(state: LessonState): String {
        val status = state.examStatus
        return when (status.note) {
            com.maat.legal.ui.ExamNote.NONE -> ""
            com.maat.legal.ui.ExamNote.HINT ->
                getString(R.string.exam_change_hint) +
                    if (status.left <= 0) " " + getString(R.string.exam_all_answered) else ""
            com.maat.legal.ui.ExamNote.ALL_ANSWERED ->
                getString(R.string.exam_change_hint) + " " + getString(R.string.exam_all_answered)
            com.maat.legal.ui.ExamNote.NOT_DONE -> getString(R.string.exam_not_done, status.left.toArabicDigits())
            com.maat.legal.ui.ExamNote.TEACHER_ONLY -> getString(R.string.exam_teacher_only)
            com.maat.legal.ui.ExamNote.OFFLINE -> getString(R.string.exam_sync_offline)
            com.maat.legal.ui.ExamNote.SENDING -> getString(R.string.send_sending)
            com.maat.legal.ui.ExamNote.SENT -> getString(R.string.exam_sync_done)
            com.maat.legal.ui.ExamNote.FAILED ->
                getString(R.string.exam_sync_failed) + " (" + status.code.orEmpty() + ")"
        }
    }

    private fun resultFor(state: LessonState): LessonResultUi? {
        if (state.stage != LessonStage.RESULT) return null
        val records = state.exam.mapNotNull { question ->
            state.answers[question.q.id]?.let { chosen ->
                com.maat.legal.lessons.ExamBuilder.record(question, chosen) to question
            }
        }
        val rows = records.mapIndexed { i, (record, question) ->
            LessonResultRowUi(
                heading = getString(if (record.correct) R.string.summary_right else R.string.summary_wrong),
                headingTag = "sum_h_$i",
                question = record.question,
                yours = getString(R.string.summary_yours, record.chosen),
                correct = getString(R.string.summary_correct, record.correctAnswer),
                explanation = getString(
                    R.string.summary_explanation,
                    question.q.explanation
                ),
                tagSuffix = "$i"
            )
        }
        val sync = when (state.examStatus.note) {
            com.maat.legal.ui.ExamNote.SENDING -> getString(R.string.send_sending)
            com.maat.legal.ui.ExamNote.SENT -> getString(R.string.exam_sync_done)
            com.maat.legal.ui.ExamNote.OFFLINE -> getString(R.string.exam_sync_offline)
            com.maat.legal.ui.ExamNote.FAILED ->
                getString(R.string.exam_sync_failed) + " (" + state.examStatus.code.orEmpty() + ")"
            com.maat.legal.ui.ExamNote.TEACHER_ONLY -> getString(R.string.exam_teacher_only)
            else -> if (state.synced) getString(R.string.exam_sync_done) else getString(R.string.exam_sync_pending)
        }
        return LessonResultUi(
            heading = getString(R.string.summary_heading),
            score = getString(
                R.string.summary_score,
                state.score.toArabicDigits(),
                state.exam.size.toArabicDigits()
            ),
            rows = rows,
            sync = sync,
            resendLabel = getString(R.string.exam_resend)
        )
    }

    private fun essayFor(state: LessonState, lesson: Lesson?): LessonEssayUi? {
        if (lesson == null || (state.stage != LessonStage.EXAM && state.stage != LessonStage.RESULT)) return null
        val model = if (state.modelShown) {
            LessonModelUi(
                heading = getString(R.string.essay_model_heading),
                answer = lesson.essay.modelAnswer,
                rubricHeading = getString(R.string.essay_rubric_heading),
                rubric = lesson.essay.rubric.mapIndexed { i, line -> "${(i + 1).toArabicDigits()}. $line" }
            )
        } else {
            null
        }
        return LessonEssayUi(
            heading = getString(R.string.lesson_essay_heading),
            prompt = lesson.essay.prompt,
            label = getString(R.string.essay_label),
            hint = getString(R.string.essay_hint),
            initialText = state.essay,
            showModelLabel = getString(R.string.essay_show_model),
            model = model,
            sendLabel = getString(R.string.essay_send),
            status = essayStatus(state),
            statusLive = true
        )
    }

    private fun essayStatus(state: LessonState): String {
        val status = state.essayStatus
        return when (status.kind) {
            SendKind.NONE -> ""
            SendKind.SENDING -> getString(R.string.send_sending)
            SendKind.PENDING -> getString(R.string.send_pending)
            SendKind.SENT -> getString(R.string.send_done)
            SendKind.FAILED -> getString(R.string.send_failed) + " (" + status.code.orEmpty() + ")"
            SendKind.NEEDS_TEXT -> getString(R.string.send_need_text)
            SendKind.NEEDS_NETWORK -> getString(R.string.send_need_network)
            SendKind.TEACHER_ONLY -> getString(R.string.exam_teacher_only)
        }
    }

    private fun feedbackFor(state: LessonState): LessonFeedbackUi? {
        val feedback = state.feedback ?: return null
        if (state.stage != LessonStage.EXAM && state.stage != LessonStage.RESULT) return null
        return LessonFeedbackUi(
            heading = getString(R.string.feedback_heading),
            essay = if (feedback.essay.isNotBlank()) getString(R.string.feedback_your_answer, feedback.essay) else null,
            note = feedback.note?.let { getString(R.string.feedback_teacher, it) }
                ?: getString(R.string.feedback_none_yet)
        )
    }

    private fun accountFor(state: LessonState): LessonAccountUi? {
        if (state.stage != LessonStage.EXAM && state.stage != LessonStage.RESULT) return null
        val user = state.user ?: return null
        val verify = if (state.emailVerified) null else LessonVerifyUi(
            status = verifyStatus(state),
            sendLabel = getString(R.string.verify_send),
            checkLabel = getString(R.string.verify_check)
        )
        return LessonAccountUi(
            heading = getString(R.string.account_heading),
            line = getString(R.string.account_signed_in, user.email),
            verify = verify,
            signOutLabel = getString(R.string.account_sign_out),
            teacherLabel = if (state.isTeacher) getString(R.string.teacher_open) else null
        )
    }

    private fun verifyStatus(state: LessonState): String {
        val status = state.verifyStatus
        return when (status.kind) {
            VerifyKind.NONE -> getString(R.string.verify_needed)
            VerifyKind.SENT -> getString(R.string.verify_sent)
            VerifyKind.FAILED -> getString(R.string.verify_failed) + " (" + status.code.orEmpty() + ")"
            VerifyKind.STILL -> getString(R.string.verify_still)
        }
    }

    // ------------------------------------------------------------- what the screen asks for

    private inner class Actions : LessonActions {
        override fun onSignIn() {
            AuthPrompt.require(this@LessonActivity) { viewModel.signedIn() }
        }

        override fun onBack() {
            finish()
        }

        override fun onOpenAccessCode() {
            startActivity(Intent(this@LessonActivity, AccessCodeActivity::class.java))
        }

        override fun onOpenExercises() {
            startActivity(
                Intent(this@LessonActivity, LessonActivity::class.java)
                    .putExtra(EXTRA_LESSON_ID, ui.lessonId)
                    .putExtra(EXTRA_EXAM, true)
            )
        }

        override fun onChoose(question: Int, original: Int) {
            viewModel.choose(question, original)
        }

        override fun onFinishExam() {
            viewModel.finishExam()
        }

        override fun onResend() {
            viewModel.syncExam()
        }

        override fun onEssayChange(text: String) {
            viewModel.essayChanged(text)
        }

        override fun onShowModel() {
            viewModel.showModel()
        }

        override fun onSendEssay() {
            viewModel.sendEssay()
        }

        override fun onEditSummary() {
            viewModel.summaryEditing(true)
        }

        override fun onCloseSummary() {
            viewModel.summaryEditing(false)
        }

        override fun onSaveSummary(text: String) {
            viewModel.saveSummary(text)
            Toast.makeText(this@LessonActivity, R.string.lesson_summary_saved, Toast.LENGTH_SHORT).show()
            AccessibilityHelper.announce(this@LessonActivity, getString(R.string.lesson_summary_saved))
        }

        override fun onSendVerification() {
            viewModel.sendVerification()
        }

        override fun onCheckVerification() {
            viewModel.checkVerification()
        }

        override fun onSignOut() {
            viewModel.signOut()
        }

        override fun onOpenTeacher() {
            startActivity(Intent(this@LessonActivity, TeacherActivity::class.java))
        }
    }

    companion object {
        const val EXTRA_LESSON_ID = "lesson_id"
        const val EXTRA_EXAM = "lesson_exam_mode"

        /** حروف الاختيار زي ما هي في الملف. / The option letters as the design file has them. */
        private val LETTERS = listOf("أ", "ب", "ج", "د", "هـ")

        /** بيفتح درس بالمعرّف، ووضع التمارين لو مطلوب. / Opens a lesson by its id, in exercise mode when asked. */
        fun intent(context: Context, lessonId: String, exam: Boolean = false): Intent =
            Intent(context, LessonActivity::class.java)
                .putExtra(EXTRA_LESSON_ID, lessonId)
                .putExtra(EXTRA_EXAM, exam)
    }
}
