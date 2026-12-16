package com.maat.legal

import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.util.ArabicTextNormalizer
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * الطالب بيسأل بعاميته: «إيه شروط عقد البيع؟»، «امتى يسقط الحق في الطعن؟». كلمات السؤال دي كانت
 * بتتحسب كلمات بحث زي أي كلمة تانية، والبحث بيشترط كل الكلمات في نفس المادة، فالسؤال كله كان بيرجع
 * صفر نتيجة. الاختبار بيثبت إن الأسئلة دي بقت بتوصل، وإن كلمة قانونية زي «الشفعة» لسه بتتدور زي الأول.
 *
 * The student asks in their own Egyptian wording, and those question words used to count as search
 * words: the search wants every word in one article, so the whole question returned nothing. This
 * proves those questions reach articles now, and a legal word like «الشفعة» is still searched.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SearchColloquialTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun colloquialQuestionsReachArticles() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val db = com.maat.legal.data.Db.search(ctx)
        val questions = listOf(
            "امتى يسقط الحق في الطعن؟",
            "يعني إيه حكم نهائي؟",
            "إيه شروط عقد البيع؟",
            "إيه عقوبة السرقة؟",
            "مين المسؤول عن نفقة الطفل؟"
        )
        val empty = questions.filter { db.searchArticles(it, null, 50).isEmpty() }
        assertTrue("questions that returned nothing: $empty", empty.isEmpty())
    }

    @Test fun legalWordsAreStillSearched() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val db = com.maat.legal.data.Db.search(ctx)
        for (word in listOf("الشفعة", "التقادم")) {
            val normalized = ArabicTextNormalizer.normalize(word)
            val key = if (normalized.startsWith("ال") && normalized.length > 4) normalized.substring(2) else normalized
            val rows = db.searchArticles(word, null, 50)
            assertTrue("«$word» returned nothing", rows.isNotEmpty())
            val off = rows.filter {
                !ArabicTextNormalizer.normalize(it.text).contains(key) &&
                    !ArabicTextNormalizer.normalize(it.chapter).contains(key)
            }
            assertTrue(
                "«$word» returned articles without it: ${off.map { a -> a.lawId + " " + a.articleNumber }}",
                off.isEmpty()
            )
        }
    }
}
