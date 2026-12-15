package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.util.ArabicTextNormalizer
import com.maat.legal.util.TextLocale
import org.junit.Assert.assertNull
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * قسم «قانون دولي / معاهدات»: كل وثيقة فيه بتحمل مصدرها ولافتة أجزائها، ومفيش رقم جزء متكرر
 * جوه الوثيقة نفسها. واللافتة المكتوبة (الديباجة، البند أ، المادة الأولى من الملحق الأول) بتتعرض
 * زي ما هي من غير ما تتقدمها كلمة «المادة».
 *
 * The international-law section: every document carries its source and the label of each part, no
 * part number repeats inside one document, and a written label is shown as it is without "المادة"
 * being put in front of it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IntlSectionTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val section = "قانون دولي / معاهدات"

    private fun documents(): List<JSONObject> {
        val out = ArrayList<JSONObject>()
        for (name in ctx.assets.list("laws").orEmpty()) {
            val o = JSONObject(ctx.assets.open("laws/$name").bufferedReader().use { it.readText() })
            if (o.optString("section") == section) out.add(o)
        }
        return out
    }

    @Test fun theSectionHasItsDocuments() {
        val docs = documents()
        assertTrue("the international section has documents", docs.size >= 5)
        docs.forEach { d ->
            assertEquals(13, d.optInt("section_order"))
            assertTrue("source is https: " + d.optString("law_id"), d.optString("source_url").startsWith("https://"))
            assertTrue("verification is written: " + d.optString("law_id"), d.optString("verification").isNotBlank())
            val arts = d.optJSONArray("articles") ?: JSONArray()
            assertTrue("articles present: " + d.optString("law_id"), arts.length() > 0)
            assertEquals(d.optInt("total_articles"), arts.length())
            val numbers = HashSet<String>()
            for (i in 0 until arts.length()) {
                val a = arts.getJSONObject(i)
                val n = a.getString("article_number")
                assertTrue("no repeated part number in " + d.optString("law_id") + ": " + n, numbers.add(n))
                assertTrue("part has text: " + n, a.getString("text").isNotBlank())
            }
        }
    }

    @Test fun writtenLabelsAreShownAsTheyAre() {
        assertEquals("المادة 53", ArabicTextNormalizer.formatArticleNumber("53"))
        // الأرقام الهندية بتفضل زي ما هي: الدالة مابتحوّلش أرقام.
        // Arabic-Indic digits stay as they are: the function does not convert digits.
        assertEquals("المادة ٥٣", ArabicTextNormalizer.formatArticleNumber("٥٣"))
        assertEquals("المادة 53 مكرر", ArabicTextNormalizer.formatArticleNumber("53 مكرر"))
        assertEquals("المادة 53", ArabicTextNormalizer.formatArticleNumber("المادة 53"))
        assertEquals("مادة الإصدار 1", ArabicTextNormalizer.formatArticleNumber("إصدار 1"))
        assertEquals("مادة الإصدار 1", ArabicTextNormalizer.formatArticleNumber("إصدار-1"))
        assertEquals("مادة الإصدار 10", ArabicTextNormalizer.formatArticleNumber("إصدار-10"))
        assertEquals("الديباجة", ArabicTextNormalizer.formatArticleNumber("الديباجة"))
        assertEquals("البند أ", ArabicTextNormalizer.formatArticleNumber("البند أ"))
        assertEquals("المادة الأولى من الملحق الأول", ArabicTextNormalizer.formatArticleNumber("المادة الأولى من الملحق الأول"))
    }

    @Test fun theSourcesPageCarriesTheNewDocuments() {
        val text = ctx.assets.open("sources/content_sources.json").bufferedReader().use { it.readText() }
        val arr = JSONArray(text)
        val inSection = (0 until arr.length()).map { arr.getJSONObject(it) }
            .filter { it.optString("section") == section }
        assertTrue("the section has its sources", inSection.size >= 5)
        inSection.forEach { r ->
            assertTrue("a source link: " + r.optString("title"), r.optString("source").startsWith("https://"))
        }
        assertTrue(inSection.any { it.optString("title").contains("معاهدة السلام بين جمهورية مصر العربية") })
    }

    @Test fun theOfficialEnglishCampDavidTextsAreInTheSection() {
        val en = documents().filter { it.optString("source_url").contains("treaties.un.org") }
        assertEquals(2, en.size)
        en.forEach { d ->
            assertTrue(
                "the source is the United Nations file: " + d.optString("law_id"),
                d.optString("source_url").startsWith("https://treaties.un.org/")
            )
            assertTrue(
                "the title says it is the official English text: " + d.optString("law_id"),
                d.optString("law_title").contains("النص الرسمي بالإنجليزية")
            )
        }
    }

    @Test fun anEnglishTextIsMarkedForAnEnglishReader() {
        assertEquals(java.util.Locale.ENGLISH, TextLocale.forText("The state of war between the Parties will be terminated."))
        assertNull("Arabic text keeps the device language", TextLocale.forText("تنتهي حالة الحرب بين الطرفين"))
        assertNull(TextLocale.forText(""))
    }
}
