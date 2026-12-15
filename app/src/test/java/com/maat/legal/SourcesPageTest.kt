package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.ui.SourcesActivity
import org.json.JSONArray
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
        // عدد الصفوف زي ما هو في ملف المصادر نفسه، مش رقم ثابت في الاختبار.
        // As many rows as the sources file itself holds, not a number fixed in the test.
        val expected = JSONArray(
            ApplicationProvider.getApplicationContext<Context>().assets
                .open("sources/content_sources.json").bufferedReader().use { it.readText() }
        ).length()
        assertEquals(expected, rows.size)
        // العدد مش ممكن ينزل تحت الـ٤٠ اللي في الملف النهارده، حتى لو المقارنة بقت بالملف نفسه.
        // The count can never fall below the 40 the file holds today, even with the file-based comparison.
        assertTrue("rows are not fewer than the file today: " + rows.size, rows.size >= 40)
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
