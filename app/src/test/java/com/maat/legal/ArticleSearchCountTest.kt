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
 * البحث والعدّ من شرط واحد: العدد اللي الشاشة بتقوله بيساوي الصفوف اللي بترجع، وكل نتيجة فيها كلمة
 * البحث فعلًا، والبحث الجزئي بيلاقي.
 *
 * قبل التوحيد كان في نسختين من شرط البحث، وواحدة منهم مابتعرفش حالة «رقم مادة مع قانون»، فكان العدد
 * يطلع ١٩٨٩ والصفوف ١٤٩٧ في «المادة 3».
 *
 * Search and count from one filter: the number the screen says equals the rows that come back, every
 * result really contains the query word, and a partial word still finds articles.
 *
 * Before the unification there were two copies of the search filter, and one of them did not handle the
 * "article number with a law" case, so the count came out 1989 while the rows were 1497 for «المادة 3».
 */
@RunWith(RobolectricTestRunner::class)
// targetSdk في البيان ٣٦، وأقصى إصدار بيدعمه الروبوليكتريك اللي عندنا ٣٥، فالتست بيثبّت ٣٤ زي باقي
// تستات الريبو. من غير السطر ده Robolectric بيرفض يشتغل أصلًا.
// The manifest targetSdk is 36 and the Robolectric we ship supports up to 35, so the test pins 34 like
// the rest of the repo. Without it Robolectric refuses to configure at all.
@Config(sdk = [34])
class ArticleSearchCountTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Before fun seed() {
        AssetJsonLoader(ctx).seedIfNeeded()
    }

    /**
     * العدد اللي الشاشة بتقوله بيساوي الصفوف اللي بترجع، لنفس الاستعلام — بما فيهم استعلام بيروح على
     * مادة بالرقم مع اسم قانون، وده اللي كان بيفرق.
     * The number the screen says equals the rows that come back for the same query - including a query
     * that goes straight to an article number with a law name, which is the case that used to differ.
     */
    @Test fun theCountMatchesTheRowsForTheSameQuery() {
        val store = Db.search(ctx)
        listOf("قانون", "حبس", "المادة 3", "المادة 41 قانون عقوبات").forEach { query ->
            val rows = store.searchArticles(query, null, 5000)
            assertEquals(
                "العدد زي الصفوف عند «$query» / the count equals the rows for '$query'",
                rows.size,
                store.countArticles(query, null)
            )
        }
    }

    /** كل نتيجة فيها كلمة البحث فعلًا: مفيش صفوف مخترعة. / Every row really has the word. */
    @Test fun everythingTheSearchReturnsReallyContainsTheWord() {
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

    /** كلمة ناقصة الحروف لسه بتلاقي: البحث الجزئي اللي العربي محتاجه. / A partial word still finds. */
    @Test fun aPartialWordStillFindsArticles() {
        assertTrue(Db.search(ctx).searchArticles("قانو", null, 20).isNotEmpty())
    }
}
