package com.maat.legal

import com.maat.legal.ui.QbankActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * بنك الأسئلة كواجهة: الشاشة بتقرا الـ٧٨٧٤ سؤال، والبحث بيرجّع أسئلة مطابقة مربوطة بمواد،
 * والنتيجة بتفتح المادة اللي السؤال بيشير لها.
 * The question bank as a screen: it reads the 7,874 questions, a search returns matching questions
 * linked to articles, and a result opens the article the question points at.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QbankScreenTest {

    @Test fun searchFindsQuestionsAndEveryResultNamesItsArticle() {
        val a = Robolectric.buildActivity(QbankActivity::class.java).setup().get()
        a.actions.onQueryChange("المحاماة")
        val rows = a.rows
        assertTrue("a common word returns results", rows.isNotEmpty())
        rows.forEach { r ->
            assertTrue("every row has a question", r.question.isNotBlank())
            assertTrue("every row points at a law", r.lawId.isNotBlank())
            assertTrue("every row names the law", r.lawTitle.isNotBlank())
        }
    }

    @Test fun aQueryThatMatchesNothingLeavesTheScreenEmpty() {
        val a = Robolectric.buildActivity(QbankActivity::class.java).setup().get()
        a.actions.onQueryChange("زززززززز")
        assertEquals(0, a.rows.size)
        // والشاشة لسه شغالة، مش واقعة.
        // The screen is still alive, not crashed.
        assertTrue(a.uiState.emptyLine.isNotBlank())
    }
}
