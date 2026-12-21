package com.maat.legal

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.ui.QbankActivity
import com.maat.legal.ui.compose.QbankRow
import com.maat.legal.util.QbankIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * الشرح المبسط في بنك الأسئلة: كل سؤال في الفهرس معاه شرح، والكارت بيقوله كامل مع السؤال في وصف
 * واحد للقارئ الصوتي، والمدخل اللي ملوش شرح ما بيكسرش الشاشة.
 *
 * The short explanation in the question bank: every question in the index has one, the card says it
 * whole together with the question in one description for the screen reader, and an entry with no
 * explanation never breaks the screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class QbankExplanationTest {

    @get:Rule val compose = createEmptyComposeRule()

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Before fun setUp() {
        QbankIndex.reset()
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
    }

    /**
     * بينتظر لحد ما الفهرس والأسماء يوصلوا: القراية على خيط تاني، فبنستنى شغله يخلص وبننفّذ اللي رجع
     * على الخيط الرئيسي في كل لفّة، وبعدها بنتأكد إن الشاشة قالت إنها جاهزة. المهلة هي اللي بتوقف
     * اللف، مش نوم بمدة ثابتة بيتمنى إنها كفاية.
     *
     * Waits until the index and the titles are in: the read is on another thread, so each round waits
     * for that work and runs what came back on the main thread, then the screen's own flag is checked.
     * The deadline ends the loop, not a fixed sleep hoping it was long enough.
     */
    private fun awaitLoad(a: QbankActivity) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!a.loaded && System.currentTimeMillis() < deadline) {
            com.maat.legal.util.AppExecutors.drain(1_000)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
        }
        assertTrue("the question index loaded", a.loaded)
    }

    /**
     * بينطر الشغل اللي بيرجع على الخيط الرئيسي: الساعة الوهمية بتتقدم بالمدة دي، فكل اللي مستحق فيها
     * بيتنفذ على طول وبنفس النتيجة كل مرة. النوم على الوقت الحقيقي كان بيخلّي النتيجة تتغير مع سرعة
     * الجهاز، والتست اللي بيبني على الوقت الحقيقي بيبقى رهان.
     *
     * Waits for the work that comes back on the main thread: the virtual clock advances by this
     * interval, so everything due in it runs at once and with the same result every time. Sleeping on
     * real time made the result depend on how fast the machine is, and a test built on real time is a
     * gamble.
     */
    private fun settle(ms: Long) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofMillis(ms))
    }

    /** الكلام اللي القارئ الصوتي بيقوله على كارت واحد. / What the reader says for one card. */
    private fun said(tag: String): String =
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().firstOrNull()
            ?.config?.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()

    @Test fun everyQuestionInTheIndexCarriesAnExplanation() {
        val entries = QbankIndex.entries(ctx)
        assertEquals("كل أسئلة الملف", 8309, entries.size)
        val missing = entries.count { it.explanation.isBlank() }
        assertEquals("مداخل من غير شرح", 0, missing)
    }

    @Test fun anEntryWithNoExplanationComesBackEmpty() {
        // نفس تفكيك الفهرس على مدخل من غير الحقل e: بيرجع شرح فاضي، ومش بيرمي.
        // The same index parse on a row with no `e` field: it comes back empty and never throws.
        val o = org.json.JSONObject("""{"q":"سؤال من غير شرح","k":"سؤال","l":"eg_civil_131_1948","n":"1"}""")
        val entry = QbankIndex.entry(o)
        assertEquals("السؤال زي ما هو", "سؤال من غير شرح", entry.question)
        assertEquals("ومفيش شرح", "", entry.explanation)
    }

    @Test fun theCardSaysTheQuestionAndTheWholeExplanation() {
        val a = Robolectric.buildActivity(QbankActivity::class.java).setup().get()
        awaitLoad(a)
        a.actions.onQueryChange("المحاماة")
        settle(600)
        val row = a.uiState.rows.firstOrNull()
        assertTrue("البحث رجّع نتيجة", row != null)
        assertTrue("النتيجة معاها شرح", row!!.explanation.isNotBlank())
        val desc = said("qbank_row_0")
        assertTrue("الكارت بيقول السؤال: $desc", desc.contains(row.question))
        assertTrue("الكارت بيقول تسمية الشرح: $desc", desc.contains(a.uiState.explanationLabel))
        assertTrue("الكارت بيقول الشرح", desc.contains(row.explanation))
    }

    @Test fun theLongestExplanationIsReadToItsEnd() {
        // أطول شرح في الفهرس بيتقري لآخره: لو اتقطع في أي مكان، النص الكامل مش هيتلاقى في الوصف.
        // The longest explanation in the index is read to its end: cut anywhere, and the whole text
        // is not in the description any more.
        val longest = QbankIndex.entries(ctx).maxByOrNull { it.explanation.length }!!
        assertTrue("فيه شرح طويل في الفهرس", longest.explanation.length > 250)
        val a = Robolectric.buildActivity(QbankActivity::class.java).setup().get()
        awaitLoad(a)
        a.uiState.rows = listOf(
            QbankRow(
                question = longest.question,
                lawId = longest.lawId,
                number = longest.number,
                lawTitle = "قانون",
                explanation = longest.explanation
            )
        )
        settle(600)
        val desc = said("qbank_row_0")
        assertTrue("السؤال موجود في الوصف", desc.contains(longest.question))
        assertTrue("الشرح كامل من أوله لآخره", desc.contains(longest.explanation))
    }

    @Test fun aCardWithNoExplanationStillWorks() {
        val a = Robolectric.buildActivity(QbankActivity::class.java).setup().get()
        awaitLoad(a)
        a.uiState.rows = listOf(QbankRow("سؤال من غير شرح", "eg_civil_131_1948", "1", "القانون المدني", ""))
        settle(600)
        val desc = said("qbank_row_0")
        assertTrue("الكارت لسه بيقول السؤال: $desc", desc.contains("سؤال من غير شرح"))
        assertTrue("ومفيش تسمية شرح في وصفه", !desc.contains(a.uiState.explanationLabel))
        assertTrue(
            "ومفيش سطر تسمية على الشاشة",
            compose.onAllNodesWithText(a.uiState.explanationLabel).fetchSemanticsNodes().isEmpty()
        )
        assertTrue("والشاشة لسه شغالة", a.uiState.rows.isNotEmpty())
    }
}
