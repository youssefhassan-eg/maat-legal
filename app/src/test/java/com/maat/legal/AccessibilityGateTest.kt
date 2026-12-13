package com.maat.legal

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.ui.compose.AboutScreen
import com.maat.legal.ui.compose.LectureItem
import com.maat.legal.ui.compose.LecturesScreen
import com.maat.legal.ui.compose.MaatTheme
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

    // ---------------------------------------------------------------- الشاشات / the screens

    private fun openAbout() {
        rule.setContent {
            MaatTheme { AboutScreen(versionText = "ماعت 1.0 · v37", onOpen = {}) }
        }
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

    // ---------------------------------------------------------------- قراءة الشجرة / reading the tree

    /** كل عنصر في الشجرة اللي قارئ الشاشة بيقراها، من الجذر لتحت.
     *  Every node in the tree the screen reader reads, from the root down. */
    private fun everyNode(): List<SemanticsNode> {
        val found = ArrayList<SemanticsNode>()
        fun walk(node: SemanticsNode) {
            found.add(node)
            for (child in node.children) walk(child)
        }
        walk(rule.onRoot().fetchSemanticsNode())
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
}
