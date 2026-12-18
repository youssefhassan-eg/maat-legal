package com.maat.legal

import android.content.Context
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.ui.compose.MaatTheme
import com.maat.legal.ui.compose.UpdatePromptActions
import com.maat.legal.ui.compose.UpdatePromptScreen
import com.maat.legal.ui.compose.UpdatePromptTags
import com.maat.legal.ui.compose.UpdatePromptUi
import com.maat.legal.update.ReleaseNotes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * شاشة سؤال التحديث زي ما المستخدم بيشوفها: «الجديد في النسخة» نص عادي فقرات قصيرة قبل «نعم» و«لا»،
 * ولو الإصدار مش ناشر تفاصيل الشاشة بتقول كده وتفضل شغالة.
 *
 * The update question screen as the user meets it: "what is new in this version" as plain text in
 * short paragraphs before "yes" and "no", and when the release publishes no details the screen says
 * so and keeps working.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class UpdatePromptScreenTest {

    @get:Rule val rule = createComposeRule()

    private val ctx: Context = ApplicationProvider.getApplicationContext<Context>()

    private var yes = 0
    private var no = 0

    private val actions = object : UpdatePromptActions {
        override fun onYes() { yes++ }
        override fun onNo() { no++ }
    }

    /** الحالة زي ما النشاط بيبنيها: العنوان، والنسخة، والسؤال، والملاحظات فقرات. */
    /** The state as the activity builds it: the heading, the version, the question, and the notes as paragraphs. */
    private fun state(notes: String): UpdatePromptUi {
        val paragraphs = ReleaseNotes.paragraphs(notes)
        return UpdatePromptUi(
            heading = ctx.getString(R.string.update_dialog_title),
            versionText = ctx.getString(R.string.update_version_line, "١.٢"),
            question = ctx.getString(R.string.update_prompt_question, "١.١.٣"),
            notesHeading = ctx.getString(R.string.update_notes_heading),
            notes = paragraphs,
            notesUnavailable = if (paragraphs.isEmpty()) ctx.getString(R.string.update_notes_unavailable) else null
        )
    }

    private fun render(notes: String) {
        val ui = state(notes)
        rule.setContent { MaatTheme { UpdatePromptScreen(ui, actions) } }
    }

    @Test fun theNewInTheVersionComesBeforeTheYesAndTheNo() {
        render("## الجديد\n\n- **جدول جلسات للمحامين:** جلسة بتاريخ ووقت.\n- **الأرشيف:** نوع القضية بقى ظاهر.")
        // عنوان منطقة الملاحظات مقروء كعنوان.
        rule.onNodeWithTag(UpdatePromptTags.NOTES_HEADING)
            .assertTextEquals(ctx.getString(R.string.update_notes_heading))
        // والفقرات نص عادي: الكلام موجود، وعلامات الماركداون مش موجودة.
        rule.onNodeWithText("جدول جلسات للمحامين: جلسة بتاريخ ووقت.").assertExists()
        rule.onNodeWithText("الأرشيف: نوع القضية بقى ظاهر.").assertExists()
        rule.onNodeWithText("**", substring = true).assertDoesNotExist()
        rule.onNodeWithText("##", substring = true).assertDoesNotExist()
        // والسؤال والزرارين موجودين بعدها.
        rule.onNodeWithText(ctx.getString(R.string.update_prompt_question, "١.١.٣")).assertExists()
        rule.onNodeWithTag(UpdatePromptTags.YES).assertExists()
        rule.onNodeWithTag(UpdatePromptTags.NO).assertExists()
    }

    @Test fun yesAndNoAnswerOnceEach() {
        render("## الجديد\n- إصلاح.")
        rule.onNodeWithTag(UpdatePromptTags.YES).performClick()
        rule.onNodeWithTag(UpdatePromptTags.NO).performClick()
        assertEquals(1, yes)
        assertEquals(1, no)
    }

    @Test fun longNotesBecomeSeveralShortParagraphsAllShown() {
        val long = (1..12).joinToString(" ") { "الإصلاح رقم $it بيرفع سرعة البحث في المواد." }
        render(long)
        val paragraphs = ReleaseNotes.paragraphs(long)
        assertTrue("الملاحظات الطويلة لازم تتقسم", paragraphs.size > 1)
        for (paragraph in paragraphs) {
            rule.onNodeWithText(paragraph).assertExists()
            assertTrue(
                "فقرة أطول من الحد: " + paragraph.length,
                paragraph.length <= ReleaseNotes.MAX_PARAGRAPH
            )
        }
    }

    @Test fun aReleaseWithNoNotesSaysSoAndStillAsks() {
        render("")
        rule.onNodeWithText(ctx.getString(R.string.update_notes_heading)).assertExists()
        rule.onNodeWithText(ctx.getString(R.string.update_notes_unavailable)).assertExists()
        rule.onNodeWithTag(UpdatePromptTags.YES).assertExists()
        rule.onNodeWithTag(UpdatePromptTags.NO).performClick()
        assertEquals(1, no)
    }
}
