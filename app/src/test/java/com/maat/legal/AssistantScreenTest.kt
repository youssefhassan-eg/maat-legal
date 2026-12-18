package com.maat.legal

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import com.maat.legal.ai.AnswerText
import com.maat.legal.ai.AssistantClient
import com.maat.legal.ai.AssistantFailure
import com.maat.legal.ai.AssistantReply
import com.maat.legal.ui.AssistantActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * شاشة المساعد: الرد بيتعرض منضّف، والكارت بيتقري كوحدة واحدة بنفس النص، والطلب بيتبعت مرة واحدة
 * لما الزر يتلمس، والبناء اللي ملوش عنوان بيقول كده وما بيبعتش حاجة.
 *
 * The assistant screen: the reply is shown cleaned, the card is read as one unit from that same
 * text, one touch sends one request, and a build with no address says so and sends nothing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class AssistantScreenTest {

    @get:Rule val compose = createEmptyComposeRule()

    private fun open(): AssistantActivity {
        val a = Robolectric.buildActivity(AssistantActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        return a
    }

    /** بينتظر لحد ما الشرط يتحقق، وبيرجع بعد ١٠ ثواني. / Waits for the condition, giving up after ten seconds. */
    private fun await(what: String, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!cond() && System.currentTimeMillis() < end) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue(what, cond())
    }

    /** الكلام اللي القارئ الصوتي بيقوله على عنصر واحد. / What the reader says for one element. */
    private fun said(tag: String): String =
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().firstOrNull()
            ?.config?.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()

    /** رد فيه نفس رموز الرد الحقيقي: عنوان، وتشديد، وسطر شرط، وقايمة. */
    /** A reply carrying the real reply's symbols: a heading, emphasis, a rule line, and a list. */
    private val markdownReply = "### أولاً: الأركان\n\n**الرضا** شرط من شروط صحة العقد.\n\n---\n\n1. المحل\n2. السبب"

    @Test fun theReplyIsShownCleanedAndReadAsOneCard() {
        val a = open()
        a.askOverride = { Result.success(AssistantReply(markdownReply, "gemini-3.5-flash-lite")) }
        a.actions.onQuestionChange("إيه شروط صحة عقد البيع؟")
        a.actions.onAsk()
        await("the reply arrived") { a.uiState.answer.isNotBlank() }
        compose.waitForIdle()

        val spoken = said("assistant_answer")
        assertTrue("the card carries one description", spoken.isNotBlank())
        assertEquals("the spoken description uses the exact visible reply",
            a.getString(R.string.assistant_answer_label) + ". " + a.uiState.answer,
            spoken
        )
        for (symbol in listOf("#", "*", "---")) {
            assertTrue("the symbol $symbol reached the reader", !spoken.contains(symbol))
        }
        assertTrue("the words are still there", spoken.contains("الرضا") && spoken.contains("المحل"))

        // اللي بيتعرض هو نفسه اللي بيتقري: نص واحد، مش نسختين.
        // What is shown is what is read: one text, not two versions.
        val shown = compose.onAllNodesWithTag("assistant_answer_text", useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals("one reply on the screen", 1, shown.size)
        assertEquals("the shown text is the cleaned reply", AnswerText.clean(markdownReply), a.uiState.answer)
        assertEquals("one touch sent one request", 1, a.asks)
        assertTrue("the status says the reply is in", a.uiState.status.isNotBlank())
    }

    @Test fun theQuestionGoesOutOnceHoweverOftenTheButtonIsTouchedWhileBusy() {
        val a = open()
        a.askOverride = { Result.success(AssistantReply("رد", "gemini-3.5-flash-lite")) }
        a.actions.onQuestionChange("سؤال")
        a.actions.onAsk()
        a.actions.onAsk()
        a.actions.onAsk()
        await("the reply arrived") { a.uiState.answer.isNotBlank() }
        assertEquals("only one request went out", 1, a.asks)
    }

    @Test fun aQuestionThatIsNotWrittenSendsNothing() {
        val a = open()
        a.askOverride = { Result.success(AssistantReply("رد", "m")) }
        a.actions.onAsk()
        assertEquals("nothing was sent", 0, a.asks)
        assertEquals(a.getString(R.string.assistant_need_question), a.uiState.status)
    }

    @Test fun aRefusalIsSaidInItsOwnArabicAndCarriesItsCode() {
        val a = open()
        a.askOverride = { Result.failure(AssistantFailure("rate_limited", "وصلت لحد الأسئلة في الساعة. جرّب بعد شوية.")) }
        a.actions.onQuestionChange("سؤال")
        a.actions.onAsk()
        await("the refusal arrived") { a.uiState.status.contains("حد الأسئلة") }
        assertEquals("وصلت لحد الأسئلة في الساعة. جرّب بعد شوية.", a.uiState.status)
        assertEquals("rate_limited", a.uiState.errorCode)
        assertTrue("no reply card for a refusal", a.uiState.answer.isEmpty())
    }

    @Test fun aBuildWithNoAddressSaysSoAndSendsNothing() {
        // البناء اللي ملوش عنوان بيتجرّب بعنوان بديل فاضي، فالاختبار بيشتغل على أي بناء.
        // A build with no address is tried through an empty stand-in, so this runs on any build.
        AssistantClient.endpointOverride = ""
        try {
            val a = open()
            assertEquals(a.getString(R.string.assistant_no_endpoint), a.uiState.status)
            a.actions.onQuestionChange("سؤال")
            a.actions.onAsk()
            assertEquals("nothing was sent", 0, a.asks)
        } finally {
            AssistantClient.endpointOverride = null
        }
    }

    @Test fun theFieldAndTheButtonSayWhatTheyAre() {
        val a = open()
        compose.waitForIdle()
        assertEquals(a.getString(R.string.assistant_field_hint), said("assistant_field"))
        assertEquals(a.getString(R.string.assistant_ask), said("assistant_ask"))
    }
}
