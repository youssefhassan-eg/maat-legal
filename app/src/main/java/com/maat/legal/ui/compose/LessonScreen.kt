package com.maat.legal.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.ui.LessonStage

/**
 * شاشة الدرس جاهزة كنصوص: كل حاجة قارئ الشاشة هيقولها موجودة هنا قبل الرسم، فالشاشة نفسها
 * مابتعرفش لغة ولا أرقام.
 *
 * The lesson screen, ready as text: everything the screen reader will say is here before drawing,
 * so the screen itself knows no language and no digits.
 */
data class LessonUiState(
    val stage: LessonStage = LessonStage.MISSING,
    /** معرّف الدرس، عشان زرار التمارين يفتح نفس الدرس. / The lesson id, so the exercise button opens the same lesson. */
    val lessonId: String = "",
    /** عنوان الشريط العلوي. / The top bar's title. */
    val title: String = "",
    /** رسالة واحدة بتقفل الشاشة: موقوف، مقفول، مدرّس، كود، خريج، درس مش موجود. */
    /** One message that stops the screen: suspended, locked, teacher, code, graduate, missing lesson. */
    val notice: LessonNoticeUi? = null,
    val sectionsHeading: String = "",
    val sections: List<LessonSectionUi> = emptyList(),
    val summary: LessonSummaryUi? = null,
    val exercise: LessonExerciseUi? = null,
    /** سطر المدرّس بدل زرار التمارين. / The teacher's line instead of the exercises button. */
    val teacherNote: String? = null,
    val examTitle: String = "",
    val exam: LessonExamUi? = null,
    val result: LessonResultUi? = null,
    val essay: LessonEssayUi? = null,
    val feedback: LessonFeedbackUi? = null,
    val account: LessonAccountUi? = null,
    /** ورقة تعديل الملخص مفتوحة ولا لأ. / Whether the summary sheet is open. */
    val summaryEditing: Boolean = false,
    /**
     * قراءة الملخص المحفوظ من الجهاز خلصت. إشارة صريحة للتستات: من غيرها مفيش حاجة بتتغير في
     * الحالة لما الدرس مالوش ملخص محفوظ، فالتست مابيعرفش إن القراءة رجعت.
     * The saved summary finished being read off the device. An explicit signal for the tests: without
     * it nothing in the state changes when the lesson has no saved summary, so a test cannot tell the
     * read came back.
     */
    val summaryReady: Boolean = false
)

/** اللي زرار الرسالة بيعمله. / What the message's button does. */
enum class LessonNoticeAction { NONE, BACK, SIGN_IN, ACCESS_CODE }

/** رسالة كاملة: عنوان، سطور، وزر واحد. / A complete message: a heading, lines and one button. */
data class LessonNoticeUi(
    val heading: String,
    val lines: List<String>,
    val actionLabel: String,
    val tag: String,
    val actionTag: String,
    val action: LessonNoticeAction = LessonNoticeAction.BACK
)

data class LessonSentenceUi(val text: String, val tag: String)

data class LessonSectionUi(val title: String, val tag: String, val sentences: List<LessonSentenceUi>)

data class LessonSummaryUi(
    val heading: String,
    val saved: String,
    val emptyLine: String,
    val sentences: List<LessonSentenceUi>,
    val editLabel: String,
    val sheetHeading: String,
    val hint: String,
    val saveLabel: String,
    val closeDesc: String
)

data class LessonExerciseUi(val label: String, val spoken: String)

data class LessonChoiceUi(
    val original: Int,
    val letter: String,
    val text: String,
    /** اللي قارئ الشاشة بيقوله: الوصف، أو «اخترت ...» للمختار. / What the screen reader says. */
    val spoken: String,
    val chosen: Boolean
)

data class LessonQuestionUi(
    val numberLine: String,
    val numberTag: String,
    val text: String,
    val textTag: String,
    val choices: List<LessonChoiceUi>
)

data class LessonExamUi(
    val rules: String,
    val progress: String,
    val dashesSpoken: String,
    val questions: List<LessonQuestionUi>,
    val finishLabel: String,
    val message: String
)

data class LessonResultRowUi(
    val heading: String,
    val headingTag: String,
    val question: String,
    val yours: String,
    val correct: String,
    val explanation: String,
    val tagSuffix: String
)

data class LessonResultUi(
    val heading: String,
    val score: String,
    val rows: List<LessonResultRowUi>,
    val sync: String,
    val resendLabel: String
)

data class LessonModelUi(val heading: String, val answer: String, val rubricHeading: String, val rubric: List<String>)

data class LessonEssayUi(
    val heading: String,
    val prompt: String,
    val label: String,
    val hint: String,
    val initialText: String,
    val showModelLabel: String,
    val model: LessonModelUi?,
    val sendLabel: String,
    val status: String,
    val statusLive: Boolean
)

data class LessonVerifyUi(val status: String, val sendLabel: String, val checkLabel: String)

data class LessonAccountUi(
    val heading: String,
    val line: String,
    val verify: LessonVerifyUi?,
    val signOutLabel: String,
    val teacherLabel: String?
)

data class LessonFeedbackUi(val heading: String, val essay: String?, val note: String)

/**
 * اللي الشاشة بتطلبه من صاحبها: شاشة واحدة كبيرة (قراءة، تمارين، مقال، ملخص، حساب)، فالسطح كله
 * في واجهة واحدة بدل ما يتقسم وكل جزء يحتاج نفس الحالة.
 * What the screen asks of its owner: one large screen (reading, exercises, essay, summary, account),
 * so the whole surface is one interface instead of splitting it and having every part need the same
 * state.
 */
@Suppress("TooManyFunctions")
interface LessonActions {
    fun onSignIn()
    fun onBack()
    fun onOpenAccessCode()
    fun onOpenExercises()
    fun onChoose(question: Int, original: Int)
    fun onFinishExam()
    fun onResend()
    fun onEssayChange(text: String)
    fun onShowModel()
    fun onSendEssay()
    fun onEditSummary()
    fun onCloseSummary()
    fun onSaveSummary(text: String)
    fun onSendVerification()
    fun onCheckVerification()
    fun onSignOut()
    fun onOpenTeacher()
}

/**
 * شاشة الدرس: البوابة، أو رسالة القفل، أو الشرح بجملة في كل بلاطة، أو التمارين وأسئلتها، أو
 * النتيجة، وبعدهم المقال والحساب. كل عنوان بيتقرا عنوان، وكل حاجة بتتضغط ليها كلمة، والترتيب
 * اللي قارئ الشاشة بيمشي بيه هو ترتيب الشاشة من فوق لتحت.
 *
 * The lesson screen: the gate, or the lock message, or the explanation one sentence per tile, or
 * the exercises and their questions, or the result, then the essay and the account. Every heading
 * reads as a heading, everything pressable carries words, and the screen reader's order is the
 * screen's order from top to bottom.
 */
@Composable
fun LessonScreen(state: LessonUiState, actions: LessonActions) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp)
    ) {
        state.notice?.let { notice ->
            LessonHeading(notice.heading, tag = notice.tag, live = true)
            notice.lines.forEach { LessonParagraph(it) }
            if (notice.actionLabel.isNotBlank()) {
                LessonActionButton(notice.actionLabel, notice.actionLabel, notice.actionTag) {
                    when (notice.action) {
                        LessonNoticeAction.BACK -> actions.onBack()
                        LessonNoticeAction.SIGN_IN -> actions.onSignIn()
                        LessonNoticeAction.ACCESS_CODE -> actions.onOpenAccessCode()
                        LessonNoticeAction.NONE -> Unit
                    }
                }
            }
            return@Column
        }
        if (state.stage == LessonStage.EXAM || state.stage == LessonStage.RESULT) {
            if (state.examTitle.isNotBlank()) {
                Text(
                    text = state.examTitle,
                    color = LocalMaatColors.current.text,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 4.dp)
                        .semantics { heading() }
                        .testTag("lesson_title")
                )
            }
            state.exam?.let { LessonExam(it, actions) }
            state.result?.let { LessonResult(it, actions) }
        } else {
            Reading(state, actions)
        }
        state.essay?.let { LessonEssay(it, actions) }
        state.feedback?.let { LessonFeedbackBlock(it) }
        state.account?.let { LessonAccount(it, actions) }
    }
    if (state.summaryEditing && state.summary != null) {
        SummarySheet(state.summary, actions)
    }
}

// ------------------------------------------------------------------ reading

@Composable
private fun Reading(state: LessonUiState, actions: LessonActions) {
    if (state.sectionsHeading.isNotBlank()) {
        LessonSectionTitle(state.sectionsHeading, tag = "lesson_sections_heading")
    }
    state.sections.forEach { section ->
        LessonSectionTitle(section.title, tag = section.tag)
        section.sentences.forEach { sentence ->
            LessonTile(text = sentence.text, tag = sentence.tag)
        }
    }
    state.summary?.let { LessonSummaryBlock(it, actions) }
    state.teacherNote?.let { note ->
        LessonParagraph(note, tag = "exam_teacher_only")
    }
    state.exercise?.let { exercise ->
        LessonActionTile(
            label = exercise.label,
            spoken = exercise.spoken,
            tag = "open_exercises",
            strong = true,
            onClick = actions::onOpenExercises
        )
    }
}

@Composable
private fun LessonSummaryBlock(summary: LessonSummaryUi, actions: LessonActions) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(c.card)
            .border(BorderStroke(1.dp, c.stroke), RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        LessonSectionTitle(summary.heading, tag = "lesson_summary_heading")
        LessonParagraph(
            if (summary.saved.isNotBlank()) summary.saved else summary.emptyLine,
            tag = "summary_mine"
        )
        summary.sentences.forEach { LessonParagraph(it.text, tag = it.tag) }
        LessonActionButton(summary.editLabel, summary.editLabel, "edit_summary", actions::onEditSummary)
    }
}

// ------------------------------------------------------------------ exam

@Composable
private fun LessonExam(exam: LessonExamUi, actions: LessonActions) {
    val c = LocalMaatColors.current
    Text(
        text = exam.rules,
        color = c.textSecondary,
        fontSize = 15.sp,
        lineHeight = 24.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag("exam_rules")
    )
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(c.card)
            .border(BorderStroke(1.dp, c.stroke), RoundedCornerShape(18.dp))
            .padding(14.dp)
            .testTag("exam_card")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            // سطر العداد مرئي زي التصميم، لكنه مش بيتقري لوحده: الشرطات جنبه بتقول نفس الرقم،
            // وقارئ الشاشة بيسمع الرقم مرة واحدة بدل تلات.
            // The counter line stays on screen as the design has it, but it is not read on its own:
            // the dashes beside it say the same number, so the screen reader hears it once, not three
            // times.
            Text(
                text = exam.progress,
                color = c.textSecondary,
                fontSize = 15.sp,
                modifier = Modifier
                    .padding(end = 12.dp)
                    .clearAndSetSemantics {}
                    .testTag("exam_status")
            )
            ExamDashes(exam, Modifier.weight(1f))
        }
        exam.questions.forEachIndexed { qi, question ->
            Text(
                text = question.numberLine,
                color = c.textSecondary,
                fontSize = 15.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .testTag(question.numberTag)
            )
            Text(
                text = question.text,
                color = c.text,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 6.dp)
                    .testTag(question.textTag)
            )
            question.choices.forEachIndexed { pos, choice ->
                ChoiceRow(choice, "exam_o_${qi}_$pos") { actions.onChoose(qi, choice.original) }
            }
        }
    }
    LessonActionButton(exam.finishLabel, exam.finishLabel, "exam_finish", actions::onFinishExam)
    if (exam.message.isNotBlank()) {
        Text(
            text = exam.message,
            color = c.textSecondary,
            fontSize = 15.sp,
            lineHeight = 24.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag("exam_message")
        )
    }
}

/**
 * مؤشر التقدم: شرطة قصيرة لكل سؤال، مقروء بالـTalkBack كـ«السؤال ٣ من ١٠»، فالprogress مش معتمد
 * على اللون لوحده.
 *
 * The progress indicator: one short dash per question, read by TalkBack as "question 3 of 10", so
 * progress never rests on colour alone.
 */
@Composable
private fun ExamDashes(exam: LessonExamUi, modifier: Modifier) {
    val c = LocalMaatColors.current
    val filled = exam.questions.count { question -> question.choices.any { it.chosen } }
    Row(
        modifier
            .height(4.dp)
            .semantics { contentDescription = exam.dashesSpoken }
            .testTag("exam_dashes"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        exam.questions.forEachIndexed { i, _ ->
            if (i > 0) {
                Box(
                    Modifier
                        .weight(DASH_GAP_WEIGHT)
                        .height(4.dp)
                )
            }
            Box(
                Modifier
                    .weight(DASH_WEIGHT)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (i < filled) c.accent else dashEmpty(c))
                    .testTag("exam_dash_$i")
            )
        }
    }
}

/** لون الشرطة الفاضية: ذهبي شفاف بيبان على الكارت في الوضعين. / The empty dash: a gold that shows on the card in both modes. */
fun dashEmpty(c: MaatColors): Color = if (c.isDark) Color(0x59E8C36A) else Color(0x59B08A2E)

/**
 * اختيار واحد: حرف في دايرة، ونص، والمختار بإطار ذهبي وتعبئة ذهبية، والباقي حد رفيع ويفضل قابل
 * للاختيار. الحالة «مختار» متعرّفة لقارئ الشاشة، فبيقول المختار من غير ما يعتمد على اللون.
 *
 * One option: a letter in a circle and the text. The chosen one takes a gold border and a gold
 * fill, the rest keep a thin edge and stay selectable. The "selected" state is exposed to the
 * screen reader, so it says which one is chosen without resting on colour.
 */
@Composable
private fun ChoiceRow(choice: LessonChoiceUi, tag: String, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    val gold = c.accent
    val fill = if (choice.chosen) gold else c.card
    val ink = if (choice.chosen) c.onAccent else c.text
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(fill)
            .border(BorderStroke(if (choice.chosen) 2.dp else 1.dp, if (choice.chosen) gold else c.stroke), RoundedCornerShape(16.dp))
            .clickable(role = Role.RadioButton) { onClick() }
            .semantics {
                selected = choice.chosen
                contentDescription = choice.spoken
            }
            .heightIn(min = 56.dp)
            .padding(12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (choice.chosen) gold else Color.Transparent)
                .border(BorderStroke(1.dp, if (choice.chosen) gold else c.accent2), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = choice.letter,
                color = if (choice.chosen) c.onAccent else c.accent2,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = choice.text,
            color = ink,
            fontSize = 18.sp,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}

@Composable
private fun LessonResult(result: LessonResultUi, actions: LessonActions) {
    LessonSectionTitle(result.heading, tag = "summary_heading")
    Text(
        text = result.score,
        color = LocalMaatColors.current.text,
        fontSize = 26.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .semantics { heading() }
            .testTag("summary_score")
    )
    result.rows.forEach { row ->
        LessonSectionTitle(row.heading, tag = row.headingTag)
        LessonTile(text = row.question, tag = "sum_q_${row.tagSuffix}")
        LessonTile(text = row.yours, tag = "sum_a_${row.tagSuffix}")
        LessonTile(text = row.correct, tag = "sum_c_${row.tagSuffix}")
        LessonTile(text = row.explanation, tag = "sum_e_${row.tagSuffix}")
    }
    Text(
        text = result.sync,
        color = LocalMaatColors.current.textSecondary,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag("exam_sync")
    )
    LessonActionButton(result.resendLabel, result.resendLabel, "exam_resend", actions::onResend)
}

// ------------------------------------------------------------------ essay, feedback, account

@Composable
private fun LessonEssay(essay: LessonEssayUi, actions: LessonActions) {
    val c = LocalMaatColors.current
    var text by rememberSaveable { mutableStateOf(essay.initialText) }
    LessonSectionTitle(essay.heading, tag = "lesson_essay_heading")
    LessonParagraph(essay.prompt, tag = "essay_prompt")
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            actions.onEssayChange(it)
        },
        label = { Text(essay.label) },
        placeholder = { Text(essay.hint) },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        minLines = 6,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .semantics { contentDescription = essay.label }
            .testTag("essay_input")
    )
    LessonActionButton(essay.showModelLabel, essay.showModelLabel, "essay_show_model", actions::onShowModel)
    essay.model?.let { model ->
        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(c.card)
                .border(BorderStroke(1.dp, c.stroke), RoundedCornerShape(18.dp))
                .padding(16.dp)
                .testTag("model_box")
        ) {
            LessonSectionTitle(model.heading, tag = "model_answer")
            LessonParagraph(model.answer)
            LessonSectionTitle(model.rubricHeading, tag = "rubric_heading")
            model.rubric.forEachIndexed { i, line -> LessonParagraph(line, tag = "rubric_$i") }
        }
    }
    LessonActionButton(essay.sendLabel, essay.sendLabel, "essay_send", actions::onSendEssay)
    if (essay.status.isNotBlank()) {
        Text(
            text = essay.status,
            color = c.textSecondary,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .then(if (essay.statusLive) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier)
                .testTag("send_status")
        )
    }
}

@Composable
private fun LessonFeedbackBlock(feedback: LessonFeedbackUi) {
    val c = LocalMaatColors.current
    Column(Modifier.fillMaxWidth().padding(top = 16.dp).testTag("feedback_box")) {
        LessonSectionTitle(feedback.heading, tag = "feedback_heading")
        feedback.essay?.let { LessonParagraph(it, tag = "feedback_essay") }
        LessonParagraph(feedback.note, tag = "feedback_note")
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
}

@Composable
private fun LessonAccount(account: LessonAccountUi, actions: LessonActions) {
    LessonSectionTitle(account.heading, tag = "account_heading")
    LessonParagraph(account.line, tag = "account_status")
    account.verify?.let { verify ->
        Text(
            text = verify.status,
            color = LocalMaatColors.current.textSecondary,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag("verify_status")
        )
        LessonActionButton(verify.sendLabel, verify.sendLabel, "verify_send", actions::onSendVerification)
        LessonActionButton(verify.checkLabel, verify.checkLabel, "verify_check", actions::onCheckVerification)
    }
    account.teacherLabel?.let { label ->
        LessonActionButton(label, label, "teacher_open", actions::onOpenTeacher)
    }
    LessonActionButton(account.signOutLabel, account.signOutLabel, "account_button", actions::onSignOut)
}

// ------------------------------------------------------------------ summary sheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SummarySheet(summary: LessonSummaryUi, actions: LessonActions) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by rememberSaveable(summary.saved) {
        mutableStateOf(summary.saved.ifBlank { summary.sentences.joinToString("\n") { it.text } })
    }
    ModalBottomSheet(onDismissRequest = actions::onCloseSummary, sheetState = sheet) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = summary.sheetHeading,
                color = LocalMaatColors.current.text,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 20.dp)
                    .semantics { heading() }
                    .testTag("summary_sheet_heading")
            )
            IconButton(onClick = actions::onCloseSummary) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = summary.closeDesc,
                    tint = LocalMaatColors.current.accent2
                )
            }
        }
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            label = { Text(summary.hint) },
            minLines = 4,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .semantics { contentDescription = summary.hint }
                .testTag("summary_editor")
        )
        LessonActionButton(summary.saveLabel, summary.saveLabel, "summary_save") { actions.onSaveSummary(draft) }
        Box(Modifier.height(24.dp))
    }
}

// ------------------------------------------------------------------ shared parts

@Composable
private fun LessonHeading(text: String, tag: String, live: Boolean = false) {
    Text(
        text = text,
        color = LocalMaatColors.current.text,
        fontSize = 26.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp)
            .then(if (live) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier)
            .semantics { heading() }
            .testTag(tag)
    )
}

@Composable
private fun LessonSectionTitle(text: String, tag: String) {
    Text(
        text = text,
        color = LocalMaatColors.current.heading,
        fontSize = 19.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 4.dp)
            .semantics { heading() }
            .testTag(tag)
    )
}

/** بلاطة فيها جملة واحدة، وقارئ الشاشة بيقف عليها مرة واحدة. / One sentence in one tile, one stop for the reader. */
@Composable
private fun LessonTile(text: String, tag: String) {
    val c = LocalMaatColors.current
    Text(
        text = text,
        color = c.text,
        fontSize = 18.sp,
        lineHeight = 30.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(c.card)
            .border(BorderStroke(1.dp, c.stroke), RoundedCornerShape(18.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .testTag(tag)
    )
}

@Composable
private fun LessonParagraph(text: String, tag: String? = null) {
    Text(
        text = text,
        color = LocalMaatColors.current.text,
        fontSize = 18.sp,
        lineHeight = 30.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
    )
}

/** زر على شكل بلاطة: الاسم اللي بيتقال، والوصف اللي قارئ الشاشة بيقوله. */
/** A button shaped like a tile: the label it says, and the description the screen reader says. */
@Composable
private fun LessonActionButton(label: String, spoken: String, tag: String, onAction: () -> Unit) {
    val c = LocalMaatColors.current
    Text(
        text = label,
        color = c.accent2,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(c.card)
            .border(BorderStroke(1.dp, c.stroke), RoundedCornerShape(18.dp))
            .clickable(role = Role.Button) { onAction() }
            .heightIn(min = 56.dp)
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .semantics { contentDescription = spoken }
            .testTag(tag)
    )
}

@Composable
private fun LessonActionTile(label: String, spoken: String, tag: String, strong: Boolean, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    Text(
        text = label,
        color = if (strong) c.onAccent2 else c.accent2,
        fontSize = if (strong) 22.sp else 18.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (strong) c.accent2 else c.card)
            .border(BorderStroke(1.dp, c.stroke), RoundedCornerShape(18.dp))
            .clickable(role = Role.Button) { onClick() }
            .heightIn(min = 56.dp)
            .padding(horizontal = 18.dp, vertical = 16.dp)
            .semantics { contentDescription = spoken }
            .testTag(tag)
    )
}

private const val DASH_WEIGHT = 17.2f
private const val DASH_GAP_WEIGHT = 5f
