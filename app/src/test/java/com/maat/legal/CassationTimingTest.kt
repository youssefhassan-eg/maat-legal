package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.CassationRulingsStore
import com.maat.legal.data.Db
import com.maat.legal.data.MaatDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

/**
 * أرقام الوقت اللي شاشة السوابق بتاخدها، مطبوعة في لوج الـCI.
 *
 * **مهم:** دي أرقام **بيئة الاختبار** (نواة واحدة، JVM، روبوليكتريك، بلا جهاز)، مش أرقام تليفون
 * حقيقي. قيمتها إنها بتقول إذا كان فيه مشكلة كبيرة (استيراد بياخد دقايق، أو استعلام بيرجع بعد
 * ثواني) وبتدي رقم نقارن بيه بعد أي تغيير. مش قياس أداء دقيق.
 *
 * The timings the case-law screen costs, printed into the CI log.
 *
 * **Important:** these are **test-environment** numbers (one core, a JVM, Robolectric, no device),
 * not a real phone's numbers. Their value is telling whether something is badly wrong (an import
 * that takes minutes, a query that answers after seconds) and giving a number to compare against
 * after any change. They are not a precise performance measurement.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CassationTimingTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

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
        com.maat.legal.data.maatDatabaseFileName = "maat_timing_" + UUID.randomUUID().toString().replace("-", "") + ".db"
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

    @Test fun theCasesScreenCostsArePrintedForTheCiLog() {
        val store: CassationRulingsStore = Db.rulings(ctx)

        val importStarted = System.currentTimeMillis()
        val imported = store.importIfNeeded()
        val importMs = System.currentTimeMillis() - importStarted

        val listStarted = System.currentTimeMillis()
        val all = store.search("")
        val listMs = System.currentTimeMillis() - listStarted

        // كلمة موجودة في أغلب الأحكام: أسوأ حالة للبحث في النص.
        // A word in most rulings: the worst case for a text search.
        val searchStarted = System.currentTimeMillis()
        val byText = store.search("المحكمة")
        val searchMs = System.currentTimeMillis() - searchStarted

        val numberStarted = System.currentTimeMillis()
        val byNumber = store.search("309")
        val numberMs = System.currentTimeMillis() - numberStarted

        println(
            "CASES_TIMING import_ms=$importMs list_ms=$listMs text_search_ms=$searchMs " +
                "number_search_ms=$numberMs imported=$imported list_rows=${all.size} " +
                "text_rows=${byText.size} number_rows=${byNumber.size}"
        )

        // الفحص على البيانات مش على الوقت: الأرقام بتتطبع للمراجعة، والوقت بيتغير مع جهاز الـCI.
        // The assertions are about the data, not the time: the numbers are printed for review, and
        // the time moves with the CI machine.
        assertEquals("the import stored every ruling", 1135, imported)
        assertEquals("the list holds every ruling", 1135, all.size)
        assertTrue("a common word finds rulings", byText.isNotEmpty())
        assertTrue("the appeal number finds its ruling", byNumber.any { it.appealNumber == "309" })
    }
}
