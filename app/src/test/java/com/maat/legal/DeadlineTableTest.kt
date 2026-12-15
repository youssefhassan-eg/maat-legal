package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.DeadlineTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * جدول المواعيد زي ما هو في الـassets: ٨ إجراءات متحققة، وكل واحد بنص مادته ومصدره، والمعارضة على
 * الحكم الغيابي مش في الحاسبة لأنها في قسم غير المتحقق، والخلافات بتظهر مع الإجراء.
 *
 * The deadlines table as it sits in the assets: eight verified procedures, each with its article text
 * and source, the objection to an absent judgment is not in the calculator because it sits in the
 * unverified section, and the disagreements come with the procedure.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DeadlineTableTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val table: DeadlineTable.Table get() = DeadlineTable.load(ctx)

    @Test fun theTableCarriesTheEightProcedures() {
        assertEquals(8, table.procedures.size)
        val ids = table.procedures.map { it.id }.toSet()
        assertEquals(
            setOf(
                "civil_appeal", "urgent_appeal", "public_prosecutor_appeal", "absent_judgment_appeal",
                "cassation", "retrial", "payment_order_objection", "final_judgment_appeal"
            ),
            ids
        )
    }

    @Test fun everyProcedureHasItsArticleAndItsSource() {
        for (p in table.procedures) {
            assertTrue("إجراء من غير نص مادة / a procedure with no article: " + p.id, p.article.isNotBlank())
            assertTrue("إجراء من غير مصدر / a procedure with no source: " + p.id, p.source.isNotBlank())
            assertTrue("إجراء من غير مدة / a procedure with no period: " + p.id, p.days > 0)
        }
    }

    @Test fun theUnverifiedObjectionIsNotInTheCalculator() {
        // المعارضة على الحكم الغيابي في قسم غير المتحقق، ومابتدخلش الحاسبة قبل تأكيدها.
        // The objection to an absent judgment is in the unverified section and does not enter the
        // calculator before it is confirmed.
        assertFalse(table.procedures.any { it.id.contains("objection") && it.id != "payment_order_objection" })
        assertFalse(table.procedures.any { it.title.contains("المعارضة") })
        assertTrue(table.unverified.any { it.contains("المعارضة") })
    }

    @Test fun theCassationProcedureCarriesItsDisagreement() {
        val cassation = table.procedures.first { it.id == "cassation" }
        assertTrue("خلاف النصاب مش ظاهر / the threshold disagreement is missing", cassation.disagreement.isNotBlank())
        assertEquals(60, cassation.days)
    }

    @Test fun theRulesAndTheUnverifiedListAreBothThere() {
        assertEquals(6, table.rules.size)
        assertTrue(table.rules.containsKey("extension_article"))
        assertTrue(table.rules.containsKey("weekend_article"))
        assertEquals(4, table.unverified.size)
    }

    @Test fun theBundled2026ListCarriesItsTwentyOneDatesAndItsSources() {
        // القائمة الجاهزة بيانات مش كود: ٢١ تاريخ، وسطر سند لكل واحد، ومفيش تاريخ بيتثبت في الكود.
        // The ready list is data, not code: 21 dates, a source line for each, and no date hard-coded.
        val lines = ctx.assets.open("deadlines/holidays-2026.txt").bufferedReader().use { it.readLines() }
        val dates = lines.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        assertEquals(21, dates.size)
        assertTrue("تاريخ مش بالشكل / a date not in shape: " + dates.first(), dates.all { it.substringBefore(",").trim().startsWith("2026-") })
        assertTrue("مفيش سند لقرار / no decision source line", lines.any { it.startsWith("# 2026-01-07") })
        // الجمعة والسبت مش في القائمة: القانون مابيسميهمش عطلة رسمية.
        // Friday and Saturday are not in the list: the law does not name them as official holidays.
        assertFalse(dates.any { it.startsWith("2026-03-06") || it.startsWith("2026-03-07") })
    }

    @Test fun theProceduresThatStartAtServiceSaySo() {
        assertTrue(table.procedures.first { it.id == "absent_judgment_appeal" }.startsAtService)
        assertTrue(table.procedures.first { it.id == "payment_order_objection" }.startsAtService)
        assertFalse(table.procedures.first { it.id == "civil_appeal" }.startsAtService)
    }
}
