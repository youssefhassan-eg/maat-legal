package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.util.SearchIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * فهرس البحث بيتعمل مرة واحدة في عمر العملية: لفّتين ورا بعض مش بيعملوه من أول وجديد، والبحث
 * لسه بيرجع نتايج بعدهم. قبل كده كل لفّة كانت بتقرا ٥٦٣٠ مادة من قاعدة البيانات تاني.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SearchIndexRotationTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun theIndexSurvivesADoubleRotation() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        // الفهرس بيتعمل أول بحث (مرة واحدة في عمر العملية)، فالبحث ده هو اللي بيبنيه.
        // The index is built by the first search, once in the process's life, so this search builds it.
        SearchIndex.reset()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        controller.get().searchAsTypedForTest("المحاماة")
        await("the first index build") { SearchIndex.builds >= 1 }
        val built = SearchIndex.builds
        val firstEngine = SearchIndex.engine(ctx)

        controller.recreate()
        awaitBackground()
        controller.recreate()
        awaitBackground()

        assertEquals("the index is not rebuilt on a rotation", built, SearchIndex.builds)
        assertTrue("the same index is still in hand", firstEngine === SearchIndex.engine(ctx))
        // البحث لسه شغال بعد اللفّتين. / Search still works after the two rotations.
        assertTrue(
            "search still returns results after a double rotation",
            SearchIndex.engine(ctx).search("المحاماة", 5).isNotEmpty()
        )
    }

    /** بينتظر شرط مع تدوير الخيط الرئيسي. / Waits for a condition while idling the main looper. */
    private fun await(what: String, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + 30_000
        while (!cond() && System.currentTimeMillis() < end) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
        assertTrue(what, cond())
    }

    /**
     * بينتظر شغل الخلفية اللي ممكن يكون اتجدول من إعادة الشاشة، وبعدها بينفّذ اللي رجع على الخيط
     * الرئيسي. نوم ٤٠٠ مللي كان بيسيب أي إعادة بناء متجدولة ما تتنفذش، فالتست كان بيعدّي من غير ما
     * يشوفها.
     *
     * Waits for any background work the rebuild may have scheduled, then runs what came back on the main
     * thread. A 400 ms sleep left any scheduled rebuild unrun, so the test could pass without seeing it.
     */
    private fun awaitBackground() {
        com.maat.legal.util.AppExecutors.drain()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
    }
}
