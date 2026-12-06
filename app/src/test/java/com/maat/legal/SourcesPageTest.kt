package com.maat.legal

import com.maat.legal.ui.SourcesActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * صفحة المصادر: كل مصدر من `CONTENT_SOURCES.md` بيوصل للشاشة برابطه، ومفيش صف بلا رابط حقيقي.
 * The sources page: every source from `CONTENT_SOURCES.md` reaches the screen with its link, and no
 * row is left without a real link.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SourcesPageTest {

    @Test fun everySourceReachesTheScreenWithARealLink() {
        val a = Robolectric.buildActivity(SourcesActivity::class.java).setup().get()
        val rows = a.renderedRows
        // القوانين الـ٣٢ اللي في ملف المصادر.
        // The 32 laws the sources file lists.
        assertEquals(32, rows.size)
        rows.forEach { r ->
            assertTrue("every row has a name: " + r.title, r.title.isNotBlank())
            assertTrue("every row has an http link: " + r.title, r.sourceUrl.startsWith("http"))
        }
        // أسماء القوانين زي ما هي في الملف، مش معاد كتابتها.
        // The law names as the file has them, not rewritten.
        assertTrue(rows.any { it.title.contains("القانون المدني") })
        assertTrue(rows.any { it.title.contains("الإجراءات الجنائية") })
    }
}
