package com.maat.legal

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import com.maat.legal.model.CassationRuling
import com.maat.legal.model.CassationSummary
import com.maat.legal.ui.CassationSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * ورقة الحكم من ناحية قارئ الشاشة: النص بيتقال كامل زي ما هو منشور، ورقم الطعن وعنوان «نص الحكم»
 * بيتقروا عناوين، ورابط المصدر زرار له اسم، ومفيش عنصر بيتضغط ومابينطقش.
 *
 * The ruling sheet from the screen reader's side: the text is spoken in full exactly as published,
 * the appeal number and the "ruling text" title read as headings, the source link is a named
 * button, and nothing pressable is silent.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class CassationSheetAccessibilityTest {

    private val text = "جلسة 8 من مايو سنة 1991\n\nبرئاسة السيد المستشار / إبراهيم حسين رضوان\n\nوحيث إن الوقائع"

    private fun ruling() = CassationRuling(
        id = 1,
        sourceId = "21623",
        appealNumber = "309",
        judicialYear = "60",
        issueDate = "1991-05-08",
        classifications = listOf("حقوق اجتماعية وثقافية"),
        title = "الطعن رقم 309 لسنة 60 بتاريخ 08-05-1991",
        text = text,
        sourceUrl = "https://www.mksegypt.org/ar/court-of-cassation-rulings/21623",
        jointGroup = "g-21623"
    )

    private fun open(): View {
        val activity = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()
        val sibling = CassationSummary(
            id = 2, appealNumber = "311", judicialYear = "60", issueDate = "1991-05-08",
            classifications = emptyList(), title = "الطعن رقم 311 لسنة 60",
            sourceUrl = "https://www.mksegypt.org/ar/court-of-cassation-rulings/21624", jointGroup = "g-21623"
        )
        CassationSheet.show(activity, ruling(), listOf(sibling))
        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull("the sheet did not open", dialog)
        return dialog.window!!.decorView
    }

    private fun everyView(root: View): List<View> {
        val out = ArrayList<View>()
        fun walk(v: View) {
            out.add(v)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return out
    }

    /** الكلمات اللي العنصر بيتقال بيها: نصه أو وصفه. / The words a view is spoken with. */
    private fun words(v: View): String {
        val description = v.contentDescription?.toString().orEmpty()
        if (description.isNotBlank()) return description.trim()
        return (v as? TextView)?.text?.toString().orEmpty().trim()
    }

    @Test fun theRulingTextIsSpokenInFullExactlyAsPublished() {
        val root = open()
        val body = root.findViewWithTag<TextView>("ruling_text")
        assertNotNull("the ruling text tile is missing", body)
        assertEquals("the text on screen is the source text, character for character", text, body!!.text.toString())
    }

    @Test fun theNumberAndTheTextTitleReadAsHeadings() {
        val root = open()
        val number = root.findViewWithTag<View>("ruling_number")
        val textTitle = root.findViewWithTag<View>("ruling_text_h")
        assertNotNull(number)
        assertNotNull(textTitle)
        assertTrue("the appeal number is not a heading", ViewCompat.isAccessibilityHeading(number!!))
        assertTrue("the ruling text title is not a heading", ViewCompat.isAccessibilityHeading(textTitle!!))
    }

    @Test fun theSourceLinkIsANamedButton() {
        val root = open()
        val source = root.findViewWithTag<View>("ruling_source")
        assertNotNull("the source link is missing", source)
        assertTrue("the source link does not open anything", source!!.hasOnClickListeners())
        assertTrue("the source link has no words", words(source).isNotBlank())
        assertTrue(
            "the link itself is on screen so it can be read out",
            (source as? TextView)?.text?.toString().orEmpty().startsWith("https://www.mksegypt.org/")
        )
    }

    @Test fun nothingPressableInTheSheetIsSilent() {
        val root = open()
        val silent = everyView(root).filter { it.hasOnClickListeners() && it.isShown && words(it).isBlank() }
        assertTrue(
            "عناصر بتتضغط ومابتنطقش في ورقة الحكم / pressable views with no words: " +
                silent.joinToString(" | ") { it.javaClass.simpleName + "@" + it.tag },
            silent.isEmpty()
        )
    }

    @Test fun theSheetReadsTopToBottom() {
        val root = open()
        val tags = setOf("ruling_number", "ruling_date", "ruling_classification", "ruling_joint", "ruling_text_h", "ruling_text", "ruling_source", "ruling_attribution")
        val order = everyView(root).mapNotNull { it.tag as? String }.filter { it in tags }
        // الترتيب اللي قارئ الشاشة بيمشي بيه هو ترتيب الشجرة: رقم الطعن، التاريخ، التصنيف، الحكم المشترك،
        // عنوان النص، النص، رابط المصدر، الإسناد.
        // The order the screen reader walks is the tree order: number, date, classification, joint
        // note, text title, text, source link, attribution.
        assertEquals(
            listOf("ruling_number", "ruling_date", "ruling_classification", "ruling_joint", "ruling_text_h", "ruling_text", "ruling_source", "ruling_attribution"),
            order
        )
    }
}
