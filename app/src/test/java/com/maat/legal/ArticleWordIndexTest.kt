package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.data.Db
import com.maat.legal.util.ArabicTextNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * بحث المواد: كل نتيجة فيها كلمة البحث فعلًا، والبحث الجزئي بيلاقي، والعدد بيساوي الصفوف.
 *
 * الفهرس نفسه (FTS4) مش بيتقاس هنا عن قصد: روبوليكتريك مابيعملش جداول FTS، فالفهرس بيغيب في التستات
 * المحلية — وده **نفس** حال أي جهاز مابيدعمش FTS4، يعني اللي بيتقاس هنا هو مسار الرجوع اللي بيشتغل
 * في الحالتين. وجود الفهرس على جهاز حقيقي بيتقاس في `ArticleWordIndexOnDeviceTest`.
 *
 * Article search: every result really contains the query word, a partial word still finds articles,
 * and the count equals the rows.
 *
 * The index itself (FTS4) is deliberately not measured here: Robolectric does not create FTS tables, so
 * the index is absent in the local suite - the very same state as a device without FTS4. What is
 * measured here is therefore the fallback path, which runs in both worlds. The index existing on a real
 * device is measured in `ArticleWordIndexOnDeviceTest`.
 */
@RunWith(RobolectricTestRunner::class)
// targetSdk في البيان ٣٦، وأقصى إصدار بيدعمه الروبوليكتريك اللي عندنا ٣٥، فالتست بيثبّت ٣٤ زي باقي
// تستات الريبو. من غير السطر ده Robolectric بيرفض يشتغل أصلًا.
// The manifest targetSdk is 36 and the Robolectric we ship supports up to 35, so the test pins 34 like
// the rest of the repo. Without it Robolectric refuses to configure at all.
@Config(sdk = [34])
class ArticleWordIndexTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Before fun seed() {
        AssetJsonLoader(ctx).seedIfNeeded()
    }

    /** كل نتيجة فيها كلمة البحث فعلًا: مفيش صفوف مخترعة. / Every row really has the word. */
    @Test fun everythingTheIndexReturnsReallyContainsTheWord() {
        val rows = Db.search(ctx).searchArticles("قانون", null, 20)
        assertTrue("البحث بيرجع نتايج / the search returns results", rows.isNotEmpty())
        rows.forEach { article ->
            val haystack = ArabicTextNormalizer.normalize(article.text + " " + article.chapter)
            assertTrue(
                "النتيجة فيها الكلمة: ${article.articleNumber} / the row contains the word",
                haystack.contains("قانون")
            )
        }
    }

    /** كلمة ناقصة الحروف مايعرفهاش الفهرس، فالبحث بيرجع للـLIKE ويلاقيها. / A partial word falls back to LIKE. */
    @Test fun aPartialWordStillFindsArticlesThroughTheFallback() {
        val rows = Db.search(ctx).searchArticles("قانو", null, 20)
        assertTrue("البحث الجزئي لسه بيلاقي / the partial word still finds articles", rows.isNotEmpty())
    }

    /**
     * العدد اللي الشاشة بتقوله بيساوي الصفوف اللي بترجع، لنفس الاستعلام: الاتنين بيستخدموا نفس
     * الاتحاد (الـLIKE + نتايج الفهرس).
     * The number the screen says equals the rows that come back for the same query: both use the same
     * union (the LIKE plus the index results).
     */
    @Test fun theCountMatchesTheRowsForTheSameQuery() {
        val store = Db.search(ctx)
        listOf("قانون", "حبس", "المادة 3").forEach { query ->
            val rows = store.searchArticles(query, null, 5000)
            assertEquals(
                "العدد زي الصفوف عند «$query» / the count equals the rows for '$query'",
                rows.size,
                store.countArticles(query, null)
            )
        }
    }
}
