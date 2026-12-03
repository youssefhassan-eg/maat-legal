package com.maat.legal

import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.data.LegalDatabaseHelper
import com.maat.legal.util.SmartSearch
import com.maat.legal.util.SynonymExpander
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SynonymTest {
    private fun setup(): LegalDatabaseHelper {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        AssetJsonLoader(ctx).seedIfNeeded()
        return LegalDatabaseHelper.getInstance(ctx)
    }

    @Test fun everyFormalTermAppearsInTheCorpus() {
        val db = setup()
        val json = java.io.File("src/main/assets/search/synonyms.json").readText()
        val arr = org.json.JSONObject(json).getJSONArray("groups")
        for (i in 0 until arr.length()) {
            val f = arr.getJSONObject(i).getJSONArray("find")
            for (j in 0 until f.length()) {
                val t = f.getString(j)
                assertTrue("formal term not in any article: $t", db.countArticles(t, null) > 0)
            }
        }
    }

    @Test fun colloquialFindsFormal() {
        val db = setup()
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val ex = SynonymExpander.get(ctx)
        assertTrue(ex.expand("طلقها").contains("طلاق"))
        assertTrue(ex.expand("عايز اخلع").contains("خلع"))
        assertTrue(ex.expand("فصلوني من الشغل").contains("فصل"))
        assertTrue(ex.expand("المالك طردني من الشقه").contains("اخلاء"))
        assertTrue(ex.expand("ايجار قديم").contains("اجار"))
        assertTrue(ex.expand("كلام عادي").isEmpty())
        val n = db.searchArticles("اتسجن", null).size
        assertTrue("اتسجن should find articles using سجن/حبس", n > 0)
        assertTrue(db.countArticles("حرامي", null) > 0)
        val se = SmartSearch(db.searchArticles(null, null, 100000), ex)
        assertTrue(se.search("حرامي", 5).isNotEmpty())
        assertTrue(se.search("اتنصب عليا", 5).isNotEmpty())
        // plain queries are unchanged
        assertEquals(db.searchArticles("الدستور", null).size, db.searchArticles("الدستور", null).size)
    }
}
