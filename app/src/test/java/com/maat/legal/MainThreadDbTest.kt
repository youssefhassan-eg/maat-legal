package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.util.DbThreadGuard
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * اختبار القبول لنداءات قاعدة البيانات: الحارس بيتقفل، وبنفتح الشاشات اللي كانت بتقرا القاعدة على
 * الخيط الرئيسي. أي قراءة أو كتابة على الخيط الرئيسي بترمي استثناء، فالشاشة اللي رجعت للمسار القديم
 * بتوقّع الاختبار. في الأول فحص إيجابي: الحارس نفسه بيرصد قراءة على الخيط الرئيسي، عشان الاختبار
 * ما يبقاش ناجح من غير ما يفحص حاجة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainThreadDbTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun on() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        DbThreadGuard.enforce = true
    }

    @After
    fun off() {
        DbThreadGuard.enforce = false
    }

    /** فحص إيجابي: قراءة على الخيط الرئيسي بترمي. / A positive control: a main-thread read throws. */
    @Test
    fun theGuardCatchesAMainThreadRead() {
        try {
            com.maat.legal.data.Db.content(ctx).hasAnyLaw()
            fail("a main-thread read was not caught")
        } catch (e: IllegalStateException) {
            assertTrue("the guard said why", e.message.orEmpty().contains("الخيط الرئيسي"))
        }
    }

    /** فتح المادة: قراءتها وحالة التفضيل بتيجي من بره الخيط الرئيسي. */
    @Test
    fun theArticleScreenLoadsWithoutTouchingTheDatabaseOnTheMainThread() {
        val article = offMain { db -> db.searchArticles("1", "eg_labour_14_2025").first { it.articleNumber == "1" } }
        val a = Robolectric.buildActivity(
            com.maat.legal.ui.ArticleActivity::class.java,
            com.maat.legal.ui.ArticleActivity.intent(ctx, article)
        ).setup().get()
        awaitLoaded("the article screen") { a.loaded }
        assertTrue("the article is on the screen", a.renderedParts.isNotEmpty())
    }

    /** فتح بنك الأسئلة: الفهرس وأسماء القوانين بتيجي من بره الخيط الرئيسي. */
    @Test
    fun theQuestionBankLoadsWithoutTouchingTheDatabaseOnTheMainThread() {
        val a = Robolectric.buildActivity(com.maat.legal.ui.QbankActivity::class.java).setup().get()
        awaitLoaded("the question bank") { a.loaded }
        a.actions.onQueryChange("المحاماة")
        assertTrue("a search still returns results", a.rows.isNotEmpty())
    }

    /** فتح صف في بنك الأسئلة: المادة بتتقرا بره الخيط الرئيسي زي باقي الشاشة. */
    @Test
    fun openingAQuestionBankRowDoesNotReadTheDatabaseOnTheMainThread() {
        val a = Robolectric.buildActivity(com.maat.legal.ui.QbankActivity::class.java).setup().get()
        awaitLoaded("the question bank") { a.loaded }
        a.actions.onQueryChange("المحاماة")
        val row = a.rows.first()
        // لو القراءة رجعت للخيط الرئيسي، الحارس هيرمي هنا والاختبار يفشل.
        // If the read went back to the main thread the guard throws right here and the test fails.
        a.actions.onOpen(row)
        // قراية المادة بتروح على خيط تاني، فبنستنى شغله يخلص بدل نوم ١٥٠ مللي وبعدها بينفّذ اللي رجع.
        // The article read goes out to another thread, so its work is waited for instead of sleeping
        // 150 ms, and then what came back runs.
        com.maat.legal.util.AppExecutors.drain()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue("the screen carried on", !a.isFinishing)
    }

    /** بينتظر العلم مع تدوير الخيط الرئيسي. / Waits for the flag while idling the main looper. */
    private fun awaitLoaded(what: String, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!cond() && System.currentTimeMillis() < end) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue("$what loaded", cond())
    }

    /** قراءة إعداد للاختبار من بره الخيط الرئيسي. / A test fixture read from off the main thread. */
    private fun <T> offMain(block: (com.maat.legal.data.ArticleSearchStore) -> T): T {
        DbThreadGuard.enforce = false
        try {
            return block(com.maat.legal.data.Db.search(ctx))
        } finally {
            DbThreadGuard.enforce = true
        }
    }
}
