package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.util.QbankIndex
import com.maat.legal.util.QuestionIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * فهرس بنك الأسئلة بيتقرا من الأصول مرة واحدة في عمر العملية: شاشة بنك الأسئلة وبحث المواد
 * بيتشاركوا نفس النسخة، والشاشة اللي تتقفل وتتفتح مابتقراش الملف من أول وجديد.
 *
 * The question-bank index is read from the assets once in the process's life: the question-bank
 * screen and the article search share the same copy, and a screen that closes and reopens does not
 * read the file again from the start.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QbankIndexCacheTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Before fun setUp() {
        QbankIndex.reset()
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
    }

    @Test fun theFileIsReadOnceForTheWholeProcess() {
        val first = QbankIndex.entries(ctx)
        val second = QbankIndex.entries(ctx)
        assertEquals("الملف اتقرا مرة واحدة بس", 1, QbankIndex.builds)
        assertSame("ونفس النسخة هي اللي راجعة", first, second)
        assertEquals("كل أسئلة الملف موجودة", 8309, first.size)
    }

    @Test fun theSearchIndexIsBuiltFromTheSameCopy() {
        val shared = QbankIndex.entries(ctx)
        val index = QuestionIndex.load(ctx)
        assertNotNull("فهرس البحث اتبنى", index)
        assertEquals("نفس عدد الأسئلة", 8309, index!!.size)
        assertEquals("من غير قراية تانية للملف", 1, QbankIndex.builds)
        assertSame("ومن نفس النسخة", shared, QbankIndex.entries(ctx))
    }

    @Test fun theQuestionBankScreenDoesNotReadTheFileAgain() {
        val a = Robolectric.buildActivity(com.maat.legal.ui.QbankActivity::class.java).setup().get()
        val end = System.currentTimeMillis() + 5000
        while (System.currentTimeMillis() < end && !a.loaded) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
        assertTrue("الشاشة اتملت", a.loaded)
        assertEquals("الشاشة ما قرأتش الملف لوحدها", 1, QbankIndex.builds)
        a.actions.onQueryChange("المحاماة")
        assertTrue("والبحث لسه بيرجّع نتايج", a.rows.isNotEmpty())
    }
}
