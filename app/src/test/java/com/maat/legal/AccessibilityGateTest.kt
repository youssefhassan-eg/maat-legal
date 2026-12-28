package com.maat.legal

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.ui.LessonStage
import com.maat.legal.util.toArabicDigits
import com.maat.legal.ui.compose.AboutScreen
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
import com.maat.legal.ui.compose.LectureItem
import com.maat.legal.ui.compose.LecturesScreen
import com.maat.legal.ui.compose.LecturePlayerScreen
import com.maat.legal.ui.compose.MaatTheme
import com.maat.legal.ui.compose.GuideGroupUi
import com.maat.legal.ui.compose.GuideIndexScreen
import com.maat.legal.ui.compose.GuideProblemUi
import com.maat.legal.ui.compose.GuideRowUi
import com.maat.legal.ui.compose.GuideTopicScreen
import com.maat.legal.ui.compose.GuideTopicUi
import com.maat.legal.ui.compose.GuideTourActions
import com.maat.legal.ui.compose.GuideTourScreen
import com.maat.legal.ui.compose.GuideTourUi
import com.maat.legal.ui.compose.UpdateActions
import com.maat.legal.ui.compose.UpdatePromptActions
import com.maat.legal.ui.compose.UpdatePromptScreen
import com.maat.legal.ui.compose.UpdatePromptTags
import com.maat.legal.ui.compose.UpdatePromptUi
import com.maat.legal.ui.compose.UpdateScreen
import com.maat.legal.ui.compose.UpdateUi
import com.maat.legal.ui.compose.PlayerActions
import com.maat.legal.ui.compose.PlayerUiState
import com.maat.legal.ui.compose.RecorderActions
import com.maat.legal.ui.compose.RecorderScreen
import com.maat.legal.ui.compose.RecorderUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * بوابة الوصول: الشاشة اللي بتترسم لازم تتكلم. كل حاجة بتتضغط ليها كلمة تتقال، وكل عنوان قسم
 * بيتقرا عنوان فعلًا عشان قارئ الشاشة ينط له، والترتيب اللي بيتقرا بيه هو ترتيب الشاشة من فوق لتحت.
 *
 * The accessibility gate: a screen that draws has to speak. Everything pressable carries words, every
 * section title is a real heading so the screen reader can jump to it, and the order things are read
 * in is the order they appear, top to bottom.
 *
 * الشاشات اللي هنا بتترسم لوحدها من غير نشاط ولا حساب، فالتست بيمشي على Robolectric من غير جهاز.
 * The screens here are drawn on their own, with no activity and no account, so the test runs on
 * Robolectric with no device.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AccessibilityGateTest {

    @get:Rule val rule = createComposeRule()

    /** آخر رابط اتفتح من صفحة المصادر. / The last link opened from the sources page. */
    private var openedUrl: String? = null

    // ---------------------------------------------------------------- الشاشات / the screens

    private fun openAbout() {
        rule.setContent {
            MaatTheme { AboutScreen(versionText = "ماعت 1.0 · v37", onOpen = {}) }
        }
    }

    /** شاشة تنزيل التحديث: عدّاد، وبعد اكتمال التنزيل سؤال تثبيت. */
    private fun openUpdate(question: Boolean) {
        val ui = UpdateUi(
            heading = "تنزيل التحديث",
            versionText = "النسخة ١.٢",
            statusText = "جارٍ التنزيل، ٤٠ بالمئة",
            percent = 40,
            percentText = "٤٠٪",
            progressDescription = "تنزيل التحديث: ٤٠ بالمئة",
            installQuestion = if (question) "هل تريد تثبيت النسخة؟" else null,
            explainer = null,
            explainerAction = null,
            error = null,
            retryLabel = null
        )
        rule.setContent {
            MaatTheme {
                UpdateScreen(
                    ui,
                    object : UpdateActions {
                        override fun onRetry() {}
                        override fun onOpenPermission() {}
                        override fun onInstallYes() {}
                        override fun onInstallNo() {}
                    }
                )
            }
        }
    }

    @Test fun everyPressableOnTheUpdateScreenSaysWhatItDoes() {
        openUpdate(question = true)
        val all = pressable()
        assertTrue("عدد العناصر اللي بتتضغط / pressable count: ${all.size}", all.size >= 2)
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
    }

    @Test fun theUpdateStatusIsAnnouncedAndTheBarCarriesThePercent() {
        openUpdate(question = false)
        val status = everyNode().firstOrNull { it.config.contains(SemanticsProperties.LiveRegion) }
        assertTrue("الحالة لازم تكون منطقة حية / the status must be a live region", status != null)
        assertTrue("الحالة لازم تقول النسبة / the status must carry the percentage", status!!.words().contains("٤٠"))
        val bar = everyNode().firstOrNull { it.config.contains(SemanticsProperties.ProgressBarRangeInfo) }
        assertTrue("شريط التقدم لازم يحمل النسبة / the bar must carry the percentage", bar != null)
        assertTrue("وصف الشريط بيقول النسبة / the bar's description says the percentage", bar!!.words().contains("٤٠"))
    }

    /** شاشة سؤال التحديث: الجديد في النسخة كلام عادي، وبعده نعم أو لا. */
    /** The update question screen: what is new in this version as ordinary words, then yes or no. */
    private fun openUpdatePrompt() {
        val ui = UpdatePromptUi(
            heading = "يوجد تحديث جديد",
            versionText = "النسخة ١.٢",
            question = "نسختك الحالية ١.١.٣. هل تريد التحديث الآن؟",
            notesHeading = "الجديد في النسخة",
            notes = listOf(
                "جدول جلسات للمحامين: جلسة بتاريخ ووقت ومحكمة وموكل.",
                "إصلاح في الترقية بيحمي بياناتك القديمة."
            ),
            notesUnavailable = null
        )
        rule.setContent {
            MaatTheme {
                UpdatePromptScreen(
                    ui,
                    object : UpdatePromptActions {
                        override fun onYes() {}
                        override fun onNo() {}
                    }
                )
            }
        }
    }

    @Test fun everyPressableOnTheUpdatePromptSaysWhatItDoesAndTheNotesAreReadInOrder() {
        openUpdatePrompt()
        val all = pressable()
        assertTrue("عدد العناصر اللي بتتضغط / pressable count: ${all.size}", all.size >= 2)
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
        // الزرارين مساحة لمسهم ٤٨ على الأقل، وهم بره أي حاجة بتتسكرول فبنقيسهم في مكانهم.
        // The two buttons have a touch area of at least 48, and they sit outside anything scrollable,
        // so they are measured where they are.
        assertTouchAtLeastHere(UpdatePromptTags.YES, 48)
        assertTouchAtLeastHere(UpdatePromptTags.NO, 48)
        // عنوان منطقة الملاحظات عنوان مقروء بكلمة.
        // The notes region's heading is a heading, with words in it.
        val heading = rule.onNodeWithTag(UpdatePromptTags.NOTES_HEADING).fetchSemanticsNode()
        assertTrue(
            "عنوان «الجديد في النسخة» مش عنوان / the notes heading is not a heading",
            heading.config.contains(SemanticsProperties.Heading)
        )
        assertTrue("عنوان الملاحظات من غير كلمة / the notes heading has no words", heading.words().isNotBlank())
        // والملاحظات نفسها نص عادي بيتقرا بالترتيب، والزرارين أدوارهم أزرار.
        // The notes themselves are plain text read in order, and the two buttons carry the button role.
        rule.onNodeWithText("جدول جلسات للمحامين: جلسة بتاريخ ووقت ومحكمة وموكل.").assertExists()
        rule.onNodeWithText("إصلاح في الترقية بيحمي بياناتك القديمة.").assertExists()
        val yes = rule.onNodeWithTag(UpdatePromptTags.YES).fetchSemanticsNode()
        assertEquals(
            "زر «نعم» مش مقروء كزر / the yes button is not read as a button",
            Role.Button,
            yes.config.getOrNull(SemanticsProperties.Role)
        )
    }

    /** مساحة لمس عنصر من غير ما نفترض إنه جوه حاجة بتتسكرول. */
    /** A node's touch area without assuming it sits inside something scrollable. */
    private fun assertTouchAtLeastHere(tag: String, minDp: Int) {
        val node = rule.onNodeWithTag(tag).fetchSemanticsNode()
        val min = with(rule.density) { minDp.dp.toPx() }
        assertTrue(
            "$tag مساحة لمسه ${node.touchBoundsInRoot.height}px أقل من $minDp" + "dp ($min px)",
            node.touchBoundsInRoot.height >= min
        )
    }

    private fun openLectures() {
        val items = listOf(
            LectureItem(
                id = "l1",
                title = "البيع والشراء",
                line = "البيع والشراء، ١٢ دقيقة، ٣ ميجا",
                detail = "الدرس الأول",
                actionLabel = "تشغيل",
                canDelete = true
            ),
            LectureItem(
                id = "l2",
                title = "الوكالة",
                line = "الوكالة، ٢٠ دقيقة، ٥ ميجا",
                detail = "الدرس التاني",
                actionLabel = "تنزيل",
                canDelete = false
            )
        )
        rule.setContent {
            MaatTheme {
                LecturesScreen(
                    heading = "التسجيلات",
                    status = "جاهز",
                    emptyText = null,
                    items = items,
                    onAction = {},
                    onDelete = {}
                )
            }
        }
    }

    /**
     * شاشة السوابق: صف عنوان قسم، وصفّين حكم بيتفتحوا. الصفوف بترسم بـCaseCards زي الشاشة نفسها.
     * The case-law screen: a section title row and two ruling rows that open, drawn with CaseCards
     * exactly as the screen draws them.
     */
    private fun openCases() {
        val rows = listOf(
            com.maat.legal.ui.Row("أحكام المحكمة الدستورية العليا", kind = com.maat.legal.ui.RowKind.HEADER),
            com.maat.legal.ui.Row(
                text = "الطعن رقم ٣٠٩ لسنة ٦٠\nحقوق اجتماعية وثقافية · تاريخ الإصدار: ١٩٩١-٠٥-٠٨",
                description = "الطعن رقم ٣٠٩ لسنة ٦٠، حقوق اجتماعية وثقافية · تاريخ الإصدار: ١٩٩١-٠٥-٠٨. اضغط لقراءة الحكم كامل",
                kind = com.maat.legal.ui.RowKind.NAV,
                onClick = {}
            ),
            com.maat.legal.ui.Row(
                text = "الطعن رقم ٨٥٣٥ لسنة ٩٤\nمن غير تصنيف في المصدر · ضمن حكم مشترك",
                description = "الطعن رقم ٨٥٣٥ لسنة ٩٤، من غير تصنيف في المصدر · ضمن حكم مشترك. اضغط لقراءة الحكم كامل",
                kind = com.maat.legal.ui.RowKind.NAV,
                onClick = {}
            )
        )
        rule.setContent {
            MaatTheme { com.maat.legal.ui.compose.CaseCards(rows) }
        }
    }

    /**
     * قايمة البحث في الموسوعة (نفس اللي شاشة البحث بترسمها): عنوان قسم، وقانون بسطرين، ومادة بسطرين.
     * The encyclopedia's search list, the same one the search screen draws: a section title, a
     * two-line law row and a two-line article row.
     */
    private fun openSearchList() {
        val rows = listOf(
            com.maat.legal.ui.Row("القانون المدني", kind = com.maat.legal.ui.RowKind.HEADER),
            com.maat.legal.ui.Row(
                text = "القانون المدني، القانون 131/1948\n1,095 مادة كاملة",
                kind = com.maat.legal.ui.RowKind.NAV,
                onClick = {}
            ),
            com.maat.legal.ui.Row(
                text = "المادة 1\nيُعمل بأحكام هذا القانون في المعاملات المدنية",
                kind = com.maat.legal.ui.RowKind.NAV,
                onClick = {}
            ),
            com.maat.legal.ui.Row("مفيش نتيجة مطابقة", kind = com.maat.legal.ui.RowKind.SECONDARY)
        )
        rule.setContent {
            MaatTheme { com.maat.legal.ui.compose.BrowseList(rows) }
        }
    }

    /** صفحة المصادر زي ما الشاشة بترسمها: سطران مصدر ورابط الأحكام. */
    /** The sources page as the screen draws it: two source rows and the rulings link. */
    private fun openSources() {
        val rows = listOf(
            com.maat.legal.ui.compose.SourceRow(
                title = "القانون المدني",
                tool = "القانون 131/1948",
                articles = "1,095",
                sourceUrl = "https://alhasswalawfirm.com/law-library/law-131-1948",
                official = false,
                checked = "2026-12-05"
            ),
            com.maat.legal.ui.compose.SourceRow(
                title = "قانون الإجراءات الجنائية الجديد",
                tool = "القانون 174/2025",
                articles = "546",
                sourceUrl = "https://manshurat.org/content/qnwn-ljrt-ljnyy-rqm-174-lsn-2025-0",
                official = false,
                checked = "2026-12-05"
            )
        )
        openedUrl = null
        rule.setContent {
            MaatTheme { com.maat.legal.ui.compose.SourcesScreen(rows) { openedUrl = it } }
        }
    }

    // ---------------------------------------------------------------- الدليل والجولة / the guide and the tour

    /** جولة أول التشغيل على شاشة واحدة، من غير نشاط ولا حساب. / One tour screen, no activity and no account. */
    private fun openGuideTour(index: Int = 0, total: Int = 5) {
        rule.setContent {
            MaatTheme {
                GuideTourScreen(
                    state = GuideTourUi(
                        title = "ابحث عن مادة",
                        spokenTitle = "الخطوة ${index + 1} من $total: ابحث عن مادة",
                        stepLabel = "الخطوة ${index + 1} من $total",
                        sentence = "اكتب رقم المادة أو كلمة من نصها، وتجدها في ثانية.",
                        points = listOf("من الرئيسية، انتقل إلى خانة البحث.", "ثم المس: ابحث."),
                        index = index,
                        total = total
                    ),
                    actions = GuideTourActions(
                        onPrev = {},
                        onNext = {},
                        onFinish = {},
                        onSkip = {}
                    )
                )
            }
        }
    }

    /** فهرس الدليل: مجموعتان، وثلاث مهام. / The guide's index: two groups and three tasks. */
    private fun openGuideIndex() {
        val groups = listOf(
            GuideGroupUi(
                id = "START",
                heading = "البداية",
                rows = listOf(
                    GuideRowUi("search", "أبحث عن مادة", "الرئيسية، ثم خانة البحث."),
                    GuideRowUi("browse", "أفتح قانونًا كاملًا", "القائمة، ثم الأقسام.")
                )
            ),
            GuideGroupUi(
                id = "READ",
                heading = "القراءة والحفظ",
                rows = listOf(GuideRowUi("save", "أحفظ مادة وأرجع لها", "شاشة المادة، ثم إضافة إلى المفضلة."))
            )
        )
        rule.setContent {
            MaatTheme {
                GuideIndexScreen(
                    intro = "كل مهمة في التطبيق، ومكانها، وخطواتها.",
                    groups = groups,
                    onOpen = {},
                    onReplayTour = {}
                )
            }
        }
    }

    /** موضوع واحد بكل أقسامه. / One topic with every section. */
    private fun openGuideTopic() {
        rule.setContent {
            MaatTheme {
                GuideTopicScreen(
                    topic = GuideTopicUi(
                        title = "أبحث عن مادة",
                        start = "الرئيسية، ثم خانة البحث تحت: كيف أساعدك؟",
                        steps = listOf("انتقل بالتركيز إلى حقل البحث.", "اكتب رقم المادة.", "المس: ابحث."),
                        heard = listOf("جارٍ البحث.", "تم العثور على عدد المواد."),
                        problems = listOf(GuideProblemUi("لا توجد نتائج.", "جرّب كلمة أبسط.")),
                        roles = "لا فرق بين الأدوار."
                    ),
                    onReplayTour = {}
                )
            }
        }
    }

    // ---------------------------------------------------------------- قراءة الشجرة / reading the tree

    /** كل عنصر في الشجرة اللي قارئ الشاشة بيقراها، من الجذر لتحت.
     *  Every node in the tree the screen reader reads, from the root down. */
    private fun everyNode(): List<SemanticsNode> {
        val found = ArrayList<SemanticsNode>()
        fun walk(node: SemanticsNode) {
            found.add(node)
            for (child in node.children) walk(child)
        }
        // الشاشة ممكن يكون ليها أكتر من جذر (ورقة منزلقة نافذة تانية)، فبنتنقل في كلهم.
        // A screen can have more than one root (a sliding sheet is its own window), so every root is
        // walked.
        rule.onAllNodes(androidx.compose.ui.test.isRoot(), useUnmergedTree = false)
            .fetchSemanticsNodes().forEach(::walk)
        return found
    }

    /** الكلمات اللي العنصر بيتقال بيها: وصفه، أو نصه، أو اللي المستخدم كاتبه.
     *  The words a node is spoken with: its description, or its text, or what the user typed. */
    private fun SemanticsNode.words(): String {
        // قارئ الشاشة بينطق الوصف بدل النص لما الاتنين على نفس العنصر، فبنمشي زي ما بيعمل:
        // الوصف لو موجود، وإلا النص، وإلا اللي المستخدم كاتبه.
        // The screen reader speaks the description instead of the text when a node carries both,
        // so this follows it: the description when there is one, else the text, else what was typed.
        val description = config.getOrNull(SemanticsProperties.ContentDescription)
            ?.joinToString(" ")
            .orEmpty()
        if (description.isNotBlank()) return description.trim()
        val text = config.getOrNull(SemanticsProperties.Text)
            ?.joinToString(" ") { it.text }
            .orEmpty()
        val typed = config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
        return listOf(text, typed).joinToString(" ").trim()
    }

    private fun SemanticsNode.isPressable(): Boolean =
        config.contains(SemanticsActions.OnClick) || config.contains(SemanticsActions.OnLongClick)

    private fun SemanticsNode.isHiddenFromTheReader(): Boolean =
        config.contains(SemanticsProperties.InvisibleToUser)

    private fun pressable(): List<SemanticsNode> =
        everyNode().filter { it.isPressable() && !it.isHiddenFromTheReader() }

    /** أي عنصر بيتضغط ومابينطقش، وبيتعرض بموضعه عشان يتلاقى في الشاشة بسرعة.
     *  Any pressable node with no words, reported with its place so it is quick to find. */
    private fun silentPressables(): List<SemanticsNode> = pressable().filter { it.words().isBlank() }

    // ---------------------------------------------------------------- الاختبارات / the tests

    @Test fun everyPressableOnTheAboutScreenSaysWhatItDoes() {
        openAbout()
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
    }

    @Test fun theAboutScreenTitlesAreHeadings() {
        openAbout()
        val headings = everyNode().filter { it.config.contains(SemanticsProperties.Heading) }
        // الشاشة فيها أقسامها الثمانية كعناوين، فالأقل خمسة معناه إن العناوين بقت نص عادي.
        // The screen carries its eight sections as headings, so fewer than five means the headings
        // turned into plain text.
        assertTrue("عدد العناوين / heading count: ${headings.size}", headings.size >= 5)
        assertTrue(
            "عنوان من غير كلمة / a heading with no words",
            headings.all { it.words().isNotBlank() }
        )
    }

    @Test fun everyPressableOnTheGuideTourSaysWhatItDoes() {
        openGuideTour()
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط في الجولة ومابتنطقش / pressable nodes with no words on the tour: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
    }

    @Test fun theTourHeadingCarriesItsStepNumberAndIsAHeading() {
        openGuideTour(index = 1)
        val title = rule.onNodeWithTag("guide_step_title").fetchSemanticsNode()
        assertTrue("العنوان مش موسوم عنوان / the tour title is not a heading", title.config.contains(SemanticsProperties.Heading))
        assertTrue(
            "الرقم مش في العنوان المسموع / the step number is not in the spoken title: " + title.words(),
            title.words().contains("الخطوة")
        )
    }

    @Test fun theTourHasOneSkipAndNoPreviousOnItsFirstStep() {
        openGuideTour(index = 0)
        rule.onNodeWithTag("guide_skip").assertExists()
        rule.onNodeWithTag("guide_prev").assertDoesNotExist()
        rule.onNodeWithTag("guide_next").assertExists()
        rule.onNodeWithTag("guide_finish").assertDoesNotExist()
    }

    @Test fun theTourEndsWithFinishAndNoNext() {
        openGuideTour(index = 4)
        rule.onNodeWithTag("guide_finish").assertExists()
        rule.onNodeWithTag("guide_next").assertDoesNotExist()
        rule.onNodeWithTag("guide_prev").assertExists()
    }

    @Test fun everyRowOnTheGuideIndexSaysWhereItStarts() {
        openGuideIndex()
        val silent = silentPressables()
        assertTrue(
            "صفوف فهرس بلا كلام / index rows with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
        val headings = everyNode().filter { it.config.contains(SemanticsProperties.Heading) }
        assertTrue("عدد عناوين المجموعات / group heading count: ${headings.size}", headings.size >= 2)
    }

    @Test fun everyPressableOnTheGuideTopicSaysWhatItDoes() {
        openGuideTopic()
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط في الموضوع ومابتنطقش / pressable nodes with no words on a topic: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
        val headings = everyNode().filter { it.config.contains(SemanticsProperties.Heading) }
        // أقسام الموضوع: من أين تبدأ، الخطوات، ما تسمعه، لو حصلت مشكلة، فروق الأدوار.
        // The topic's sections: where to start, steps, what is heard, problems, role differences.
        assertTrue("عدد عناوين الموضوع / topic heading count: ${headings.size}", headings.size >= 5)
    }

    @Test fun everyPressableOnTheLecturesScreenSaysWhatItDoes() {
        openLectures()
        val all = pressable()
        // زرارين لكل تسجيل في التست ده: تشغيل/تنزيل، والحذف للمعلم بس.
        // Two buttons per lecture in this test: play/download, and delete for the teacher only.
        assertTrue("عدد العناصر اللي بتتضغط / pressable count: ${all.size}", all.size >= 3)
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
    }

    @Test fun theLectureLineIsSpokenInOnePiece() {
        openLectures()
        // اسم التسجيل ومدته وحجمه سطر واحد بيتقري مرة واحدة، مش تلات عناصر ورا بعض.
        // The name, the length and the size are one line read once, not three nodes in a row.
        val spoken = everyNode().map { it.words() }
        assertTrue(
            "سطر التسجيل مش متقري كوحدة / the lecture line is not read as one piece",
            spoken.any { it == "البيع والشراء، ١٢ دقيقة، ٣ ميجا" }
        )
    }

    @Test fun everyRulingRowOnTheCasesScreenSaysWhatItOpens() {
        openCases()
        val all = pressable()
        assertTrue("عدد الأحكام اللي بتتضغط / pressable ruling count: ${all.size}", all.size >= 2)
        val silent = silentPressables()
        assertTrue(
            "صفوف أحكام بتتضغط ومابتنطقش / ruling rows with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
        // رقم الطعن بيتقال في وصف الصف، فالطالب بيسمع الحكم قبل ما يفتحه.
        // The appeal number is spoken in the row's description, so the student hears the ruling
        // before opening it.
        assertTrue(
            "رقم الطعن مش في الكلام / the appeal number is not spoken",
            all.any { it.words().contains("٣٠٩") } && all.any { it.words().contains("٨٥٣٥") }
        )
    }

    @Test fun theCasesSectionTitleIsAHeading() {
        openCases()
        val headings = everyNode().filter { it.config.contains(SemanticsProperties.Heading) }
        assertTrue(
            "عنوان قسم السوابق مش عنوان / the cases section title is not a heading: " +
                headings.joinToString(" | ") { it.words() },
            headings.any { it.words() == "أحكام المحكمة الدستورية العليا" }
        )
    }

    @Test fun theCasesReadingOrderGoesDownTheScreen() {
        openCases()
        val tops = pressable().map { it.boundsInRoot.top }
        assertTrue("ترتيب الأحكام اتعكس / the ruling order is not top to bottom: $tops", tops == tops.sorted())
    }

    @Test fun everyRowOnTheSearchScreenSaysWhatItOpens() {
        openSearchList()
        val all = pressable()
        assertTrue("عدد الصفوف اللي بتتضغط / pressable row count: ${all.size}", all.size >= 2)
        val silent = silentPressables()
        assertTrue(
            "صفوف بحث بتتضغط ومابتنطقش / search rows with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
    }

    @Test fun aTwoLineSearchRowIsOneStopForTheReader() {
        openSearchList()
        // القانون بسطرين بيتقري مرة واحدة: العنصر اللي بيتضغط واحد، مش سطرين ورا بعض.
        // A two-line law row is read once: one pressable node, not two lines in a row.
        val lawStops = pressable().filter { it.words().contains("1,095") }
        assertTrue("سطر القانون اتقري في أكتر من وقفة / the law row is more than one stop: ${lawStops.size}", lawStops.size == 1)
    }

    @Test fun theSearchSectionTitleIsAHeading() {
        openSearchList()
        val headings = everyNode().filter { it.config.contains(SemanticsProperties.Heading) }
        assertTrue(
            "عنوان قسم البحث مش عنوان / the search section title is not a heading: " +
                headings.joinToString(" | ") { it.words() },
            headings.any { it.words() == "القانون المدني" }
        )
    }

    @Test fun everyRowOnTheSourcesPageSaysWhatItOpens() {
        openSources()
        val all = pressable()
        // سطرين قانون + رابط الأحكام = ٣ عناصر بتتضغط على الأقل.
        // Two law rows plus the rulings link = at least three pressable nodes.
        assertTrue("عدد عناصر صفحة المصادر / pressable count on the sources page: ${all.size}", all.size >= 3)
        val silent = silentPressables()
        assertTrue(
            "عناصر صفحة المصادر الصامتة / silent nodes on the sources page: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
        // كل صف بيعرّف نفسه باسم القانون اللي بيفتحه.
        // Every row names the law it opens.
        assertTrue(
            "صف المصدر مش مسمّى باسم القانون / a source row does not name its law",
            all.any { it.words().contains("القانون المدني") }
        )
    }

    @Test fun theSourcesPageTitlesAreHeadings() {
        openSources()
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val intro = ctx.getString(R.string.sources_intro)
        val headings = everyNode().filter { it.config.contains(SemanticsProperties.Heading) }
        assertTrue("عدد عناوين صفحة المصادر / heading count on the sources page: ${headings.size}", headings.isNotEmpty())
        assertTrue(
            "عنوان من غير كلمة في صفحة المصادر / a heading with no words",
            headings.all { it.words().isNotBlank() }
        )
        // مقدمة الصفحة بتتقري عنوان، فهي أول حاجة قارئ الشاشة بيقف عليها.
        // The page's introduction reads as a heading, so it is the first thing the reader stops on.
        assertTrue(
            "مقدمة صفحة المصادر مش عنوان / the sources introduction is not a heading: " +
                headings.joinToString(" | ") { it.words().take(30) },
            headings.any { it.words() == intro.trim() }
        )
    }

    @Test fun theRulingsLinkOnTheSourcesPageIsNamedAndOpensTheSourceSite() {
        openSources()
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val description = ctx.getString(R.string.rulings_site_desc)
        // الرابط تحت المقدمة، فبنتمرر له زي ما المستخدم بيعمل، وبنضغطه.
        // The link sits under the introduction, so the list scrolls to it the way a person would,
        // and then it is pressed.
        rule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("sources_rulings_link"))
        val link = rule.onNodeWithTag("sources_rulings_link")
        // الاسم اللي قارئ الشاشة بيقوله للرابط هو وصفه من نفس المورد اللي الشاشة بتقراه، بلغة الجهاز.
        // الاختبار ده بيشتغل على لغة الجهاز الافتراضية (إنجليزي في روبوليكتريك)، فالمقارنة مع المورد
        // نفسه مش مع جملة عربية مكتوبة هنا.
        // The name the screen reader says for the link is its description from the same resource the
        // screen reads, in the device's language. This test runs in Robolectric's default locale
        // (English), so it compares against the resource itself, not against Arabic typed here.
        val spoken = everyNode().firstOrNull { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag) == "sources_rulings_link" }?.words().orEmpty()
        org.junit.Assert.assertEquals(
            "رابط الأحكام من غير اسم / the rulings link is not named with its own description",
            description.trim(),
            spoken
        )
        link.performClick()
        org.junit.Assert.assertEquals(
            "الرابط بيفتح مكان تاني / the link opens somewhere else",
            "https://www.mksegypt.org",
            openedUrl
        )
    }

    @Test fun theSourcesPageReadsTopToBottom() {
        openSources()
        val tops = pressable().map { it.boundsInRoot.top }
        assertTrue("ترتيب صفحة المصادر اتعكس / the sources order is not top to bottom: $tops", tops == tops.sorted())
    }

    @Test fun theReadingOrderGoesDownTheScreen() {
        openLectures()
        val tops = pressable().map { it.boundsInRoot.top }
        val sorted = tops.sorted()
        // ترتيب القراءة هو ترتيب الشجرة، والشجرة لازم تنزل مع الشاشة. لو اتعكسوا، قارئ الشاشة
        // بيقفز لفوق وتحت من غير سبب.
        // The reading order is the tree order, and the tree has to go down the screen. When they
        // disagree, the screen reader jumps up and down for no reason.
        assertTrue("الترتيب اتعكس / the order is not top to bottom: $tops", tops == sorted)
    }

    // ---------------------------------------------------------------- شاشة الدرس / the lesson screen

    /** كل فعل اتطلب من شاشة الدرس في التست. / Every action the lesson screen asked for in the test. */
    private val lessonAsked = ArrayList<String>()

    private fun lessonActions() = object : LessonActions {
        override fun onSignIn() { lessonAsked += "signIn" }
        override fun onBack() { lessonAsked += "back" }
        override fun onOpenAccessCode() { lessonAsked += "code" }
        override fun onOpenExercises() { lessonAsked += "exercises" }
        override fun onChoose(question: Int, original: Int) { lessonAsked += "choose:$question:$original" }
        override fun onFinishExam() { lessonAsked += "finish" }
        override fun onResend() { lessonAsked += "resend" }
        override fun onEssayChange(text: String) { lessonAsked += "essay:$text" }
        override fun onShowModel() { lessonAsked += "model" }
        override fun onSendEssay() { lessonAsked += "sendEssay" }
        override fun onEditSummary() { lessonAsked += "editSummary" }
        override fun onCloseSummary() { lessonAsked += "closeSummary" }
        override fun onSaveSummary(text: String) { lessonAsked += "saveSummary:$text" }
        override fun onSendVerification() { lessonAsked += "verifySend" }
        override fun onCheckVerification() { lessonAsked += "verifyCheck" }
        override fun onSignOut() { lessonAsked += "signOut" }
        override fun onOpenTeacher() { lessonAsked += "teacher" }
    }

    /** حالة الدرس وهو بيتقرا: قسم بجملة، وخلاصة، وزرار التمارين. */
    /** The lesson while it is read: a section with a sentence, a summary and the exercises tile. */
    private fun lessonReading() = LessonUiState(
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

    /** حالة التمارين: سؤال واحد، خيار مختار وخيار مش مختار، ومقال وحساب. */
    /** The exercises: one question with a chosen and an unchosen option, the essay and the account. */
    private fun lessonExam() = LessonUiState(
        stage = LessonStage.EXAM,
        lessonId = "ll-01",
        title = "التمارين",
        examTitle = "الدرس الأول",
        exam = LessonExamUi(
            rules = "الاختبار من ١٠ أسئلة.",
            progress = "أجبت عن ١ من ١٠.",
            dashesSpoken = "أجبت عن ١ من ١٠.",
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

    /** حالة القفل: رسالة واحدة وزر رجوع. / The lock: one message and a back button. */
    private fun lessonLocked() = LessonUiState(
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

    private fun openLessonReading() {
        rule.setContent { MaatTheme { LessonScreen(lessonReading(), lessonActions()) } }
    }

    private fun openLessonExam() {
        rule.setContent { MaatTheme { LessonScreen(lessonExam(), lessonActions()) } }
    }

    @Test fun everyPressableOnTheLessonReadingScreenSaysWhatItDoes() {
        openLessonReading()
        val all = pressable()
        assertTrue("عدد العناصر اللي بتتضغط / pressable count: ${all.size}", all.size >= 2)
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
    }

    @Test fun everyPressableOnTheLessonExamScreenSaysWhatItDoes() {
        openLessonExam()
        val all = pressable()
        assertTrue("عدد العناصر اللي بتتضغط / pressable count: ${all.size}", all.size >= 6)
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
    }

    @Test fun theLessonSectionTitleAndTheLessonTitleAreHeadings() {
        openLessonReading()
        val headings = everyNode().filter { it.config.contains(SemanticsProperties.Heading) }
        assertTrue(
            "عنوان القسم مش عنوان / the section title is not a heading: " +
                headings.joinToString(" | ") { it.words() },
            headings.any { it.words() == "القسم ١: البيع" }
        )
        // الشاشة فيها تلات عناوين على الأقل: عنوان الشرح، وعنوان القسم، وعنوان الخلاصة.
        // The screen carries at least three headings: the explanation, the section and the summary.
        assertTrue("عدد العناوين / heading count: ${headings.size}", headings.size >= 3)
        assertTrue("عنوان من غير كلمة / a heading with no words", headings.all { it.words().isNotBlank() })
    }

    /**
     * عنوان الدرس نفسه في وضع التمارين: بيتقرا عنوان، والاسم هو اسم الدرس.
     * The lesson's own title in exercise mode: it reads as a heading, and its name is the lesson's.
     */
    @Test fun theLessonTitleInExerciseModeIsAHeading() {
        openLessonExam()
        val headings = everyNode().filter { it.config.contains(SemanticsProperties.Heading) }
        assertTrue(
            "عنوان الدرس مش عنوان / the lesson title is not a heading: " +
                headings.joinToString(" | ") { it.words() },
            headings.any { it.words() == "الدرس الأول" }
        )
    }

    /**
     * رسالة القفل معلنة: عنوانها بيتقرا عنوان وبيتعلن لقارئ الشاشة (live region)، وزرها بيرجّع.
     * The lock message is announced: its heading reads as a heading and is announced to the screen
     * reader (a live region), and its button goes back.
     */
    @Test fun theLockMessageIsAnnouncedAndItsButtonGoesBack() {
        rule.setContent { MaatTheme { LessonScreen(lessonLocked(), lessonActions()) } }
        val heading = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "lesson_locked" }
        assertTrue("المقفول مش متعلن / the lock is not announced", heading.config.contains(SemanticsProperties.LiveRegion))
        assertTrue("عنوان المقفول مش عنوان / the lock heading is not a heading", heading.config.contains(SemanticsProperties.Heading))
        rule.onNodeWithTag("lesson_locked_back").performScrollTo().performClick()
        org.junit.Assert.assertEquals(listOf("back"), lessonAsked)
    }

    /** العقد في الشجرة غير المدمجة، عشان الشرطات (بلوكات بلا نص) تتشاف. / The unmerged tree's nodes, so the dashes (text-less boxes) can be seen. */
    private fun unmergedNodes(): List<SemanticsNode> {
        val found = ArrayList<SemanticsNode>()
        fun walk(node: SemanticsNode) {
            found.add(node)
            for (child in node.children) walk(child)
        }
        rule.onAllNodes(androidx.compose.ui.test.isRoot(), useUnmergedTree = true)
            .fetchSemanticsNodes().forEach(::walk)
        return found
    }

    /**
     * مؤشر التقدم: شرطة لكل سؤال، ومقروء بصوته — «أجبت عن ١ من ١٠» — فالطالب الكفيف بيعرف
     * تقدمه من غير ما يشوف الشرطات.
     * The progress indicator: one dash per question, and read in words — "you answered 1 of 10" — so
     * a blind student knows their progress without seeing the dashes.
     */
    @Test fun theExamProgressIsOneDashPerQuestionAndReadByTheReader() {
        openLessonExam()
        val dashes = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "exam_dashes" }
        assertTrue("المؤشر مش مقروء: " + dashes.words(), dashes.words().contains("أجبت عن ١ من ١٠"))
        val tags = unmergedNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag)?.toString() }
        assertEquals("شرطة واحدة للسؤال الواحد", 1, tags.count { it == "exam_dash_0" })
        assertFalse("شرطة زيادة", tags.contains("exam_dash_1"))
    }

    /**
     * الرقم بيتقال مرة واحدة: الشرطات هي اللي بتقوله، وسطر العداد المرئي مش في شجرة الدلالات خالص،
     * فقارئ الشاشة مابيسمعوش مرتين.
     * The number is said once: the dashes say it, and the visible counter is not in the semantics
     * tree at all, so the screen reader does not hear it twice.
     */
    @Test fun theExamCounterIsNotReadTwice() {
        openLessonExam()
        val tags = everyNode().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag)?.toString() }
        assertFalse("سطر العداد لسه بيتقري / the counter is still read", tags.contains("exam_status"))
        val dashes = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "exam_dashes" }
        assertTrue("المؤشر مابيقولش الرقم / the indicator does not say the number", dashes.words().contains("من"))
    }

    @Test fun theLessonReadingOrderGoesDownTheScreen() {
        openLessonReading()
        val tops = pressable().map { it.boundsInRoot.top }
        assertTrue("الترتيب اتعكس / the order is not top to bottom: $tops", tops == tops.sorted())
    }

    /**
     * مساحة اللمس الفعلية ٥٦dp لزرار التمارين: المقاس من مساحة اللمس اللي النظام بيحسبها، مش من
     * حدود شجرة الدلالات.
     * The exercise button's real touch area is 56dp: measured from the touch bounds the system uses,
     * not from the semantics tree's bounds.
     */
    @Test fun theLessonExerciseTileKeepsTheFiftySixTouchTarget() {
        openLessonReading()
        assertTouchAtLeast("open_exercises")
    }

    @Test fun theLessonOptionKeepsTheFiftySixTouchTarget() {
        openLessonExam()
        assertTouchAtLeast("exam_o_0_0")
    }


    /** شاشة المسجل وفيها تسجيل اتقطع، من غير نشاط ولا ميكروفون. / The recorder with an interrupted recording, no activity and no mic. */
    private fun openRecorderWithInterrupted() {
        val state = RecorderUiState(
            retentionLine = "التسجيلات بتتمسح بعد ثلاثين يومًا من تاريخها.",
            savedHeading = "التسجيلات المحفوظة",
            interruptedTitle = "تسجيل اتقطع",
            interruptedPlayLabel = "تشغيل",
            interruptedDiscardLabel = "مسحه",
            noneLine = "مفيش تسجيلات لسه.",
            startLabel = "ابدأ التسجيل",
            pauseLabel = "وقف",
            resumeLabel = "كمّل",
            finishLabel = "خلّص"
        )
        state.interruptedLine = "مدة التسجيل دقيقة ونص، وابتدى ١٤ ديسمبر ٢٠٢٦."
        rule.setContent {
            MaatTheme {
                RecorderScreen(state, object : RecorderActions {
                    override fun onStart() = Unit
                    override fun onPause() = Unit
                    override fun onResume() = Unit
                    override fun onFinish() = Unit
                    override fun onPlay(index: Int) = Unit
                    override fun onClean(index: Int) = Unit
                    override fun onUndo(index: Int) = Unit
                    override fun onPublish(index: Int) = Unit
                    override fun onDelete(index: Int) = Unit
                    override fun onPlayInterrupted() = Unit
                    override fun onDiscardInterrupted() = Unit
                    override fun onDownloadModel() = Unit
                })
            }
        }
    }

    /**
     * كارت التسجيل اللي اتقطع بيتكلم: عنوانه عنوان فعلًا، وسطره بيتقري لوحده لما يتغير، وزراريه
     * مساحة لمسهم ٤٨dp على الأقل مقاسة من `touchBoundsInRoot`.
     *
     * The interrupted-recording card speaks: its title is a real heading, its line is announced when
     * it changes, and its buttons have at least 48dp of touch measured from `touchBoundsInRoot`.
     */
    @Test fun theInterruptedRecordingCardSpeaksAndItsButtonsAreBigEnough() {
        openRecorderWithInterrupted()

        val title = rule.onNodeWithTag("rec_interrupted_title").fetchSemanticsNode()
        assertTrue("عنوان الكارت عنوان", title.config.contains(SemanticsProperties.Heading))

        val line = rule.onNodeWithTag("rec_interrupted_line").fetchSemanticsNode()
        assertEquals(
            androidx.compose.ui.semantics.LiveRegionMode.Polite,
            line.config[SemanticsProperties.LiveRegion]
        )

        for (tag in listOf("rec_interrupted_play", "rec_interrupted_discard")) {
            rule.onNodeWithTag(tag).performScrollTo()
            val node = rule.onNodeWithTag(tag).fetchSemanticsNode()
            val min = with(rule.density) { 48.dp.toPx() }
            assertTrue(
                "$tag مساحة لمسه ${node.touchBoundsInRoot.height}px أقل من ٤٨dp ($min px)",
                node.touchBoundsInRoot.height >= min
            )
        }
    }

    /**
     * مساحة اللمس الحقيقية للعنصر ٥٦dp على الأقل، مقاسة من `touchBoundsInRoot` — الحدود اللي النظام
     * بيستخدمها للمس، مش حدود شجرة الدلالات.
     * The element's real touch area is at least 56dp, measured from `touchBoundsInRoot` — the bounds
     * the system uses for touch, not the semantics tree's bounds.
     */
    private fun assertTouchAtLeast(tag: String, minDp: Int = 56) {
        rule.onNodeWithTag(tag).performScrollTo()
        val node = rule.onNodeWithTag(tag).fetchSemanticsNode()
        val min = with(rule.density) { minDp.dp.toPx() }
        assertTrue(
            "$tag مساحة لمسه ${node.touchBoundsInRoot.height}px أقل من $minDp" + "dp ($min px)",
            node.touchBoundsInRoot.height >= min
        )
    }

    /**
     * الاختيار في التمارين زرار راديو: الدور مقروء، والحالة «مختار» متعرّفة، والوصف بيقول إنه
     * اختاره، فالطالب الكفيف بيعرف إجابته من غير اللون.
     * A choice in the exercises is a radio button: its role is read, its "selected" state is exposed,
     * and its description says it was chosen, so a blind student knows their answer without colour.
     */
    @Test fun theLessonChoiceIsARadioButtonThatSaysItIsChosen() {
        openLessonExam()
        val chosen = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "exam_o_0_0" }
        val other = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "exam_o_0_1" }
        org.junit.Assert.assertEquals(Role.RadioButton, chosen.config.getOrNull(SemanticsProperties.Role))
        org.junit.Assert.assertEquals(Role.RadioButton, other.config.getOrNull(SemanticsProperties.Role))
        org.junit.Assert.assertEquals(true, chosen.config.getOrNull(SemanticsProperties.Selected))
        org.junit.Assert.assertEquals(false, other.config.getOrNull(SemanticsProperties.Selected))
        assertTrue("المختار مش بيقول إنه مختار: " + chosen.words(), chosen.words().contains("اخترت"))
    }

    @Test fun theLessonSummarySheetIsNamedAndItsControlsSpeak() {
        // الورقة نافذة تانية ليها جذرها، فبتتقري من كل الجذور.
        // The sheet is its own window with its own root, so it is read from every root.
        val state = lessonReading().copy(summaryEditing = true)
        rule.setContent { MaatTheme { LessonScreen(state, lessonActions()) } }
        val tags = everyNode().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag)?.toString() }
        assertTrue("عنوان الورقة مش موجود / the sheet heading is missing", tags.contains("summary_sheet_heading"))
        assertTrue("مربع الكتابة مش موجود / the editor is missing", tags.contains("summary_editor"))
        val save = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "summary_save" }
        assertTrue("زرار الحفظ من غير كلمة / the save button has no words", save.words().isNotBlank())
        val heading = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "summary_sheet_heading" }
        assertTrue("عنوان الورقة مش عنوان / the sheet heading is not a heading", heading.config.contains(SemanticsProperties.Heading))
    }

    @Test fun theLessonExerciseTileOpensTheExamAndSaysSo() {
        openLessonReading()
        val tile = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "open_exercises" }
        assertTrue("زرار التمارين مش بيقول بيفتح إيه: " + tile.words(), tile.words().isNotBlank())
        rule.onNodeWithTag("open_exercises").performScrollTo().performClick()
        org.junit.Assert.assertEquals(listOf("exercises"), lessonAsked)
    }

    // ---------------------------------------------------------------- المحامي / the lawyer

    /** شاشة الموكلين بحالتها: موكلين بس، عشان الصفوف تتقرا زي ما الشاشة بتقراها. */
    /** The clients screen with its state: two clients, so the rows are read as the screen reads them. */
    private fun lawyerState() = com.maat.legal.ui.LawyerViewModel.UiState(
        clients = listOf(
            com.maat.legal.lawyer.ClientRow("c1", "أحمد محمود", "482913ام", "", 2, 0L),
            com.maat.legal.lawyer.ClientRow("c2", "منى حسن", "174522مح", "", 0, 0L)
        ),
        loading = false
    )

    /**
     * عنصر في شاشة الموكلين: لو مش متحسب لأنه تحت الشاشة في LazyColumn، بننسكرول له الأول.
     *
     * A node on the clients screen: if it is not composed because it sits below the fold in the
     * LazyColumn, we scroll to it first.
     */
    private fun lawyerNode(tag: String): SemanticsNode {
        everyNode().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }?.let { return it }
        rule.onNodeWithTag("lawyer_list").performScrollToNode(androidx.compose.ui.test.hasTestTag(tag))
        return everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    }

    private fun openLawyer() {
        rule.setContent {
            MaatTheme {
                com.maat.legal.ui.compose.LawyerScreen(
                    state = lawyerState(),
                    onQueryChange = {},
                    onAddClient = { _, _, _ -> },
                    onOpenClient = {}
                )
            }
        }
    }

    /**
     * ذيل الأرشيف، حالة «فيه المزيد»: الزرار ظاهر ومقروء كزر وبقول بيعمل إيه، وسطر الحد مش موجود،
     * وسطر الصفحة اللي وصلت بيتنطق لوحده.
     *
     * The archive tail, the "there is more" state: the button is there and read as a button saying what
     * it does, the bound line is not there, and the line for the page that landed is announced.
     */
    @Test fun theArchiveMoreStateReadsAsAButtonAndAnnouncesThePage() {
        rule.setContent {
            MaatTheme {
                com.maat.legal.ui.compose.LawyerScreen(
                    state = lawyerState().copy(hasMore = true, addedCount = 50, totalCount = 100),
                    onQueryChange = {},
                    onAddClient = { _, _, _ -> },
                    onOpenClient = {},
                    onLoadMore = {}
                )
            }
        }

        val more = lawyerNode("lawyer_load_more")
        assertTrue("زرار التحميل مش بيقول بيعمل إيه: " + more.words(), more.words().isNotBlank())
        assertEquals(
            "زرار التحميل مش مقروء كزر / the load-more control is not read as a button",
            Role.Button,
            more.config.getOrNull(SemanticsProperties.Role)
        )
        assertTrue(
            "سطر آخر الأرشيف ظاهر وهو لسه فيه مزيد / the end line shows while there is still more",
            everyNode().none { it.config.getOrNull(SemanticsProperties.TestTag) == "lawyer_archive_done" }
        )

        val added = lawyerNode("lawyer_more_added")
        assertTrue("سطر الصفحة مش بيقول اللي اتضاف: " + added.words(), added.words().contains("٥٠"))
        assertEquals(
            "سطر الصفحة مش بيتنطق لوحده / the page line is not a polite live region",
            LiveRegionMode.Polite,
            added.config.getOrNull(SemanticsProperties.LiveRegion)
        )
    }

    /**
     * ذيل الأرشيف، حالة «خلص الأرشيف»: الزرار مش موجود، وسطر النهاية ظاهر ومقروء وبيقول الإجمالي
     * وبيتنطق لوحده.
     *
     * The archive tail, the "archive ended" state: the button is gone, and the end line is there,
     * readable, says the total, and is announced on its own.
     */
    @Test fun theArchiveEndStateSaysTheTotalAndTheButtonIsGone() {
        rule.setContent {
            MaatTheme {
                com.maat.legal.ui.compose.LawyerScreen(
                    state = lawyerState().copy(hasMore = false, paged = true, addedCount = 50, totalCount = 52),
                    onQueryChange = {},
                    onAddClient = { _, _, _ -> },
                    onOpenClient = {},
                    onLoadMore = {}
                )
            }
        }

        assertTrue(
            "الزرار لسه ظاهر بعد آخر الأرشيف / the button is still there after the last page",
            everyNode().none { it.config.getOrNull(SemanticsProperties.TestTag) == "lawyer_load_more" }
        )
        val done = lawyerNode("lawyer_archive_done")
        assertTrue("سطر النهاية مش مقروء: " + done.words(), done.words().isNotBlank())
        assertEquals(
            "سطر النهاية مش بيقول الإجمالي / the end line does not say the total",
            true,
            done.words().contains("٢")
        )
        assertEquals(
            "سطر النهاية مش بيتنطق لوحده / the end line is not a polite live region",
            LiveRegionMode.Polite,
            done.config.getOrNull(SemanticsProperties.LiveRegion)
        )
    }

    private fun openClientFile() {
        rule.setContent {
            MaatTheme {
                com.maat.legal.ui.compose.ClientFileScreen(
                    state = com.maat.legal.ui.ClientFileViewModel.UiState(
                        client = com.maat.legal.lawyer.ClientFile("c1", "أحمد محمود", "482913ام", "", "نوتة", 0L),
                        cases = listOf(
                            com.maat.legal.lawyer.CaseRow(
                                "k1", "c1", "نزاع ملكية", "مدني", "محكمة الجيزة", "١٢٣", 0L
                            )
                        ),
                        note = "نوتة",
                        loading = false
                    ),
                    onNoteChange = {},
                    onAddCase = { _, _, _, _ -> },
                    onOpenCase = {}
                )
            }
        }
    }

    private fun openCase() {
        rule.setContent {
            MaatTheme {
                com.maat.legal.ui.compose.CaseScreen(
                    state = com.maat.legal.ui.CaseViewModel.UiState(
                        caseId = "k1",
                        title = "نزاع ملكية",
                        caseType = "مدني",
                        court = "محكمة الجيزة",
                        number = "١٢٣",
                        description = "شرح القضية",
                        note = "ملاحظة",
                        loading = false
                    ),
                    onTitleChange = {},
                    onCaseTypeChange = {},
                    onCourtChange = {},
                    onNumberChange = {},
                    onDescriptionChange = {},
                    onNoteChange = {}
                )
            }
        }
    }

    // كل تست بيدخل الشاشة مرة واحدة بس: setContent مابيتنداش مرتين في التست الواحد، فالشاشات
    // التلاتة ليهم تلات تستات.
    // Every test enters its screen once only: setContent cannot be called twice in one test, so the
    // three screens have three tests.

    @Test fun everyPressableOnTheClientsScreenSaysWhatItDoes() {
        openLawyer()
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
    }

    @Test fun everyPressableOnTheClientFileSaysWhatItDoes() {
        openClientFile()
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
    }

    @Test fun everyPressableOnTheCaseScreenSaysWhatItDoes() {
        openCase()
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
    }

    @Test fun theLawyerScreensCarryTheirSectionTitlesAsHeadings() {
        openClientFile()
        val headings = everyNode().filter { it.config.contains(SemanticsProperties.Heading) }
        // اسم الموكل فوق، وعنوانين أقسام: نوتة الموكل وقضاياه وقضية جديدة.
        // The client's name on top and the section titles: the note, the cases, a new case.
        assertTrue("عدد العناوين في ملف الموكل / heading count: ${headings.size}", headings.size >= 3)
        assertTrue("عنوان من غير كلمة / a heading with no words", headings.all { it.words().isNotBlank() })
    }

    @Test fun theClientRowSaysTheNameTheCodeAndThatItOpens() {
        openLawyer()
        val row = lawyerNode("lawyer_client_c1")
        // الجملة بتتبني من الموارد بنفس اللي الشاشة بتعمله، فاللغة اللي الشاشة شغالة بيها هي اللي
        // التست بيقارن بيها، مش نص عربي مكتوب في التست.
        // The sentence is built from the resources the same way the screen builds it, so the test
        // compares in the language the screen runs in, not against Arabic text written in the test.
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val cases = ctx.getString(R.string.lawyer_case_count, 2.toArabicDigits())
        val expected = ctx.getString(R.string.lawyer_client_row, "أحمد محمود", "482913ام", cases)
        assertEquals("الصف مش بيقول الاسم والكود وإنه بيفتح / the row does not say the name, the code and that it opens: " + row.words(), expected, row.words())
    }

    // ---------------------------------------------------------------- الجلسات / the sessions

    /** جدول الجلسات بحالته: جلسة جاية وجلسة فاتت، عشان الصفوف تتقرا زي ما الشاشة بتقراها. */
    /** The session table with its state: a coming session and a past one, so rows read as the screen reads them. */
    private fun sessionsState(): com.maat.legal.ui.SessionViewModel.UiState =
        com.maat.legal.ui.SessionViewModel.UiState(
            rows = listOf(
                com.maat.legal.lawyer.sessions.SessionRow(
                    com.maat.legal.lawyer.sessions.Session(
                        "s1", "", "أحمد محمود", "محكمة الجيزة", "2026-05-02", "10:00", "", 60, 0L
                    ),
                    false
                ),
                com.maat.legal.lawyer.sessions.SessionRow(
                    com.maat.legal.lawyer.sessions.Session(
                        "s2", "", "منى حسن", "محكمة القاهرة", "2026-01-02", "09:00", "", 0, 0L
                    ),
                    true
                )
            ),
            form = com.maat.legal.lawyer.sessions.SessionDraft(
                court = "محكمة الجيزة",
                day = "2026-05-02",
                time = "10:00"
            ),
            loading = false
        )

    private fun openSessions() {
        rule.setContent {
            MaatTheme {
                com.maat.legal.ui.compose.SessionScreen(
                    state = sessionsState(),
                    actions = object : com.maat.legal.ui.compose.SessionActions {
                        override fun onFormChange(form: com.maat.legal.lawyer.sessions.SessionDraft) {}
                        override fun onSave() {}
                        override fun onCancelEdit() {}
                        override fun onOpen(id: String) {}
                        override fun onAskDelete(id: String) {}
                        override fun onConfirmDelete() {}
                        override fun onCancelDelete() {}
                    },
                    clientActions = object : com.maat.legal.ui.compose.SessionClientActions {
                        override fun onClientQueryChange(text: String) {}
                        override fun onPickClient(id: String) {}
                        override fun onClearClient() {}
                        override fun onCreateClient() {}
                    }
                )
            }
        }
    }

    @Test fun everyPressableOnTheSessionScreenSaysWhatItDoes() {
        openSessions()
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
    }

    @Test fun theSessionScreenCarriesItsSectionTitlesAsHeadings() {
        openSessions()
        val headings = everyNode().filter { it.config.contains(SemanticsProperties.Heading) }
        // ثلاثة عناوين: جلسة جديدة، والتنبيه، والجلسات.
        // Three headings: a new session, the reminder, and the sessions.
        assertTrue("عدد العناوين في جدول الجلسات / heading count: ${headings.size}", headings.size >= 3)
        assertTrue("عنوان من غير كلمة / a heading with no words", headings.all { it.words().isNotBlank() })
    }

    /** جلسة مربوطة بملف موكل: الاسم من الملف، ومفيش خانة تكتب اسم تاني. */
    /** A session linked to a client file: the name comes from the file, with no field to type another. */
    private fun openLinkedSession(state: com.maat.legal.ui.SessionViewModel.UiState) {
        rule.setContent {
            MaatTheme {
                com.maat.legal.ui.compose.SessionScreen(
                    state = state,
                    actions = object : com.maat.legal.ui.compose.SessionActions {
                        override fun onFormChange(form: com.maat.legal.lawyer.sessions.SessionDraft) {}
                        override fun onSave() {}
                        override fun onCancelEdit() {}
                        override fun onOpen(id: String) {}
                        override fun onAskDelete(id: String) {}
                        override fun onConfirmDelete() {}
                        override fun onCancelDelete() {}
                    },
                    clientActions = object : com.maat.legal.ui.compose.SessionClientActions {
                        override fun onClientQueryChange(text: String) {}
                        override fun onPickClient(id: String) {}
                        override fun onClearClient() {}
                        override fun onCreateClient() {}
                    }
                )
            }
        }
    }

    @Test fun aLinkedSessionHasNoFieldToTypeAnotherName() {
        val base = sessionsState()
        openLinkedSession(
            base.copy(
                selectedClient = com.maat.legal.lawyer.ClientRow(
                    "c1", "أحمد محمود", "482913ام", "", 0, 0L
                ),
                form = base.form.copy(clientId = "c1", clientName = "أحمد محمود")
            )
        )
        rule.onNodeWithTag("session_client").assertDoesNotExist()
        rule.onNodeWithTag("session_client_name_locked").assertExists()
    }

    @Test fun theNameWaitsForTheClientFileToArrive() {
        openLinkedSession(sessionsState().copy(clientLoading = true))
        rule.onNodeWithTag("session_client").assertDoesNotExist()
        rule.onNodeWithTag("session_client_name_locked").assertExists()
    }

    @Test fun theSaveButtonIsOffWhileTheSaveIsRunning() {
        openLinkedSession(sessionsState().copy(saving = true))
        rule.onNodeWithTag("session_save").assertIsNotEnabled()
    }

    @Test fun theSessionMessageIsAnnouncedWhenItChanges() {
        openLinkedSession(sessionsState().copy(notice = R.string.session_saved))
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val expected = ctx.getString(R.string.session_saved)
        val announced = liveRegionTexts()
        assertTrue("رسالة الحفظ مش بتتنطق / the saved message is not announced: $announced", announced.any { it == expected })
    }

    @Test fun theSessionErrorIsAnnouncedWhenItChanges() {
        openLinkedSession(sessionsState().copy(error = R.string.session_client_missing))
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val expected = ctx.getString(R.string.session_client_missing)
        val announced = liveRegionTexts()
        assertTrue("رسالة الخطأ مش بتتنطق / the error is not announced: $announced", announced.any { it == expected })
    }

    @Test fun anEmptyClientBoxSaysWhatItWants() {
        openLinkedSession(sessionsState())
        rule.onNodeWithTag("session_client_hint").assertExists()
    }

    @Test fun thePastSessionRowSaysItPassedInWords() {
        openSessions()
        val row = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "session_s2" }
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val whenLine = com.maat.legal.lawyer.sessions.SessionText.dayLine("2026-01-02") + "، " +
            com.maat.legal.lawyer.sessions.SessionText.timeLine("09:00")
        val head = ctx.getString(R.string.session_past) + " · " + whenLine
        val expected = ctx.getString(R.string.session_row, head, "محكمة القاهرة", "منى حسن")
        assertEquals(
            "صف الجلسة اللي فاتت مش بيقول إنها فاتت / the past row does not say it passed: " + row.words(),
            expected,
            row.words()
        )
    }

    // ---------------------------------------------------------------- الحاسبة / the calculator

    /** شاشة الحاسبة بحالتها: إجراء مختار، ونتيجة فيها تنبيه، وقائمة عطلات. */
    /** The calculator with its state: a chosen procedure, a result with a warning, and a holiday list. */
    private fun openDeadline() {
        val procedure = com.maat.legal.lawyer.deadlines.Procedure(
            id = "D01",
            title = "الاستئناف في المواد المدنية",
            kind = com.maat.legal.lawyer.deadlines.ProcedureKind.PERIOD,
            days = 40,
            start = "تاريخ صدور الحكم",
            rule = "الميعاد أربعون يومًا ما لم ينص القانون على غير ذلك",
            article = "م 227/1",
            year = "1968",
            source = "نسخة مركز معلومات النقض",
            sourceShort = "قانون المرافعات المدنية والتجارية",
            sourceUrl = "",
            review = false
        )
        val state = com.maat.legal.ui.DeadlineViewModel.UiState(
            listed = listOf(procedure),
            reference = emptyList(),
            selectedId = procedure.id,
            startText = "2026-03-01",
            holidaysCount = 21,
            result = com.maat.legal.lawyer.deadlines.DeadlineResult(
                lastDay = com.maat.legal.lawyer.deadlines.CivilDates.epochDay(2026, 4, 10),
                periodEnd = com.maat.legal.lawyer.deadlines.CivilDates.epochDay(2026, 4, 10),
                distanceDays = 0,
                review = listOf(com.maat.legal.lawyer.deadlines.ReviewReason.WEEKEND_CHECK)
            ),
            resultFor = procedure,
            loading = false
        )
        rule.setContent {
            MaatTheme {
                com.maat.legal.ui.compose.DeadlineScreen(
                    state = state,
                    actions = object : com.maat.legal.ui.compose.DeadlineActions {
                        override fun onSelect(id: String) {}
                        override fun onStartChange(text: String) {}
                        override fun onDistanceChange(text: String) {}
                        override fun onResidenceChange(residence: com.maat.legal.lawyer.deadlines.Residence) {}
                        override fun onImportBundledHolidays() {}
                        override fun onImportHolidays() {}
                        override fun onClearHolidays() {}
                        override fun onOpenSource(url: String) {}
                    }
                )
            }
        }
    }

    @Test fun everyPressableOnTheDeadlineScreenSaysWhatItDoes() {
        openDeadline()
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
    }

    @Test fun theDeadlineScreenCarriesItsSectionTitlesAsHeadings() {
        openDeadline()
        val headings = everyNode().filter { it.config.contains(SemanticsProperties.Heading) }
        // الإجراء، والتاريخ، والنتيجة، ويحتاج مراجعة، والنص القانوني، والعطلات، وقواعد الحساب.
        // The procedure, the date, the result, the review, the article, the holidays, the rules.
        assertTrue("عدد العناوين / heading count: ${headings.size}", headings.size >= 6)
        assertTrue("عنوان من غير كلمة / a heading with no words", headings.all { it.words().isNotBlank() })
    }

    @Test fun theDeadlineTogglesSayTheirStateAsCheckboxes() {
        openDeadline()
        for (tag in listOf("deadline_abroad", "deadline_border")) {
            val node = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
            org.junit.Assert.assertEquals(
                tag + " مش زر اختيار / " + tag + " is not a checkbox",
                Role.Checkbox,
                node.config.getOrNull(SemanticsProperties.Role)
            )
            org.junit.Assert.assertEquals(
                tag + " مش بيقول حالته / " + tag + " does not say its state",
                androidx.compose.ui.state.ToggleableState.Off,
                node.config.getOrNull(SemanticsProperties.ToggleableState)
            )
            assertTrue(tag + " من غير اسم / " + tag + " has no name: " + node.words(), node.words().isNotBlank())
        }
    }

    @Test fun theLawyerButtonsSayTheyAreButtons() {
        openLawyer()
        for (tag in listOf("lawyer_add", "lawyer_client_c1")) {
            val node = lawyerNode(tag)
            org.junit.Assert.assertEquals(
                tag + " مش بيقول إنه زر / " + tag + " does not say it is a button",
                Role.Button,
                node.config.getOrNull(SemanticsProperties.Role)
            )
        }
    }

    // ---------------------------------------------------------------- حاسبة الرسوم / the fees calculator

    /** شاشة الرسوم بحالتها: بند نسبة مختار، وقيمة دعوى، ونتيجة فيها حد أقصى، وبند مراجعة في القايمة. */
    /** The fees screen with its state: a rate chosen, a claim value, a capped result, and a review row. */
    private fun openFees() {
        val percent = com.maat.legal.lawyer.fees.FeeItem(
            id = "F01",
            title = "رسم الدعوى معلومة القيمة",
            kind = com.maat.legal.lawyer.fees.FeeKind.PERCENT,
            amountText = "نسبة على فئات",
            minText = "لا حد أدنى خاص",
            maxText = "",
            min = null,
            max = null,
            amount = null,
            perExtra = null,
            variants = emptyList(),
            article = "م 1/1",
            year = "1944",
            source = "نص القانون",
            sourceShort = "قانون 90 لسنة 1944",
            sourceUrl = "https://example.com/law",
            review = false
        )
        val review = com.maat.legal.lawyer.fees.FeeItem(
            id = "F12",
            title = "رسم طلب الرد",
            kind = com.maat.legal.lawyer.fees.FeeKind.FIXED,
            amountText = "200 ج",
            minText = "200",
            maxText = "200",
            min = 200.0,
            max = 200.0,
            amount = 200.0,
            perExtra = null,
            variants = emptyList(),
            article = "م 4",
            year = "1999",
            source = "نص القانون",
            sourceShort = "قانون 90 لسنة 1944",
            sourceUrl = "",
            review = true
        )
        val state = com.maat.legal.ui.FeeViewModel.UiState(
            items = listOf(percent, review),
            reference = emptyList(),
            selectedId = percent.id,
            valueText = "٢٥٠٠٠",
            outcome = com.maat.legal.lawyer.fees.FeeOutcome.Percent(
                com.maat.legal.lawyer.fees.PercentFee(
                    fee = 1000.0,
                    raw = 1187.5,
                    cap = 1000.0,
                    capArticle = "م 9",
                    capApplied = true,
                    floorApplied = false,
                    steps = listOf(
                        com.maat.legal.lawyer.fees.BracketStep(0.0, 250.0, 2, 5.0),
                        com.maat.legal.lawyer.fees.BracketStep(250.0, 2000.0, 3, 52.5)
                    )
                )
            ),
            outcomeFor = percent,
            loading = false
        )
        rule.setContent {
            MaatTheme {
                com.maat.legal.ui.compose.FeeScreen(
                    state = state,
                    actions = object : com.maat.legal.ui.compose.FeeActions {
                        override fun onSelect(id: String) {}
                        override fun onValueChange(text: String) {}
                        override fun onOpenSource(url: String) {}
                    }
                )
            }
        }
    }

    @Test fun everyPressableOnTheFeesScreenSaysWhatItDoes() {
        openFees()
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
    }

    @Test fun theFeesScreenCarriesItsSectionTitlesAsHeadings() {
        openFees()
        val headings = everyNode().filter { it.config.contains(SemanticsProperties.Heading) }
        // القيمة، ونوع الرسم، والنتيجة، وعن الحاسبة. / The value, the type, the result and the about line.
        assertTrue("عدد العناوين / heading count: ${headings.size}", headings.size >= 4)
        assertTrue("عنوان من غير كلمة / a heading with no words", headings.all { it.words().isNotBlank() })
    }

    @Test fun theFeesResultIsALiveRegionThatSaysTheAmount() {
        openFees()
        val result = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "fees_result" }
        assertEquals(
            "النتيجة مش live region / the result is not a live region",
            LiveRegionMode.Polite,
            result.config.getOrNull(SemanticsProperties.LiveRegion)
        )
        assertTrue("النتيجة من غير كلام / the result says nothing: " + result.words(), result.words().contains("١٠٠٠"))
    }

    @Test fun theFeesAboutLineIsOnTheScreen() {
        openFees()
        val about = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "fees_about" }
        assertTrue("سطر عن الحاسبة مش مقروء / the about line is not readable: " + about.words(), about.words().isNotBlank())
    }

    // ---------------------------------------------------------------- المسجل / the recorder

    /** حالة شاشة التسجيل زي ما النشاط بيجهّزها، من غير أي ملف ولا حساب.
     *  The recorder screen's state as the activity builds it, with no file and no account. */
    private fun recorderState(): RecorderUiState = RecorderUiState(
        retentionLine = "التسجيلات بتتمسح بعد ثلاثين يومًا.",
        savedHeading = "التسجيلات المحفوظة",
        interruptedTitle = "تسجيل اتقطع",
        interruptedPlayLabel = "تشغيل",
        interruptedDiscardLabel = "مسحه",
        noneLine = "مفيش تسجيلات محفوظة.",
        startLabel = "ابدأ التسجيل",
        pauseLabel = "وقف مؤقت",
        resumeLabel = "كمّل",
        finishLabel = "خلص التسجيل"
    )

    private fun recorderActions(onDownload: () -> Unit = {}): RecorderActions = object : RecorderActions {
        override fun onPlayInterrupted() {}
        override fun onDiscardInterrupted() {}
        override fun onStart() {}
        override fun onPause() {}
        override fun onResume() {}
        override fun onFinish() {}
        override fun onPlay(index: Int) {}
        override fun onClean(index: Int) {}
        override fun onUndo(index: Int) {}
        override fun onPublish(index: Int) {}
        override fun onDelete(index: Int) {}
        override fun onDownloadModel() = onDownload()
    }

    /**
     * ملف تنقية الصوت بيتعرض بزر وحجمه مكتوب، ومفيش تنزيل بيحصل لوحده: الضغط هو اللي بيبدأه.
     * The denoise file is offered as a button with its size written next to it, and nothing downloads
     * on its own: the press is what starts it.
     */
    @Test fun theRecorderOffersTheDenoiseFileAsASizedButtonAndNothingDownloadsByItself() {
        var pressed = 0
        val state = recorderState().apply {
            modelOfferLine = "لتفعيل تنقية الصوت، نزّل ملف حجمه حوالي ١٠٫٦ ميجابايت. " +
                "التنزيل بيشتغل على أي شبكة، والتسجيل شغال عادي من غير الملف."
            modelDownloadLabel = "تنزيل ملف تنقية الصوت"
        }
        rule.setContent { MaatTheme { RecorderScreen(state, recorderActions { pressed++ }) } }

        // الحجم مكتوب في السطر اللي جنب الزر، مش مستخبي في حوار.
        // The size is written in the line beside the button, not hidden in a dialog.
        val offer = rule.onNodeWithTag("rec_model_offer").fetchSemanticsNode()
        assertTrue("السطر مش بيقول الحجم: " + offer.words(), offer.words().contains("ميجابايت"))

        val button = rule.onNodeWithTag("rec_model_download").fetchSemanticsNode()
        org.junit.Assert.assertEquals(Role.Button, button.config.getOrNull(SemanticsProperties.Role))
        assertTrue("الزر من غير كلمة / the button has no words", button.words().isNotBlank())
        // اسمه مختلف عن زر التسجيل، فقارئ الشاشة مابيلخبطش بينهم.
        // Its name differs from the start button's, so the reader cannot confuse them.
        assertFalse(
            "اسم زر التنزيل زي اسم زر التسجيل: " + button.words(),
            button.words() == state.startLabel
        )

        org.junit.Assert.assertEquals("في تنزيل حصل قبل ما المستخدم يضغط", 0, pressed)
        assertTouchAtLeast("rec_model_download")
        rule.onNodeWithTag("rec_model_download").performScrollTo().performClick()
        org.junit.Assert.assertEquals("الضغط مابيدأش التنزيل", 1, pressed)
    }

    /**
     * الإعلان بيتقري مرة واحدة، والنسبة بتتكتب في سطر ساكت: قارئ الشاشة مايتكلمش مع كل واحد في
     * المية، والتسجيل مايتقطعش.
     * The announcement is said once, and the percentage sits on a quiet line: the reader does not
     * speak on every percent, and a recording is not cut.
     */
    @Test fun theDownloadIsAnnouncedOnceAndThePercentageStaysQuiet() {
        val state = recorderState().apply {
            modelLine = "بنزّل ملف تنقية الصوت، حوالي ١٠٫٦ ميجابايت. التسجيل شغال عادي."
            modelProgressLine = "بنزّل ملف تنقية الصوت على الجهاز: ٤٢٪."
        }
        rule.setContent { MaatTheme { RecorderScreen(state, recorderActions()) } }

        val said = rule.onNodeWithTag("rec_model").fetchSemanticsNode()
        assertTrue(
            "الإعلان مش بيتقري لوحده / the announcement is not a live region",
            said.config.contains(SemanticsProperties.LiveRegion)
        )
        val progress = rule.onNodeWithTag("rec_model_progress").fetchSemanticsNode()
        assertFalse(
            "النسبة بتعلن نفسها مع كل في المية / the percentage announces itself on every percent",
            progress.config.contains(SemanticsProperties.LiveRegion)
        )
        // سطر الإعلان مابيكتبش في سطر الحالة: حالة التسجيل تفضل ظاهرة مهما حصل في التنزيل.
        // The announcement never writes to the state line: the recording state stays visible whatever
        // the download does.
        val status = rule.onNodeWithTag("rec_status").fetchSemanticsNode()
        assertFalse(
            "سطر الحالة اتكتب فيه خبر التنزيل / the state line carries the download news",
            status.words().contains("ميجابايت")
        )
    }

    // ---------------------------------------------------------------- المشغل / the player

    private var playerAsked = mutableListOf<String>()

    private fun playerActions() = object : PlayerActions {
        override fun onBack10() { playerAsked.add("back") }
        override fun onPlay() { playerAsked.add("play") }
        override fun onForward10() { playerAsked.add("forward") }
        override fun onSpeed() { playerAsked.add("speed") }
    }

    private fun playerState() = PlayerUiState(
        title = "محاضرة ١: مصادر الالتزام",
        durationLine = "١٣ دقيقة",
        status = "جاري التشغيل",
        positionShown = "٠٢:١٥ / ١٣:٠٠",
        positionSpoken = "اتقال ٢ دقيقة و١٥ ثانية من ١٣ دقيقة",
        playLabel = "إيقاف",
        playSpoken = "إيقاف المحاضرة",
        backLabel = "١٠ ثواني",
        backSpoken = "رجوع ١٠ ثواني",
        forwardLabel = "١٠ ثواني",
        forwardSpoken = "تقديم ١٠ ثواني",
        speedLabel = "السرعة: ١ مرة",
        progress = 0.17f
    )

    private fun openPlayer() {
        playerAsked = mutableListOf()
        rule.setContent { MaatTheme { LecturePlayerScreen(playerState(), playerActions()) } }
    }

    @Test fun everyPressableOnThePlayerSaysWhatItDoes() {
        openPlayer()
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط من غير كلمة: " + silent.joinToString { it.words() + " @" + it.boundsInRoot },
            silent.isEmpty()
        )
        assertTrue("المشغل مافيهوش زراير خالص", pressable().isNotEmpty())
    }

    @Test fun thePlayerTitleIsAHeading() {
        openPlayer()
        val heading = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "player_heading" }
        assertTrue("اسم المحاضرة مش عنوان", heading.config.contains(SemanticsProperties.Heading))
        assertTrue("اسم المحاضرة فاضي", heading.words().isNotBlank())
    }

    @Test fun thePlayerPositionIsSaidInWordsNotJustDigits() {
        openPlayer()
        val position = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "player_position" }
        val spoken = position.words()
        assertTrue("الموضع مش بيتقال بالكلام: " + spoken, spoken == "اتقال ٢ دقيقة و١٥ ثانية من ١٣ دقيقة")
        // اللي بيتقال فيه حروف، مش أرقام لوحدها.
        // What is said has letters in it, not digits on their own.
        assertTrue("الموضع المسموع أرقام لوحدها", spoken.any { it.isLetter() })
    }

    @Test fun thePlayerSaysWhenItsStateChanges() {
        openPlayer()
        val status = everyNode().first { it.config.getOrNull(SemanticsProperties.TestTag) == "player_status" }
        assertTrue("حالة المشغل مش بتتعلن", status.config.contains(SemanticsProperties.LiveRegion))
        assertTrue("حالة المشغل فاضية", status.words().isNotBlank())
    }

    @Test fun thePlayerControlsKeepTheirTouchTargets() {
        openPlayer()
        // الرجوع والتقديم ٥٨، والتشغيل ٧٦، وحباية السرعة ٤٨ على الأقل.
        // Back and forward are 58, play is 76, and the speed pill is at least 48.
        assertTouchAtLeast("player_back10")
        assertTouchAtLeast("player_forward10")
        assertTouchAtLeast("player_play")
        assertTouchAtLeast("player_speed", minDp = 48)
    }

    @Test fun thePlayerRunsBackOnTheLeftAndForwardOnTheRight() {
        openPlayer()
        val back = rule.onNodeWithTag("player_back10").fetchSemanticsNode().boundsInRoot.left
        val play = rule.onNodeWithTag("player_play").fetchSemanticsNode().boundsInRoot.left
        val forward = rule.onNodeWithTag("player_forward10").fetchSemanticsNode().boundsInRoot.left
        assertTrue("الرجوع مش على الشمال (back=" + back + ", play=" + play + ")", back < play)
        assertTrue("التقديم مش على اليمين (play=" + play + ", forward=" + forward + ")", play < forward)
    }

    @Test fun thePlayerButtonsDoWhatTheyAreNamed() {
        openPlayer()
        rule.onNodeWithTag("player_back10").performScrollTo().performClick()
        rule.onNodeWithTag("player_play").performScrollTo().performClick()
        rule.onNodeWithTag("player_forward10").performScrollTo().performClick()
        rule.onNodeWithTag("player_speed").performScrollTo().performClick()
        org.junit.Assert.assertEquals(listOf("back", "play", "forward", "speed"), playerAsked)
    }

    // ---------------------------------------------------------------- تغطية الشاشات / screen coverage

    /**
     * الشاشات اللي لسه بره البوابة، وسبب كل واحدة. القايمة بتتصفّر: التست بيفشل لو شاشة فيها بقت
     * مغطاة، وبيفشل لو فيها اسم مش موجود في الشجرة أصلًا.
     *
     * The screens still outside the gate, with a reason each. The list empties out: the test fails when
     * a listed screen becomes covered, and fails when a name in it is not in the tree at all.
     */
    // ---------------------------------------------------------------- القانون الأجنبي / foreign law

    /** شاشة القسم زي ما بترسم: تنبيه النصوص الإنجليزية، وتحته الولايات المتحدة. */
    /** The section screen as it draws: the English-text notice, with the United States under it. */
    private fun openForeignLawScreen() {
        val state = com.maat.legal.ui.compose.ForeignLawUiState(
            intro = "نصوص دستور الولايات المتحدة ودساتير الخمسين ولاية، من المصادر الرسمية.",
            noticeTitle = "قبل ما تبدأ",
            notice = "النصوص كلها إنجليزي، والبحث فيها برقم المادة (زي Article 5) أو بالاسم الإنجليزي.",
            countriesTitle = "الدول",
            countryName = "الولايات المتحدة",
            countryDesc = "الدستور الفيدرالي وخمسون دستور ولاية",
            countryOpenDesc = "الولايات المتحدة. الدستور الفيدرالي وخمسون دستور ولاية. افتح"
        )
        rule.setContent {
            MaatTheme {
                com.maat.legal.ui.compose.ForeignLawScreen(
                    state,
                    object : com.maat.legal.ui.compose.ForeignLawActions {
                        override fun onOpenCountry() {}
                    }
                )
            }
        }
    }

    @Test fun everyPressableOnTheForeignLawScreenSaysWhatItDoes() {
        openForeignLawScreen()
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
        assertEquals(
            "كارت الدولة مش مقروء كزر / the country card is not read as a button",
            Role.Button,
            rule.onNodeWithTag("foreign_country_us").fetchSemanticsNode()
                .config.getOrNull(SemanticsProperties.Role)
        )
        assertTouchAtLeast("foreign_country_us", 48)
    }

    @Test fun theForeignLawNoticeIsAHeading() {
        openForeignLawScreen()
        val headings = everyNode().filter { it.config.contains(SemanticsProperties.Heading) }
        assertTrue("عدد العناوين / heading count: ${headings.size}", headings.size >= 2)
        assertTrue("عنوان من غير كلمة / a heading with no words", headings.all { it.words().isNotBlank() })
    }

    /** شاشة الدولة: فيدرالي مضمّن، وولاية مش متحمّلة، وولاية محفوظة. */
    /** The country screen: a bundled federal text, a state not downloaded, and a saved state. */
    private fun openUsConstitutionScreen() {
        val state = com.maat.legal.ui.compose.UsConstitutionUiState(
            intro = "الدستور الفيدرالي مضمّن في التطبيق، ودساتير الولايات بتتنزّل أول مرة.",
            noticeTitle = "قبل ما تبدأ",
            notice = "النصوص كلها إنجليزي، والبحث فيها برقم المادة أو بالاسم الإنجليزي.",
            federalTitle = "الدستور الفيدرالي",
            statesTitle = "دساتير الولايات"
        )
        state.rows = listOf(
            com.maat.legal.ui.compose.ConstitutionRow(
                code = "US",
                title = "The Constitution of the United States",
                amended = "",
                bytes = 51659,
                status = com.maat.legal.ui.compose.ConstitutionRowStatus.BUNDLED
            ),
            com.maat.legal.ui.compose.ConstitutionRow(
                code = "AL",
                title = "Alabama (AL)",
                amended = "",
                bytes = 801827,
                status = com.maat.legal.ui.compose.ConstitutionRowStatus.NOT_DOWNLOADED
            ),
            com.maat.legal.ui.compose.ConstitutionRow(
                code = "CA",
                title = "California (CA)",
                amended = "2022-11-08 — بيان المنشور الرسمي",
                bytes = 551164,
                status = com.maat.legal.ui.compose.ConstitutionRowStatus.READY
            )
        )
        rule.setContent {
            MaatTheme {
                com.maat.legal.ui.compose.UsConstitutionScreen(
                    state,
                    object : com.maat.legal.ui.compose.UsConstitutionActions {
                        override fun onRow(row: com.maat.legal.ui.compose.ConstitutionRow) {}
                    }
                )
            }
        }
    }

    @Test fun everyPressableOnTheUsConstitutionScreenSaysWhatItDoes() {
        openUsConstitutionScreen()
        // صف الولاية تحت الطية في القايمة (تحت التنبيه والدستور الفيدرالي)، فالقايمة بتتمرر له زي ما
        // المستخدم بيعمل قبل ما نتأكد إن اسمه ودوره بيتقالوا.
        // The state row sits below the fold in the list (under the notice and the federal text), so
        // the list scrolls to it the way a person would before its name and role are checked.
        rule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("foreign_row_AL"))
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
        assertEquals(
            "صف الدستور مش مقروء كزر / the constitution row is not read as a button",
            Role.Button,
            rule.onNodeWithTag("foreign_row_AL").fetchSemanticsNode()
                .config.getOrNull(SemanticsProperties.Role)
        )
        assertTouchAtLeastUnscrolled("foreign_row_AL", 48)
    }

    /** قارئ الدستور: تنبيه، وتاريخ آخر تعديل، ومصدر، وخانة بحث، ووحدات نص. */
    /** The reader: a notice, a last-amendment line, a source, a search box, and text units. */
    private fun openConstitutionReaderScreen() {
        val state = com.maat.legal.ui.compose.ConstitutionReaderUiState(
            noticeTitle = "قبل ما تبدأ",
            notice = "النصوص كلها إنجليزي، والبحث فيها برقم المادة أو بالاسم الإنجليزي.",
            searchHint = "ابحث برقم المادة أو بالاسم الإنجليزي",
            arabicHint = "البحث هنا في النصوص الإنجليزية بس.",
            emptyLine = "مفيش نتيجة مطابقة",
            sourceLabel = "المصدر الرسمي"
        )
        state.sourceUrl = "https://www.archives.gov/founding-docs/constitution-transcript"
        state.amendedLine = "آخر تعديل: غير مذكور في المصدر الرسمي"
        state.lines = listOf("We the People of the United States", "Article. I.", "Section. 1.")
        rule.setContent {
            MaatTheme {
                com.maat.legal.ui.compose.ConstitutionReaderScreen(
                    state,
                    object : com.maat.legal.ui.compose.ConstitutionReaderActions {
                        override fun onQueryChange(text: String) {}
                        override fun onOpenSource() {}
                    }
                )
            }
        }
    }

    @Test fun everyPressableOnTheConstitutionReaderSaysWhatItDoes() {
        openConstitutionReaderScreen()
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
        assertEquals(
            "رابط المصدر مش مقروء كزر / the source link is not read as a button",
            Role.Button,
            rule.onNodeWithTag("reader_source").fetchSemanticsNode()
                .config.getOrNull(SemanticsProperties.Role)
        )
        assertTouchAtLeast("reader_search", 48)
    }

    private val screensOutsideTheGate: Map<String, String> = mapOf(
        "AccessCodeScreen" to "شاشة كود الدخول: AccessCodeTest بيغطي المنطق، ومفيش فحص إتاحة ليها لسه.",
        "CallAddScreen" to "شاشة إضافة مكالمة: CallScreenTest موجود، ومفيش فحص إتاحة بالأسماء والأدوار.",
        "CallScreen" to "شاشة المكالمة: CallScreenTest موجود، ومفيش فحص إتاحة بالأسماء والأدوار.",
        "ContactsScreen" to "جهات الاتصال: ContactsScreenTest موجود، ومفيش فحص إتاحة بالأسماء والأدوار.",
        "CurriculumScreen" to "المنهج: بتترسم جوه LegalLanguageFragment جوه MainActivity، ومحتاجة فحص بالاسم.",
        "EditProfileScreen" to "تعديل الملف: EditProfileScreenTest بيقيس مساحة اللمس، بس مش فحص أسماء وأدوار شامل.",
        "FavoritesScreen" to "المفضلة: بتترسم جوه FavoritesFragment جوه MainActivity، ومحتاجة فحص بالاسم.",
        "NewAssignmentScreen" to "واجب جديد: AssignmentScreenTest موجود، ومفيش فحص إتاحة بالأسماء والأدوار.",
        "TeachersScreen" to "المعلمين: TeachersListTest موجود، ومفيش فحص إتاحة بالأسماء والأدوار."
    )

    /**
     * قايمة المكوّنات: كل كومبوزابل في الموديول ومش شاشة. دي مش قايمة استثناءات من الفحص، دي تصنيف:
     * أي كومبوزابل جديد لازم يتقرر فيه، إما شاشة (فبتدخل البوابة) أو مكوّن (سطر هنا). الاسم اللي
     * بيتشال وهو لسه موجود بيفشّل التست، واللي بيفضل ومابقاش موجود بيفشّله كمان.
     *
     * The components list: every composable in the module that is not a screen. This is not a list of
     * exceptions from the check, it is a classification: every new composable has to be decided, either
     * a screen (so the gate covers it) or a component (one line here). A name taken out while it still
     * exists fails the test, and so does a name left in that is gone.
     */
    private val screenParts: Set<String> = setOf(
        "Action", "ActionButton", "ActionRow", "ActionTile", "AdminTile",
        "AskButton", "BoxedRow", "BrowseGrid", "BrowseList", "BrowseRow",
        "CallButton", "CardButton", "CaseCards", "Choice", "ChoiceRow",
        "CircleControl", "Divider", "ExamDashes", "Field", "FontSizeSlider",
        "GeneralSection", "GoldButton", "Header", "HeaderRow", "Heading",
        "HolidaysSection", "HomeGreeting", "InputsSection", "LawyerAction", "LawyerField",
        "LawyerRow", "LawyerToggle", "LectureWave", "LessonAccount", "LessonActionButton",
        "LessonActionTile", "LessonEssay", "LessonExam", "LessonFeedbackBlock", "LessonHeading",
        "LessonParagraph", "LessonResult", "LessonSectionTitle", "LessonSummaryBlock", "LessonTile",
        "Line", "LinkRow", "LookSection", "MaatCard", "MaatDivider",
        "MaatScreenHeading", "MaatScreenShell", "MaatSectionTitle", "MaatTheme", "MaatTopBar",
        "NavRow", "OutlineButton", "Outlined", "OutlinedAction",
        "OutlinedButton", "PageBackdrop", "PersonCard", "PickerButton", "PlainRow",
        "PlayerHeader", "PrimaryButton", "ProceduresSection", "QbankSearchField", "Reading",
        "GuideButton", "GuideIndexRow",
        "ResultRow", "ResultSection", "SearchBox", "Section", "SectionTitle",
        "SectionsMenu", "SettingsActionRow", "SettingsHeading", "SquareRow", "Status",
        "StatusLine", "SummarySheet", "ThemeOptionCard", "ThreadRow", "Tile",
        "TileRow", "UnitTitle", "WideButton", "WtdHeading", "WtdSection",
        "reviewLine", "ConstitutionRowCard", "ConstitutionSearchField", "ForeignNotice", "sizeLine",
        "SessionFormSection", "SessionClientSection", "SessionLeadSection", "SessionMessages", "SessionSaveButtons",
        "SessionListSection", "SessionRowItem", "SessionFooter", "SessionDeleteDialog",
        "InfoSection", "ExplanationLines", "ReviewAlert", "ArticleBlock", "ReferenceSection",
        "weekdayName", "ValueSection", "TypesSection", "PercentLines", "AmountLines",
        "ChoiceLines", "AboutSection", "stepLine"
    )

    /** شجرة ملفات الموديول: مسار ← محتوى. / The module's file tree: path to content. */
    private fun tree(): Map<String, String> {
        val base = listOf(java.io.File("app/src"), java.io.File("src")).firstOrNull { it.exists() }
            ?: error("مفيش app/src ولا src / neither app/src nor src is here")
        val prefix = if (base.path.startsWith("app")) "" else "app/"
        return base.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".kt") }
            .associate { prefix + it.path to it.readText() }
    }

    /**
     * كل شاشة كومبوز لازم تكون مفتوحة في فحص إتاحة، وكل كومبوزابل لازم يكون مصنّف. المنطق كله في
     * `ScreenCoverage` عشان يتختبر على شجرة صغيرة في `ScreenCoverageTest` — تسعة طرق تحايل اتجرّبت
     * على البوابة ليها حالة هناك لازم تتلقط.
     *
     * Every Compose screen has to be opened in an accessibility check, and every composable has to be
     * classified. The whole logic lives in `ScreenCoverage` so it can be tested on a small tree in
     * `ScreenCoverageTest` — the nine ways of slipping past the gate all have a case there that has to
     * be caught.
     */
    @Test fun everyComposeScreenIsOpenedInAnAccessibilityTest() {
        val report = ScreenCoverage.report(tree(), screensOutsideTheGate, screenParts)

        assertTrue(
            "شاشات كومبوز محدش فتحها في فحص إتاحة. افتحها في AccessibilityGateTest جوه" +
                " rule.setContent { MaatTheme { XScreen(state, actions) } } واتأكد إن كل عنصر بيتضغط" +
                " ليه اسم ودور، والعناوين عناوين، ومساحة اللمس ٤٨dp على الأقل (٥٦ في الدرس)." +
                " / Compose screens no accessibility test opens: " + report.uncovered.joinToString(" | "),
            report.uncovered.isEmpty()
        )
        assertTrue(
            "شاشات في screensOutsideTheGate بقت مغطاة، شيلها: " + report.stale.joinToString(" | ") +
                " / listed screens are now covered, remove them from screensOutsideTheGate",
            report.stale.isEmpty()
        )
        assertTrue(
            "أسماء في screensOutsideTheGate مش موجودة في الشجرة، شيلها: " +
                report.unknownInList.joinToString(" | ") +
                " / names in screensOutsideTheGate that are not in the tree, remove them",
            report.unknownInList.isEmpty()
        )
        assertTrue(
            "كومبوزابل مش مصنّف: سميه XScreen لو شاشة عشان البوابة تغطيه، أو ضيفه في screenParts" +
                " لو مكوّن: " + report.unclassified.joinToString(" | ") +
                " / composables that are neither screens nor listed in screenParts",
            report.unclassified.isEmpty()
        )
        assertTrue(
            "أسماء في screenParts مابقاش ليها وجود، شيلها: " + report.staleParts.joinToString(" | ") +
                " / names in screenParts that are no longer declared, remove them",
            report.staleParts.isEmpty()
        )
    }

    // ---------------------------------------------------------------- المساعد / the assistant

    private fun assistantState() = com.maat.legal.ui.compose.AssistantUiState(
        heading = "المساعد",
        intro = "الرد بيتولّد بالذكاء الاصطناعي، والسؤال بيتبعت.",
        fieldHint = "اكتب سؤالك",
        askLabel = "اسأل",
        answerLabel = "الرد",
        errorCodeLabel = "كود الخطأ"
    )

    @Test fun everyPressableOnTheAssistantSaysWhatItDoesAndIsAButton() {
        val state = assistantState()
        rule.setContent {
            MaatTheme {
                com.maat.legal.ui.compose.AssistantScreen(
                    state,
                    object : com.maat.legal.ui.compose.AssistantActions {
                        override fun onQuestionChange(text: String) {}
                        override fun onAsk() {}
                    }
                )
            }
        }
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
        val ask = rule.onNodeWithTag("assistant_ask").fetchSemanticsNode()
        assertEquals(
            "زر السؤال مش مقروء كزر / the ask button is not read as a button",
            Role.Button,
            ask.config.getOrNull(SemanticsProperties.Role)
        )
        assertTouchAtLeast("assistant_ask")
    }

    // ---------------------------------------------------------------- صفحة الحساب / the profile

    private fun profileState() = com.maat.legal.ui.compose.ProfileUiState(
        signedOut = false,
        signedOutLine = "مش داخل.",
        nameLine = "يوسف حسن",
        emailValue = "s@x.com",
        details = listOf(com.maat.legal.ui.compose.ProfileDetail("profile_role", "طالب")),
        editLabel = "تعديل الملف",
        roleLine = "طالب",
        verifiedLine = "البريد متحقق",
        codeLine = "١٢٣٤٥٦٧٨٩٠١٢٣٤",
        progressHeading = "تقدمك",
        progressLine = "٥ من ١٠",
        nameHeading = "اسمك",
        nameHint = "اكتب اسمك",
        nameSaveLabel = "احفظ الاسم",
        teacherHeading = "حساب المعلم",
        teacherRequestLabel = "اطلب حساب معلم",
        teacherToolsHeading = "أدوات المعلم",
        signOutLabel = "خروج",
        name = "يوسف حسن",
        teacherState = "",
        showTeacherRequest = true,
        showResend = false,
        resendLabel = "ابعت رابط التفعيل",
        tools = emptyList()
    )

    @Test fun everyPressableOnTheProfileSaysWhatItDoesAndIsAButton() {
        val state = profileState()
        rule.setContent {
            MaatTheme {
                com.maat.legal.ui.compose.ProfileScreen(
                    state,
                    object : com.maat.legal.ui.compose.ProfileActions {
                        override fun onNameChange(name: String) {}
                        override fun onSaveName() {}
                        override fun onRequestTeacher() {}
                        override fun onResendVerification() {}
                        override fun onSignOut() {}
                        override fun onOpenTool(tag: String) {}
                        override fun onEditProfile() {}
                    }
                )
            }
        }
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
        val save = rule.onNodeWithTag("profile_name_save").fetchSemanticsNode()
        assertEquals(
            "زر حفظ الاسم مش مقروء كزر / the save button is not read as a button",
            Role.Button,
            save.config.getOrNull(SemanticsProperties.Role)
        )
        assertTouchAtLeast("profile_name_save")
        assertTouchAtLeast("profile_signout")
    }

    // ---------------------------------------------------------------- بنك الأسئلة / the question bank

    private fun qbankState(): com.maat.legal.ui.compose.QbankUiState {
        val state = com.maat.legal.ui.compose.QbankUiState(
            heading = "بنك الأسئلة",
            intro = "ابحث في صيغ الأسئلة اللي في الفهرس.",
            hint = "اكتب كلمة",
            fieldHint = "ابحث في بنك الأسئلة",
            countLine = "نتيجتان",
            emptyLine = "مفيش نتائج."
        )
        state.rows = listOf(
            com.maat.legal.ui.compose.QbankRow(
                question = "ما هي مدة الاستئناف؟",
                lawId = "civil",
                number = "٢٢٧",
                lawTitle = "المرافعات"
            ),
            com.maat.legal.ui.compose.QbankRow(
                question = "ما هو نصاب النقض؟",
                lawId = "civil",
                number = "٢٤٨",
                lawTitle = "المرافعات"
            )
        )
        return state
    }

    /** مساحة اللمس من غير تمرير، للشاشة اللي مالهاش سكرول. / Touch area without scrolling, for a screen with none. */
    private fun assertTouchAtLeastUnscrolled(tag: String, minDp: Int) {
        val node = rule.onNodeWithTag(tag).fetchSemanticsNode()
        val min = with(rule.density) { minDp.dp.toPx() }
        assertTrue(
            "$tag مساحة لمسه ${node.touchBoundsInRoot.height}px أقل من $minDp" + "dp ($min px)",
            node.touchBoundsInRoot.height >= min
        )
    }

    @Test fun everyPressableOnTheQbankSaysWhatItDoes() {
        val state = qbankState()
        rule.setContent {
            MaatTheme {
                com.maat.legal.ui.compose.QbankScreen(
                    state,
                    object : com.maat.legal.ui.compose.QbankActions {
                        override fun onQueryChange(text: String) {}
                        override fun onOpen(row: com.maat.legal.ui.compose.QbankRow) {}
                    }
                )
            }
        }
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
        // الوسم على صندوق البحث نفسه (اللي أخد ٤٨) مش على الحقل جواه، فالمقاس هو اللي بيتلمس.
        // The tag sits on the search box itself (the 48 tall one), not the field inside it, so the
        // measurement is what the finger touches.
        assertTouchAtLeastUnscrolled("qbank_search", minDp = 48)
    }

    // ---------------------------------------------------------------- الإشعارات / the notices

    private fun notificationsState(): com.maat.legal.ui.compose.NotificationsUiState {
        val state = com.maat.legal.ui.compose.NotificationsUiState(
            heading = "الإشعارات",
            emptyLine = "مفيش إشعارات."
        )
        state.rows = listOf(
            com.maat.legal.ui.compose.NoticeRowUi(
                id = "n1",
                title = "الدرس ١",
                gradeLine = "٩ من ١٠",
                noteLine = null,
                whenLine = "أمس"
            )
        )
        return state
    }

    @Test fun everyNoticeInTheBoxSaysWhatItIsAndIsBigEnoughToTouch() {
        val state = notificationsState()
        rule.setContent { MaatTheme { com.maat.legal.ui.compose.NotificationsScreen(state) } }
        val row = everyNode().firstOrNull {
            it.config.getOrNull(SemanticsProperties.TestTag) == "notice_row_0"
        }
        assertTrue("الإشعار مش على الشاشة / the notice is not on the screen", row != null)
        assertTrue("الإشعار مش بينطق / the notice says nothing: " + row!!.words(), row!!.words().isNotBlank())
        val silent = silentPressables()
        assertTrue(
            "عناصر بتتضغط ومابتنطقش / pressable nodes with no words: " +
                silent.joinToString(" | ") { it.boundsInRoot.toString() },
            silent.isEmpty()
        )
        assertTouchAtLeastUnscrolled("notice_row_0", minDp = 56)
    }

    // ---------------------------------------------------------------- وصف مكرر أو فاضي / repeated or empty description

    /**
     * كل الأسماء اللي قارئ الشاشة بيسمعها على الشاشة، بالترتيب: الوصف لو موجود، وإلا النص.
     * Every name a screen reader hears on the screen, in order: the description when set, else the text.
     */
    private fun spokenNames(): List<String> {
        val out = ArrayList<String>()
        fun walk(n: SemanticsNode) {
            val desc = n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString(" ")
            val text = n.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" ") { it.text }
            if (desc.isNotBlank() || text.isNotBlank()) out += desc.ifBlank { text }
            n.children.forEach(::walk)
        }
        rule.onRoot().fetchSemanticsNode().let(::walk)
        return out
    }

    /** العناصر اللي بتقول نصها مرتين: وصف مساوي للنص. / Nodes that say their own text twice. */
    private fun nodesRepeatingTheirText(): List<String> {
        val out = ArrayList<String>()
        fun walk(n: SemanticsNode) {
            val desc = n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString(" ")
            val text = n.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" ") { it.text }
            if (desc.isNotBlank() && desc == text) out += desc
            n.children.forEach(::walk)
        }
        rule.onRoot().fetchSemanticsNode().let(::walk)
        return out
    }

    /** نصوص العناصر اللي معلمة كمنطقة حية. / The texts of the nodes marked as a live region. */
    private fun liveRegionTexts(): List<String> {
        val out = ArrayList<String>()
        fun walk(n: SemanticsNode) {
            val live = n.config.getOrNull(SemanticsProperties.LiveRegion)
            if (live != null) {
                val text = n.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" ") { it.text }
                val desc = n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString(" ")
                out += desc.ifBlank { text }
            }
            n.children.forEach(::walk)
        }
        rule.onRoot().fetchSemanticsNode().let(::walk)
        return out
    }

    /** أوصاف الحالة المكتوبة على عناصر الشاشة. / The state descriptions written on the screen's nodes. */
    private fun stateDescriptions(): List<String> {
        val out = ArrayList<String>()
        fun walk(n: SemanticsNode) {
            n.config.getOrNull(SemanticsProperties.StateDescription)?.let { out += it }
            n.children.forEach(::walk)
        }
        rule.onRoot().fetchSemanticsNode().let(::walk)
        return out
    }

    /**
     * سطر وصفه فاضي بيتقرا بنصه. قبل التصليح كان الوصف الفاضي بيتحط على السطر، فالسطر كان بيبقى
     * بلا اسم خالص — اللي بيقرا بالودن بيعدّي عليه ومابيعرفش هو إيه.
     * A row with an empty description is read by its own text. Before the fix the empty description
     * went onto the row, so the row had no name at all and a reader passed over it.
     */
    @Test fun aRowWithNoDescriptionIsReadByItsOwnText() {
        rule.setContent {
            MaatTheme {
                com.maat.legal.ui.compose.BrowseList(
                    listOf(com.maat.legal.ui.Row(text = "المادة ٤٤٧ من القانون المدني", description = ""))
                )
            }
        }
        assertTrue(
            "السطر بيتقرا بنصه / the row is read by its own text",
            spokenNames().any { it.contains("المادة ٤٤٧") }
        )
    }

    /**
     * سطر وصفه هو نصه بالظبط مايتقالش مرتين: اسم واحد بس.
     * A row whose description is exactly its text is not said twice: one name only.
     */
    @Test fun aRowWhoseDescriptionMatchesItsTextIsNotSaidTwice() {
        rule.setContent {
            MaatTheme {
                com.maat.legal.ui.compose.BrowseList(
                    listOf(com.maat.legal.ui.Row(text = "المادة ١٢ من قانون العقوبات"))
                )
            }
        }
        assertEquals(
            "مفيش عنصر بيقول نصه مرتين / no node repeats its own text as a description",
            emptyList<String>(),
            nodesRepeatingTheirText()
        )
    }

    /**
     * زرار المفضلة بيقول **حالته** لا تأكيد على حاجة ماحصلتش: مقال ماتحفظش بيقول «مش في المفضلة»،
     * مش «تمت الإزالة من المفضلة». وبعد التغيير فيه سطر منطقة حية بيعلن اللي حصل.
     *
     * The favourite button reports its **state**, not a confirmation of something that never happened: an
     * unsaved article says "not in favourites", never "removed from favourites". After a change a live
     * region line announces what happened.
     */
    @Test fun theFavouriteButtonSaysItsStateAndAnnouncesTheChange() {
        val article = com.maat.legal.model.LawArticle(
            lawId = "eg_civil",
            articleNumber = "1",
            chapter = "",
            text = "نص المادة",
            lawTitle = "القانون المدني"
        )
        val favourite = androidx.compose.runtime.mutableStateOf(false)
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        rule.setContent {
            MaatTheme {
                com.maat.legal.ui.compose.ArticleScreen(
                    context = context,
                    article = article,
                    parts = listOf(com.maat.legal.ui.ArticleActions.ArticlePart("body", "نص المادة")),
                    isFavorite = favourite.value,
                    onFavorite = { favourite.value = !favourite.value },
                    onMore = {}
                )
            }
        }
        val notSaved = context.getString(com.maat.legal.R.string.favorite_state_not_saved)
        val removed = context.getString(com.maat.legal.R.string.favorite_removed)
        assertTrue(
            "الحالة الابتدائية محايدة / the starting state is neutral: ${stateDescriptions()}",
            stateDescriptions().any { it == notSaved }
        )
        assertTrue(
            "مفيش «تمت الإزالة» على مقال ماتحفظش / no 'removed' on an article that was never saved",
            stateDescriptions().none { it == removed }
        )
        rule.onNodeWithTag("article_favorite").performClick()
        rule.waitForIdle()
        val added = context.getString(com.maat.legal.R.string.favorite_added)
        val announced = liveRegionTexts()
        assertTrue(
            "الإعلان بعد التغيير / the announcement after the change: $announced",
            announced.any { it == added }
        )
    }
}
