package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.data.Db
import com.maat.legal.data.MaatDatabase
import com.maat.legal.util.ArabicTextNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * فهرس كلمات المواد: بيتبني مع الزرع، وكل اللي بيرجّعه موجود فعلًا في المواد، والبحث الجزئي اللي
 * الفهرس مايعرفهوش بيرجع للـLIKE بدل ما الشاشة تفضل فاضية.
 *
 * The article word index: built with the seed, everything it returns really is in the articles, and a
 * partial word the index cannot match falls back to LIKE instead of leaving the screen empty.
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

    private fun count(sql: String): Int =
        MaatDatabase.getInstance(ctx).readableDatabase.rawQuery(sql, null).use { if (it.moveToFirst()) it.getInt(0) else 0 }

    /** الفهرس اتبنى مع الزرع، وفيه سطر لكل مادة. / The index is built with the seed, one row per article. */
    @Test fun theWordIndexIsBuiltWithTheSeed() {
        assertEquals(
            "الفهرس فيه قد المواد / the index has one row per article",
            count("SELECT count(*) FROM articles"),
            count("SELECT count(*) FROM articles_fts")
        )
    }

    /** كل نتيجة من الفهرس فيها كلمة البحث فعلًا: مفيش صفوف مخترعة. / Every row really has the word. */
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
