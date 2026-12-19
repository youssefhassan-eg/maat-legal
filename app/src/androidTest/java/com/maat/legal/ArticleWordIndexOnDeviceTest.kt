package com.maat.legal

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.data.Db
import com.maat.legal.data.MaatDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * فهرس كلمات المواد على جهاز حقيقي: بيتعمل مع الزرع، وفيه سطر لكل مادة، والبحث بيرجع نتايج.
 *
 * ليه على جهاز مش في التستات المحلية: روبوليكتريك مابيعملش جداول FTS، فالفهرس بيغيب هناك وبيتقاس
 * مسار الرجوع بس. على الجهاز الفهرس موجود فعلًا، وده المكان الوحيد اللي ينفع نتأكد فيه إنه اتبنى.
 *
 * The article word index on a real device: it is created with the seed, it has one row per article,
 * and search returns results.
 *
 * Why on a device and not in the local suite: Robolectric does not create FTS tables, so the index is
 * absent there and only the fallback path is measured. On a device the index really exists, and that is
 * the only place where its build can be confirmed.
 */
@RunWith(AndroidJUnit4::class)
class ArticleWordIndexOnDeviceTest {

    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun seed() {
        AssetJsonLoader(ctx).seedIfNeeded()
    }

    private fun count(sql: String): Int =
        MaatDatabase.getInstance(ctx).readableDatabase.rawQuery(sql, null).use { if (it.moveToFirst()) it.getInt(0) else 0 }

    /** الفهرس موجود وفيه سطر لكل مادة. / The index exists with one row per article. */
    @Test fun theWordIndexIsBuiltWithTheSeed() {
        val articles = count("SELECT count(*) FROM articles")
        assertTrue("فيه مواد بعد الزرع / the seed wrote articles", articles > 0)
        assertEquals(
            "الفهرس فيه قد المواد / the index has one row per article",
            articles,
            count("SELECT count(*) FROM articles_fts")
        )
    }

    /** البحث بيرجع نتايج على الجهاز، سواء الفهرس شغال أو رجع للـLIKE. / Search works either way. */
    @Test fun aTermQueryReturnsResults() {
        assertTrue(Db.search(ctx).searchArticles("قانون", null, 20).isNotEmpty())
    }
}
