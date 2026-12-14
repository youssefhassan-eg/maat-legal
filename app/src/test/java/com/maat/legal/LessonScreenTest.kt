package com.maat.legal

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.ui.LessonStage
import com.maat.legal.ui.compose.LessonAccountUi
import com.maat.legal.ui.compose.LessonActions
import com.maat.legal.ui.compose.LessonChoiceUi
import com.maat.legal.ui.compose.LessonEssayUi
import com.maat.legal.ui.compose.LessonExamUi
import com.maat.legal.ui.compose.LessonExerciseUi
import com.maat.legal.ui.compose.LessonNoticeAction
import com.maat.legal.ui.compose.LessonNoticeUi
import com.maat.legal.ui.compose.LessonQuestionUi
import com.maat.legal.ui.compose.LessonScreen
import com.maat.legal.ui.compose.LessonSectionUi
import com.maat.legal.ui.compose.LessonSentenceUi
import com.maat.legal.ui.compose.LessonSummaryUi
import com.maat.legal.ui.compose.LessonUiState
import com.maat.legal.ui.compose.LessonVerifyUi
import com.maat.legal.ui.compose.MaatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * بوابة الوصول على شاشة الدرس: الشاشة اللي بتترسم لازم تتكلم. كل حاجة بتتضغط ليها كلمة تتقال،
 * وكل عنوان قسم بيتقرا عنوان فعلًا، والترتيب اللي بيتقرا بيه هو ترتيب الشاشة من فوق لتحت، والمختار
 * في الاختبار بيتقال إنه مختار من غير ما يعتمد على اللون.
 *
 * The accessibility gate on the lesson screen: a screen that draws has to speak. Everything
 * pressable carries words, every section title is a real heading, the reading order is the screen's
 * order top to bottom, and the chosen option is said to be chosen without resting on colour.
 *
 * الشاشة بتترسم لوحدها من غير نشاط ولا حساب، فالتست بيمشي على Robolectric من غير جهاز.
 * The screen is drawn on its own, with no activity and no account, so the test runs on Robolectric
 * with no device.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class LessonScreenTest {

    @get:Rule val rule = createComposeRule()

    /** كل فعل اتطلب من الشاشة، عشان التست يتأكد إن الزرار بيعمل اللي بيقوله. */
    /** Every action the screen asked for, so the test can check a button does what it says. */
    private val asked = ArrayList<String>()

    private fun actions() = object : LessonActions {
        override fun onSignIn() { asked += "signIn" }
        override fun onBack() { asked += "back" }
        override fun onOpenAccessCode() { asked += "code" }
        override fun onOpenExercises() { asked += "exercises" }
        override fun onChoose(question: Int, original: Int) { asked += "choose:$question:$original" }
        override fun onFinishExam() { asked += "finish" }
        override fun onResend() { asked += "resend" }
        override fun onEssayChange(text: String) { asked += "essay:$text" }
        override fun onShowModel() { asked += "model" }
        override fun onSendEssay() { asked += "sendEssay" }
        override fun onEditSummary() { asked += "editSummary" }
        override fun onCloseSummary() { asked += "closeSummary" }
        override fun onSaveSummary(text: String) { asked += "saveSummary:$text" }
        override fun onSendVerification() { asked += "verifySend" }
        override fun onCheckVerification() { asked += "verifyCheck" }
        override fun onSignOut() { asked += "signOut" }
        override fun onOpenTeacher() { asked += "teacher" }
    }

    // ---------------------------------------------------------------- الحالات / the states

    private fun readingState(): LessonUiState = LessonUiState(
        stage = LessonStage.READING,
        lessonId = "ll-01",
        title = "الدرس الأول",
        sectionsHeading = "الشرح",
        sections = listOf(
            LessonSectionUi(
                title = "القسم ١: البيع",
                tag = "section_0",
                sentences = listOf(LessonSentenceUi("البيع عقد بين طرفين.", "sentence_0_0"))
            )
        ),
        summary = LessonSummaryUi(
            heading = "خلاصة الدرس",
            saved = "ملخصي",
            emptyLine = "مفيش ملخص محفوظ لسه.",
            sentences = listOf(LessonSentenceUi("احفظ الفكرة.", "summary_0")),
            editLabel = "عدّل الملخص",
            sheetHeading = "خلاصة الدرس",
            hint = "اكتب ملخصك للدرس هنا.",
            saveLabel = "حفظ الملاحظة",
            closeDesc = "إغلاق الصفحة"
        ),
        exercise = LessonExerciseUi("التمرين: اضغط لفتح الاختبار", "اضغط لفتح اختبار الدرس.")
    )

    private fun examState(): LessonUiState = LessonUiState(
        stage = LessonStage.EXAM,
        lessonId = "ll-01",
        title = "التمارين",
        examTitle = "الدرس الأول",
        exam = LessonExamUi(
            rules = "الاختبار من ١٠ أسئلة.",
            progress = "أجبت عن ١ من ١٠.",
            dashesSpoken = "السؤال ١ من ١٠",
            questions = listOf(
                LessonQuestionUi(
                    numberLine = "السؤال ١ من ١٠ (اختيار من متعدد)",
                    numberTag = "exam_qn_0",
                    text = "ما هو البيع؟",
                    textTag = "exam_q_0",
                    choices = listOf(
                        LessonChoiceUi(0, "أ", "عقد بين طرفين", "اخترت الخيار أ: عقد بين طرفين", true),
                        LessonChoiceUi(1, "ب", "عقد بين ثلاثة", "الخيار ب: عقد بين ثلاثة", false)
                    )
                )
            ),
            finishLabel = "إنهاء الاختبار وعرض النتيجة",
            message = "يمكنك تغيير إجابتك قبل الانتقال للسؤال التالي."
        ),
        essay = LessonEssayUi(
            heading = "سؤال مقالي",
            prompt = "اشرح البيع.",
            label = "مربع كتابة الإجابة المقالية",
            hint = "اكتب إجابتك هنا",
            initialText = "",
            showModelLabel = "اعرض الإجابة النموذجية وقائمة المراجعة",
            model = null,
            sendLabel = "أرسل المقال إلى المعلم",
            status = "",
            statusLive = true
        ),
        account = LessonAccountUi(
            heading = "الحساب",
            line = "مسجل الدخول بالبريد s@x.com.",
            verify = LessonVerifyUi("بريدك مسجّل لكنه غير مُفعّل.", "أرسل رسالة التفعيل", "تحققت من بريدي"),
            signOutLabel = "تسجيل الخروج",
            teacherLabel = "لوحة المتابعة"
        )
    )

    private fun noticeState(): LessonUiState = LessonUiState(
        stage = LessonStage.LOCKED,
        lessonId = "ll-09",
        title = "الدرس التاسع",
        notice = LessonNoticeUi(
            heading = "الدرس مقفول",
            lines = listOf("الدرس السابق لازم تاخد ٥٠ بالمئة."),
            actionLabel = "رجوع إلى الدروس",
            tag = "lesson_locked",
            actionTag = "lesson_locked_back",
            action = LessonNoticeAction.BACK
        )
    )

    // ---------------------------------------------------------------- قراءة الشجرة / reading the tree

    /** كل العقد من كل الجذور: الورقة المنزلقة نافذة تانية ليها جذرها. */
    /** Every node from every root: the sliding sheet is its own window with its own root. */
    private fun everyNode(): List<SemanticsNode> {
        val found = ArrayList<SemanticsNode>()
        fun walk(node: SemanticsNode) {
            found.add(node)
            for (child in node.children) walk(child)
        }
        rule.onAllNodes(androidx.compose.ui.test.isRoot(), useUnmergedTree = true)
            .fetchSemanticsNodes().forEach(::walk)
        return found
    }

    private fun SemanticsNode.words(): String {
        val description = config.getOrNull(SemanticsProperties.ContentDescription)
            ?.joinToString(" ")
            .orEmpty()
        if (description.isNotBlank()) return description.trim()
        return config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty().trim()
    }

    private fun SemanticsNode.isPressable(): Boolean =
        config.contains(SemanticsActions.OnClick) || config.contains(SemanticsActions.OnLongClick)

    private fun pressable(): List<SemanticsNode> = everyNode().filter { it.isPressable() }

    private fun silentPressables(): List<SemanticsNode> = pressable().filter { it.words().isBlank() }

    // ---------------------------------------------------------------- الاختبارات / the tests

    @Test fun everyPressableOnTheExamScreenSaysWhatItDoes() {
        rule.setContent { MaatTheme { LessonScreen(examState(), actions()) } }
        val all = pressable()
        assertTrue("عدد العناصر اللي بتتضغط / pressable count: ${all.size}", all.size >= 6)
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
    }

    @Test fun everyPressableOnTheReadingScreenSaysWhatItDoes() {
        rule.setContent { MaatTheme { LessonScreen(readingState(), actions()) } }
        val all = pressable()
        assertTrue("عدد العناصر اللي بتتضغط / pressable count: ${all.size}", all.size >= 2)
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
    }

    @Test fun theSectionTitlesAndTheLessonTitleAreHeadings() {
        rule.setContent { MaatTheme { LessonScreen(readingState(), actions()) } }
        val headings = everyNode().filter { it.config.contains(SemanticsProperties.Heading) }
        assertTrue("عدد العناوين / heading count: ${headings.size}", headings.size >= 3)
        assertTrue(
            "عنوان من غير كلمة / a heading with no words",
            headings.all { it.words().isNotBlank() }
        )
        assertTrue(
            "عنوان القسم مش عنوان / the section title is not a heading: " +
                headings.joinToString(" | ") { it.words() },
            headings.any { it.words() == "القسم ١: البيع" }
        )
    }

    @Test fun theChosenOptionIsSaidToBeChosen() {
        rule.setContent { MaatTheme { LessonScreen(examState(), actions()) } }
        val chosen = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "exam_o_0_0" }
        val other = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "exam_o_0_1" }
        assertEquals("اخترت الخيار أ: عقد بين طرفين", chosen.words())
        assertEquals("الخيار ب: عقد بين ثلاثة", other.words())
        assertEquals(true, chosen.config.getOrNull(SemanticsProperties.Selected))
        assertEquals(false, other.config.getOrNull(SemanticsProperties.Selected))
    }

    @Test fun theExamProgressIsOneDashPerQuestionAndReadByTheReader() {
        rule.setContent { MaatTheme { LessonScreen(examState(), actions()) } }
        val dashes = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "exam_dashes" }
        assertEquals("السؤال ١ من ١٠", dashes.words())
        // شرطة واحدة لكل سؤال في الحالة دي، والوصف على الحاوية مش على الشرطة.
        // One dash per question in this state, and the description sits on the holder, not the dash.
        assertEquals(1, everyNode().count { it.config.getOrNull(SemanticsProperties.TestTag)?.toString()?.startsWith("exam_dash_") == true })
    }

    @Test fun theReadingOrderGoesDownTheScreen() {
        rule.setContent { MaatTheme { LessonScreen(readingState(), actions()) } }
        val tops = pressable().map { it.boundsInRoot.top }
        assertTrue("الترتيب اتعكس / the order is not top to bottom: $tops", tops == tops.sorted())
    }

    @Test fun theLockMessageIsAnnouncedAndItsButtonGoesBack() {
        rule.setContent { MaatTheme { LessonScreen(noticeState(), actions()) } }
        val heading = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "lesson_locked" }
        assertTrue("المقفول مش متعلن / the lock is not announced", heading.config.contains(SemanticsProperties.LiveRegion))
        assertTrue(heading.config.contains(SemanticsProperties.Heading))
        rule.onNodeWithTag("lesson_locked_back").performClick()
        assertEquals(listOf("back"), asked)
    }

    @Test fun theSummarySheetIsNamedAndItsSaveSendsTheText() {
        val state = readingState().copy(summaryEditing = true)
        rule.setContent { MaatTheme { LessonScreen(state, actions()) } }
        rule.onNodeWithTag("summary_sheet_heading").assertExists()
        rule.onNodeWithTag("summary_editor").assertExists()
        val save = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "summary_save" }
        assertTrue("زرار الحفظ من غير كلمة / the save button has no words", save.words().isNotBlank())
        rule.onNodeWithTag("summary_save").performClick()
        assertTrue("الحفظ بعت النص / the save did not send the text: $asked", asked.single().startsWith("saveSummary:"))
    }

    /**
     * مساحة اللمس ٥٦dp على الأقل لكل حاجة بتتضغط: أزرار الشاشة الكبيرة، والاختيارات، وزرار التمارين.
     * كل واحد بيتقاس في الشجرة اللي بتترسم، مش من الكود.
     *
     * Every pressable is at least 56dp: the screen's big buttons, the options, and the exercise tile.
     * Each one is measured in the tree that is drawn, not from the code.
     */
    @Test fun everyPressableKeepsTheFiftySixTouchTarget() {
        val min = with(rule.density) { 56.dp.toPx() }
        rule.setContent { MaatTheme { LessonScreen(examState(), actions()) } }
        listOf("exam_o_0_0", "exam_o_0_1", "exam_finish", "essay_show_model", "essay_send", "account_button").forEach { tag ->
            rule.onNodeWithTag(tag).performScrollTo()
            val height = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.height
            assertTrue("$tag ارتفاعه $height أقل من ٥٦dp", height >= min)
        }
    }

    @Test fun theExerciseTileAndTheSummaryButtonKeepTheirTouchTarget() {
        val min = with(rule.density) { 56.dp.toPx() }
        rule.setContent { MaatTheme { LessonScreen(readingState(), actions()) } }
        listOf("edit_summary", "open_exercises").forEach { tag ->
            rule.onNodeWithTag(tag).performScrollTo()
            val height = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.height
            assertTrue("$tag ارتفاعه $height أقل من ٥٦dp", height >= min)
        }
    }

    /**
     * الرقم بيتقال مرة واحدة: الشرطات بتقول «السؤال ١ من ١٠»، وسطر العداد المرئي جنبها مش بيتقري
     * تاني، وسؤال رقمه بيتقال في سطره هو.
     *
     * The number is said once: the dashes say "question 1 of 10", the visible counter beside them is
     * not read again, and a question's own number is said on its own line.
     */
    @Test fun theExamCounterIsNotReadTwice() {
        rule.setContent { MaatTheme { LessonScreen(examState(), actions()) } }
        // سطر العداد مش في الشجرة خالص، فمفيش قارئ شاشة بيوقّف عليه.
        // The counter line is not in the tree at all, so no screen reader stops on it.
        val tags = everyNode().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag)?.toString() }
        assertFalse("سطر العداد لسه بيتقري / the counter is still read", tags.contains("exam_status"))
        val dashes = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "exam_dashes" }
        assertEquals("السؤال ١ من ١٠", dashes.words())
    }

    @Test fun theExerciseTileOpensTheExamAndSaysSo() {
        rule.setContent { MaatTheme { LessonScreen(readingState(), actions()) } }
        val tile = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "open_exercises" }
        assertEquals("اضغط لفتح اختبار الدرس.", tile.words())
        rule.onNodeWithTag("open_exercises").performClick()
        assertEquals(listOf("exercises"), asked)
    }
}
