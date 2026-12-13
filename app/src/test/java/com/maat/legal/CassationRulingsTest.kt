package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.CassationRulingsStore
import com.maat.legal.data.Db
import com.maat.legal.data.MaatDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

/**
 * أحكام النقض من أول الاستيراد لآخر البحث: العدد، والنص حرفي، والبحث برقم الطعن والسنة والتصنيف
 * وكلمة في النص، والحكم المشترك، والحكم اللي من غير تصنيف.
 *
 * The Cassation rulings from the import to the search: the count, the verbatim text, searching by
 * appeal number, year, classification and a word in the text, the joint rulings, and the one
 * ruling with no classification.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CassationRulingsTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val store: CassationRulingsStore get() = Db.rulings(ctx)

    /** اسم ملف للاختبار ده لوحده، فمفيش اختبار بيشوف بيانات اختبار تاني. */
    /** A database file for this test alone, so no test sees another test's data. */
    private fun dbName(): String = com.maat.legal.data.maatDatabaseFileName ?: MaatDatabase.DB_NAME

    private fun resetDatabaseSingletons() {
        val g = MaatDatabase::class.java.getDeclaredField("instance")
        g.isAccessible = true
        (g.get(null) as? MaatDatabase)?.close()
        g.set(null, null)
        Db.reset()
    }

    @Before fun freshDatabase() {
        com.maat.legal.util.AppExecutors.drain()
        com.maat.legal.data.maatDatabaseFileName =
            "maat_rulings_" + UUID.randomUUID().toString().replace("-", "") + ".db"
        resetDatabaseSingletons()
        ctx.deleteDatabase(dbName())
    }

    @After fun cleanUp() {
        com.maat.legal.util.AppExecutors.drain()
        val name = dbName()
        resetDatabaseSingletons()
        ctx.deleteDatabase(name)
        com.maat.legal.data.maatDatabaseFileName = null
    }

    /** الاستيراد مرة واحدة بس: النداء التاني بيلاقي الجدول كامل وما بيعملش حاجة. */
    /** The import runs once: the second call finds the table complete and does nothing. */
    @Test fun theImportStoresEveryRulingOnce() {
        assertEquals(1135, store.importIfNeeded())
        assertEquals(1135, store.count())
        assertTrue(store.isImported())
        assertEquals("a second import does nothing", 0, store.importIfNeeded())
        assertEquals(1135, store.count())
    }

    /** النص المخزّن هو نص الملف حرفيًا، من غير أي تعديل. */
    /** The stored text is the file's text verbatim, with nothing changed. */
    @Test fun theStoredTextIsTheFilesTextVerbatim() {
        store.importIfNeeded()
        val id = store.search("309").firstOrNull { it.appealNumber == "309" }?.id
        assertNotNull("the ruling of appeal 309 is stored", id)
        val ruling = store.byId(id!!)
        assertNotNull(ruling)
        assertEquals("الطعن رقم 309 لسنة 60", ruling!!.title.substringBefore(" بتاريخ"))
        assertTrue("the text keeps the session line as published", ruling.text.startsWith("جلسة 8 من مايو سنة 1991"))
        assertEquals("https://www.mksegypt.org/ar/court-of-cassation-rulings/21623", ruling.sourceUrl)
        assertEquals(listOf("حقوق اجتماعية وثقافية"), ruling.classifications)
    }

    @Test fun theSearchFindsByAppealNumberAndYear() {
        store.importIfNeeded()
        assertTrue("by appeal number", store.search("309").any { it.appealNumber == "309" })
        assertTrue("by judicial year", store.search("94").any { it.judicialYear == "94" })
        assertEquals("a number that is not there finds nothing", 0, store.search("999999").size)
    }

    @Test fun theSearchFindsByClassification() {
        store.importIfNeeded()
        val results = store.search("حقوق اقتصادية")
        assertTrue("classification search returns rulings", results.isNotEmpty())
        assertTrue(
            "every result carries that classification",
            results.all { it.classifications.contains("حقوق اقتصادية") }
        )
    }

    /** كلمة من نص حكم بترجّع نفس الحكم، من غير ما نكتب الكلمة في الاختبار. */
    /** A word from a ruling's own text finds that ruling, without the word being written in the test. */
    @Test fun aWordFromTheTextFindsItsRuling() {
        store.importIfNeeded()
        val sample = store.newest().first()
        val ruling = store.byId(sample.id)!!
        val word = Regex("[\\p{L}]{6,}").findAll(ruling.text).map { it.value }.first { it !in STOP_WORDS }
        assertTrue(
            "searching a word from the text finds the ruling: $word",
            store.search(word).any { it.id == sample.id }
        )
    }

    /** ١٢ مجموعة مشتركة (٢٥ سجل) بتفضل زي ما هي، والفتح بيورّي الطعون التانية اللي بنفس النص. */
    /** The 12 joint groups (25 records) stay as they are, and opening one shows the other appeals. */
    @Test fun theJointRulingsStayAsTheyAre() {
        store.importIfNeeded()
        val joint = store.newest().filter { it.jointGroup != null }
        assertEquals(25, joint.size)
        assertEquals(12, joint.mapNotNull { it.jointGroup }.distinct().size)
        val first = joint.first()
        val siblings = store.siblingsOf(first.id, first.jointGroup!!)
        assertTrue("the group has more than one record", siblings.isNotEmpty())
        assertTrue("the sibling carries the same group", siblings.all { it.jointGroup == first.jointGroup })
    }

    /** الحكم ٢٢٤٦٧ مالوش تصنيف في المصدر، وبيتعرض كده مش بتصنيف مخترع. */
    /** Ruling 22467 has no classification at the source, and it shows as such, not with an invented one. */
    @Test fun theOneRulingWithoutAClassificationIsNotGivenOne() {
        store.importIfNeeded()
        val id = store.search("8535").firstOrNull { it.appealNumber == "8535" }?.id
        assertNotNull("the ruling of appeal 8535 is stored", id)
        val ruling = store.byId(id!!)
        assertNotNull(ruling)
        assertEquals("22467", ruling!!.sourceId)
        assertTrue("no classification was invented for it", ruling.classifications.isEmpty())
        assertFalse("its text is still there", ruling.text.isBlank())
    }

    private companion object {
        /** كلمات بتتكرر في كل حكم، فالبحث عنها مالوش معنى. / Words in every ruling, so searching them proves nothing. */
        val STOP_WORDS = setOf("المحكمة", "الطعن", "الطاعن", "المطعون", "بعد", "حيث", "لما", "وذلك", "التي", "الذي")
    }
}
