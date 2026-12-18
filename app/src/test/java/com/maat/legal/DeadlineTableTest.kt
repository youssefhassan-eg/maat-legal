package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.DeadlineTable
import com.maat.legal.lawyer.deadlines.ProcedureKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * جدول المواعيد زي ما هو في الـassets: ٢٩ بندًا، ٢٣ متحقق و٦ محتاج مراجعة، عشرة ليها مدة وثلاثة
 * ميعاد مسافة وستة عشر قاعدة، وكل بند بنص قاعدته ومادته ومصدره، وأرقام المسافة من بنودها.
 *
 * The deadlines table as it sits in the assets: 29 rows, 23 verified and 6 flagged for review, ten
 * with a period, three distance rows and sixteen rules, each with its rule text, article and source,
 * and the distance numbers taken from their own rows.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DeadlineTableTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val table: DeadlineTable.Table get() = DeadlineTable.load(ctx)

    @Test fun theTableCarriesAllTwentyNineRows() {
        assertEquals(29, table.procedures.size)
        // القايمة: عشرة ليها مدة وبند معلوماتي واحد. / The list: ten with a period and one informational row.
        assertEquals(11, table.listed.size)
        assertEquals(10, table.listed.count { it.kind == ProcedureKind.PERIOD })
        assertEquals(1, table.listed.count { it.kind == ProcedureKind.INFO })
        assertEquals(3, table.procedures.count { it.kind == ProcedureKind.DISTANCE })
        assertEquals(18, table.reference.size)
    }

    @Test fun theThresholdRowIsInTheListAndCarriesNoDate() {
        // بند نصاب النقض معلوماتي: نصه ومادته بيظهروا، ومفيش تاريخ بيتحسب منه.
        // The cassation threshold row is informational: its text and article show, and no date comes
        // out of it.
        val info = table.listed.first { it.id == "D10" }
        assertEquals(ProcedureKind.INFO, info.kind)
        assertEquals(null, info.days)
        assertTrue(info.rule.contains("500000"))
        assertEquals("م 248", info.article)
    }

    @Test fun everyShortSourceIsArabicWithNoLatinLetters() {
        // اللي بيسمع مايسمعش رابط: الوصف القصير عربي بالكامل، والرابط لو موجود في خانته لوحده.
        // The listener never hears a link: the short source is Arabic only, and a link, when there is
        // one, sits in its own field.
        for (p in table.procedures) {
            assertTrue("وصف مصدر فيه حروف لاتينية / a short source with Latin: " + p.id, p.sourceShort.isNotBlank())
            assertFalse("وصف مصدر فيه حروف لاتينية / a short source with Latin: " + p.id, Regex("[A-Za-z]").containsMatchIn(p.sourceShort))
        }
    }

    @Test fun theVerifiedAndTheReviewCountsAreTheOnesInTheTable() {
        assertEquals(23, table.procedures.count { !it.review })
        assertEquals(6, table.procedures.count { it.review })
        // البنود اللي معلّمة «مراجعة» في الجدول. / The rows the table flags for review.
        assertEquals(
            setOf("D14", "D22", "D26", "D27", "D28", "D29"),
            table.procedures.filter { it.review }.map { it.id }.toSet()
        )
    }

    @Test fun everyRowCarriesItsRuleItsArticleAndItsSource() {
        for (p in table.procedures) {
            assertTrue("بند من غير نص قاعدة / a row with no rule: " + p.id, p.rule.isNotBlank())
            assertTrue("بند من غير مادة / a row with no article: " + p.id, p.article.isNotBlank())
            assertTrue("بند من غير مصدر / a row with no source: " + p.id, p.source.isNotBlank())
            assertTrue("بند من غير عنوان / a row with no title: " + p.id, p.title.isNotBlank())
        }
    }

    @Test fun everyPeriodHasADurationAndEveryRuleHasNone() {
        for (p in table.listed.filter { it.kind == ProcedureKind.PERIOD }) {
            assertTrue("بند مدة من غير مدة / a period row with no days: " + p.id, (p.days ?: 0) > 0)
        }
        // بنود المسافة ليها مدة من الجدول نفسه (١٥ لمناطق الحدود، ٦٠ للخارج)، والقواعد هي اللي بلا مدة.
        // The distance rows carry their own length from the table (15 for the border areas, 60 abroad),
        // and the rules are the ones with no period.
        for (p in table.reference.filter { it.kind == ProcedureKind.RULE }) {
            assertEquals("بند قاعدة بمدة / a rule row with days: " + p.id, null, p.days)
        }
        assertEquals(15, table.reference.first { it.id == "D19" }.days)
        assertEquals(60, table.reference.first { it.id == "D20" }.days)
        assertEquals(40, table.listed.first { it.id == "D01" }.days)
        assertEquals(15, table.listed.first { it.id == "D26" }.days)
    }

    @Test fun theDistanceNumbersComeFromTheirOwnRows() {
        val distance = table.distance!!
        assertEquals(50, distance.kmPerDay)
        assertEquals(30, distance.fractionOverKm)
        assertEquals(4, distance.maxDays)
        assertEquals(15, distance.borderDays)
        assertEquals(60, distance.abroadDays)
        assertTrue(distance.article.isNotBlank())
    }

    @Test fun theBundled2026ListCarriesItsDatesAndItsSources() {
        // القائمة الجاهزة بيانات مش كود: تاريخ لكل سطر، وسطر سند لكل قرار، ومفيش تاريخ في الكود.
        // The ready list is data, not code: a date per line, a source line per decision, no date in code.
        val lines = ctx.assets.open("deadlines/holidays-2026.txt").bufferedReader().use { it.readLines() }
        val dates = lines.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        assertEquals(21, dates.size)
        assertTrue(dates.all { it.substringBefore(",").trim().startsWith("2026-") })
        assertTrue("مفيش سند لقرار / no decision source line", lines.any { it.startsWith("# 2026-01-07") })
        // الجمعة والسبت مش في القائمة: القانون مابيسميهمش عطلة رسمية.
        // Friday and Saturday are not in the list: the law does not name them as official holidays.
        assertFalse(dates.any { it.startsWith("2026-03-06") || it.startsWith("2026-03-07") })
    }
}
