package com.maat.legal

import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.data.LegalDatabaseHelper
import com.maat.legal.util.SmartSearch
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SmartSearchTest {
    @Test fun rankingOnRealCorpus() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        AssetJsonLoader(ctx).seedIfNeeded()
        val all = LegalDatabaseHelper.getInstance(ctx).searchArticles(null, null, 100000)
        val se = SmartSearch(all)
        val qs = listOf("ما هي شروط الترشح لرئاسة الجمهورية", "حرية الرأي والتعبير", "مدة ولاية رئيس الجمهورية",
            "حق الملكية الخاصة", "التقادم المسقط للالتزام", "عقد البيع وتسليم المبيع", "الإيجار", "المسؤولية عن الفعل الضار",
            "المادة 150 مكرر", "١٥٠ مكرر", "150", "المادة 53", "الدستور المساواة امام القانون", "ظظظظ", "في من على", "اهلية التعاقد", "بطلان العقد")
        val sb = StringBuilder()
        for (q in qs) {
            val r = se.search(q, 5)
            sb.append("Q: $q -> ${r.size}\n")
            r.forEach { sb.append("   ${"%.1f".format(it.score)} | ${it.article.lawTitle} | ${it.article.displayNumber} | ${it.article.text.take(60).replace("\n"," ")}\n") }
        }
        java.io.File("/tmp/smart_report.txt").writeText(sb.toString())
        assertEquals("150 مكرر", se.search("المادة 150 مكرر").first().article.articleNumber)
        assertEquals("150 مكرر", se.search("١٥٠ مكرر").first().article.articleNumber)
        assertEquals("53", se.search("المادة 53").first().article.articleNumber)
        assertTrue(se.search("ظظظظ").isEmpty())
        assertTrue(se.search("في من على").isEmpty())
    }
    @Test fun normalizationAndStemming() {
        assertEquals(SmartSearch.stem("المحكمة"), SmartSearch.stem("محكمة"))
        assertEquals(SmartSearch.stem("والمحاكم"), SmartSearch.stem("المحاكم"))
        assertEquals("بيت", SmartSearch.stem("بيت"))
        assertEquals("ملك", SmartSearch.stem("ملك"))
        assertEquals(SmartSearch.terms("الإيجار"), SmartSearch.terms("ايجار"))
    }
}
