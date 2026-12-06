package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.data.LegalDatabaseHelper
import com.maat.legal.model.LawDocument
import com.maat.legal.util.LawPresence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A law with no text in the app must never look like a real law: it carries its own recorded
 * notice, and a question that names it is answered with that notice — never with another law's
 * articles and never with a bare "no results".
 *
 * The two laws that had no text (the new Criminal Procedure Code 174/2025 and the Personal Status
 * Law 100/1985) now carry their articles, so the rule is kept tested with a law that has none.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LawPresenceTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    private fun law(id: String, title: String, articles: Int, status: String = "", notices:String = "") = LawDocument(
        lawId = id, lawTitle = title, hierarchyLevel = 2, hierarchyLabel = "تشريع عادي",
        lastUpdated = "", articleCount = articles, statusLine = status, notices = notices
    )

    /** عدد المواد لكل قانون كما هو مكتوب في ملفاته في الأصول، مش رقم ثابت في الاختبار. */
    /** Each law's article count as its own asset file states it, not a number fixed in the test. */
    private fun bundledCounts(): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        for (name in ctx.assets.list("laws").orEmpty()) {
            val text = ctx.assets.open("laws/$name").bufferedReader().use { it.readText() }
            val o = org.json.JSONObject(text)
            out[o.getString("law_id")] = o.optInt("total_articles", o.optJSONArray("articles")?.length() ?: 0)
        }
        return out
    }

    @Test fun everyLawInTheAppHasTextNow() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val laws = LegalDatabaseHelper.getInstance(ctx).getAllLaws()
        val bundled = bundledCounts()
        // كل قانون في الأصول لازم يكون في القاعدة بعدد مواده، ومفيش قانون في القاعدة مش في الأصول.
        // Every bundled law must be in the database with its article count, and nothing extra.
        assertEquals(bundled.size, laws.size)
        assertEquals(bundled.keys.sorted(), laws.map { it.lawId }.sorted())
        assertEquals(bundled, laws.associate { it.lawId to it.articleCount })
        assertEquals("no bundled law is empty", emptyList<String>(), laws.filter { it.articleCount == 0 }.map { it.lawId })
        assertEquals(546, laws.first { it.lawId == "eg_crimproc_174_2025" }.articleCount)
        assertEquals(7, laws.first { it.lawId == "eg_personalstatus_100_1985" }.articleCount)
    }

    @Test fun anEmptyLawIsAnsweredWithItsOwnNoticeNotWithAnotherLawsArticles() {
        val empty = law("x", "قانون تجريبي", 0, status = "نصه مش موجود في التطبيق", notices = "لا توجد مواد لهذا القانون")
        assertEquals("x", LawPresence.missingTextLaw("قانون تجريبي", listOf(empty))?.lawId)
        // A law that does have text answers to the same words: the ordinary search answers it.
        val withText = law("y", "قانون تجريبي آخر", 10)
        assertNull(LawPresence.missingTextLaw("قانون تجريبي", listOf(empty, withText)))
    }

    @Test fun namingALawThatIsInTheAppSaysNothing() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val laws = LegalDatabaseHelper.getInstance(ctx).getAllLaws()
        assertNull(LawPresence.missingTextLaw("قانون الإجراءات الجنائية الجديد", laws))
        assertNull(LawPresence.missingTextLaw("قانون العقوبات", laws))
        assertNull(LawPresence.missingTextLaw("المادة 14 قانون عقوبات", laws))
        assertNull(LawPresence.missingTextLaw("", laws))
    }

    @Test fun theTwoFilledLawsCarryTheirOwnStatusAndSource() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val laws = LegalDatabaseHelper.getInstance(ctx).getAllLaws()
        val new = laws.first { it.lawId == "eg_crimproc_174_2025" }
        assertTrue("the new code still says it is not in force yet", new.statusLine.isNotBlank())
        assertTrue("the new code has a recorded notice", new.notices.isNotBlank())
        assertTrue("the new code has a source", new.sourceUrl.isNotBlank())
        assertEquals("its text is not an official copy", 0, new.sourceOfficial)
        val old = laws.first { it.lawId == "eg_personalstatus_100_1985" }
        assertEquals(7, old.articleCount)
        assertTrue("the 1985 law has a source", old.sourceUrl.isNotBlank())
    }
}
