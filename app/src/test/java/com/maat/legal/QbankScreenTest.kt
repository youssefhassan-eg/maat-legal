package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.ui.QbankActivity
import com.maat.legal.ui.compose.QbankRow
import com.maat.legal.ui.compose.inForceFirst
import com.maat.legal.ui.compose.lawLine
import com.maat.legal.ui.compose.lawLineSpoken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * بنك الأسئلة كواجهة: الشاشة بتقرا الـ٨٣٠٩ سؤال، والبحث بيرجّع أسئلة مطابقة مربوطة بمواد،
 * والنتيجة بتفتح المادة اللي السؤال بيشير لها.
 * The question bank as a screen: it reads the 8,309 questions, a search returns matching questions
 * linked to articles, and a result opens the article the question points at.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QbankScreenTest {

    /** بينتظر لحد ما الفهرس والأسماء يوصلوا، وبيرجع بعد 10 ثواني لو ما وصلوش. */
    private fun awaitLoad(a: QbankActivity) {
        val end = System.currentTimeMillis() + 10_000
        while (!a.loaded && System.currentTimeMillis() < end) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        org.junit.Assert.assertTrue("the question index loaded", a.loaded)
    }

    @Test fun searchFindsQuestionsAndEveryResultNamesItsArticle() {
        val a = Robolectric.buildActivity(QbankActivity::class.java).setup().get()
        // الفهرس بيتقري بره الخيط الرئيسي، فبنستنى لحد ما يوصل قبل ما نسأل.
        // The index is read off the main thread, so we wait for it before asking.
        awaitLoad(a)
        a.actions.onQueryChange("المحاماة")
        val rows = a.rows
        assertTrue("a common word returns results", rows.isNotEmpty())
        rows.forEach { r ->
            assertTrue("every row has a question", r.question.isNotBlank())
            assertTrue("every row points at a law", r.lawId.isNotBlank())
            assertTrue("every row names the law", r.lawTitle.isNotBlank())
        }
    }

    @Test fun aQueryWithNoQuestionOffersTheArticleSearch() {
        val a = Robolectric.buildActivity(QbankActivity::class.java).setup().get()
        awaitLoad(a)
        a.actions.onQueryChange("زززززززز")
        // مفيش سؤال بالكلمة دي، فالشاشة بتعرض سطر واحد بيفتح البحث في المواد بنفس الكلمة
        // (سميرة، ١١ ديسمبر، البند ٩).
        // No question holds that word, so the screen shows one row that opens the article search
        // with the same word (Samira, 11 December, item 9).
        assertEquals(1, a.rows.size)
        assertTrue("السطر بيفتح البحث في المواد", a.rows[0].searchInstead)
        assertTrue("والسطر شايل الكلمة", a.rows[0].question.contains("زززززززز"))
        // والشاشة لسه شغالة، مش واقعة.
        // The screen is still alive, not crashed.
        assertTrue(a.uiState.emptyLine.isNotBlank())
    }

    @Test fun aLawThatHasNotStartedIsMarkedOnTheLawLine() {
        val warned = QbankRow(
            question = "سؤال", lawId = "eg_crimproc_174_2025", number = "1",
            lawTitle = "قانون الإجراءات الجنائية الجديد", lawInForce = false, lawWarn = true
        )
        val unverified = warned.copy(
            lawId = "eg_admission_disabled_guide_2026", lawTitle = "دليل القبول", lawInForce = true
        )
        val live = warned.copy(
            lawId = "eg_crimproc_150_1950", lawTitle = "قانون الإجراءات الجنائية",
            lawInForce = true, lawWarn = false
        )
        assertEquals("[لم يبدأ سريانه] قانون الإجراءات الجنائية الجديد · 1", lawLine(warned))
        assertEquals("[نص غير مقابَل] دليل القبول · 1", lawLine(unverified))
        assertEquals("قانون الإجراءات الجنائية · 1", lawLine(live))
        assertTrue("اللافتة بتتقري كمان", lawLineSpoken(warned).startsWith("[لم يبدأ سريانه] "))
    }

    @Test fun questionsOnLawsInForceComeFirstAndKeepTheirOrderInsideEachGroup() {
        val rows = listOf(
            QbankRow(question = "س١", lawId = "a", number = "1", lawTitle = "قانون أ", lawInForce = false),
            QbankRow(question = "س٢", lawId = "b", number = "1", lawTitle = "قانون ب"),
            QbankRow(question = "س٣", lawId = "a", number = "2", lawTitle = "قانون أ", lawInForce = false),
            QbankRow(question = "س٤", lawId = "b", number = "2", lawTitle = "قانون ب")
        )
        assertEquals(listOf("س٢", "س٤", "س١", "س٣"), inForceFirst(rows).map { it.question })
    }

    @Test fun aSearchOverBothCriminalProcedureLawsPutsTheLiveLawFirst() {
        // حالات القوانين بتتقرا من قاعدة البيانات، فبنزرعها الأول زي شاشة البداية ما بتعمل.
        // The laws' states come from the database, so seed it the way the launch screen does.
        com.maat.legal.data.AssetJsonLoader(ApplicationProvider.getApplicationContext<Context>()).seedIfNeeded()
        val a = Robolectric.buildActivity(QbankActivity::class.java).setup().get()
        awaitLoad(a)
        a.actions.onQueryChange("الاستئناف")
        val rows = a.rows
        assertTrue("البحث رجّع نتايج", rows.isNotEmpty())
        assertTrue(
            "البحث رجّع من القانونين",
            rows.any { it.lawId == "eg_crimproc_174_2025" } && rows.any { it.lawId == "eg_crimproc_150_1950" }
        )
        val firstNotInForce = rows.indexOfFirst { !it.lawInForce }
        assertTrue("أسئلة القانون النافذ جاية الأول", firstNotInForce > 0)
        assertTrue("مفيش سؤال على قانون لسه ما بدأش قبل النافذ", rows.drop(firstNotInForce).none { it.lawInForce })
        assertTrue("سؤال ١٧٤/٢٠٢٥ معلّم", rows.any { it.lawId == "eg_crimproc_174_2025" && !it.lawInForce })
        assertTrue("وسؤال ١٥٠/١٩٥٠ من غير علامة", rows.any { it.lawId == "eg_crimproc_150_1950" && it.lawInForce && !it.lawWarn })
    }
}
