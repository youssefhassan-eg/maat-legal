package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.FeeTable
import com.maat.legal.lawyer.fees.FeeKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * جدول الرسوم زي ما هو في الـassets: ٢٦ بندًا، ٢٢ متحقق و٣ محتاج مراجعة وواحد مستبعد، والبند
 * المستبعد مش في قايمة الشاشة ولا في قواعدها، وأرقام النسبة المتدرجة والحدود من بنودها.
 *
 * The fees table as it sits in the assets: 26 rows, 22 verified, 3 flagged for review and one
 * excluded; the excluded row is in neither the screen's list nor its rules, and the bracket and limit
 * numbers come from their own rows.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FeeTableTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val table: FeeTable.Table get() = FeeTable.load(ctx)

    @Test fun theTableCarriesAllTwentySixRows() {
        assertEquals(26, table.items.size)
        assertEquals(22, table.items.count { !it.review && it.kind != FeeKind.EXCLUDED })
        assertEquals(3, table.items.count { it.review })
        assertEquals(1, table.items.count { it.kind == FeeKind.EXCLUDED })
    }

    @Test fun theExcludedRowIsInNeitherTheListNorTheRules() {
        // رسوم الخدمات المميكنة مستبعدة بقرار المالك: مفيش خانة ومفيش تقدير.
        // The electronic-services fees are excluded by the owner's decision: no field and no estimate.
        val excluded = table.items.first { it.kind == FeeKind.EXCLUDED }
        assertEquals("F25", excluded.id)
        assertFalse(table.listed.any { it.id == "F25" })
        assertFalse(table.reference.any { it.id == "F25" })
        assertFalse(table.listed.any { it.title.contains("المميكنة") })
        assertFalse(table.reference.any { it.title.contains("المميكنة") })
    }

    @Test fun theListedRowsAreTheOnesThatGiveAnAmountOrAReview() {
        // ١٤ بندًا في القايمة: نسبتا الدعوى والاستئناف، وستة مبالغ ثابتة (منهم التماس إعادة النظر
        // اللي قيمته مش متحققة فبيظهر مراجعة)، وخمسة بحسب الحالة، وخانة يدخلها المحامي.
        // 14 rows in the list: the two rates, six fixed amounts (one of them the retrial fee, whose
        // value is not verified, so it shows as review), five by-case amounts, and the manual box.
        assertEquals(14, table.listed.size)
        assertEquals(2, table.listed.count { it.kind == FeeKind.PERCENT })
        assertEquals(6, table.listed.count { it.kind == FeeKind.FIXED })
        assertEquals(5, table.listed.count { it.kind == FeeKind.VARIANTS })
        assertEquals(1, table.listed.count { it.kind == FeeKind.MANUAL })
        assertEquals("F11", table.listed.first { it.kind == FeeKind.FIXED && it.amount == null }.id)
        assertEquals(11, table.reference.size)
    }

    @Test fun theReviewRowsAreTheOnesTheTableFlags() {
        assertEquals(setOf("F11", "F12", "F26"), table.items.filter { it.review }.map { it.id }.toSet())
    }

    @Test fun theProportionalNumbersComeFromTheirOwnRows() {
        val rules = table.rules!!
        assertEquals(4, rules.brackets.size)
        assertEquals(2, rules.brackets.first().percent)
        assertEquals(250.0, rules.brackets.first().upTo!!, 0.001)
        assertEquals(5, rules.brackets.last().percent)
        assertEquals(4, rules.caps.size)
        assertEquals(1000.0, rules.caps.first().cap, 0.001)
        assertEquals(10000.0, rules.caps.last().cap, 0.001)
        assertEquals(1.0, rules.floor.amount, 0.001)
        assertEquals(0.5, rules.floor.smallAmount, 0.001)
        assertEquals(5.0, rules.floor.smallUpTo, 0.001)
        assertEquals("م 1/1", rules.bracketArticle)
        assertEquals("م 9", rules.capArticle)
        assertEquals("م 54", rules.floorArticle)
    }

    @Test fun theFixedAmountsAndTheByCaseAmountsAreTheOnesInTheTable() {
        assertEquals(75.0, table.listed.first { it.id == "F09" }.amount!!, 0.001)
        assertEquals(40.0, table.listed.first { it.id == "F10" }.amount!!, 0.001)
        assertEquals(5.0, table.listed.first { it.id == "F20" }.amount!!, 0.001)
        assertEquals(1.0, table.listed.first { it.id == "F20" }.perExtra!!, 0.001)
        assertEquals(4, table.listed.first { it.id == "F04" }.variants.size)
        assertEquals(3, table.listed.first { it.id == "F06" }.variants.size)
        assertEquals(0.25, table.listed.first { it.id == "F21" }.variants.first().amount, 0.001)
        assertEquals(100.0, table.listed.first { it.id == "F21" }.max!!, 0.001)
    }

    @Test fun everyShortSourceIsArabicWithNoLatinLetters() {
        // الوصف القصير بيتقال، فمافيهوش أي حرف لاتيني ولا رابط. / The short source is spoken, so it has
        // no Latin letter and no link.
        for (item in table.items) {
            assertTrue("وصف مصدر فاضي / an empty short source: " + item.id, item.sourceShort.isNotBlank())
            assertFalse(
                "وصف مصدر فيه حروف لاتينية / a short source with Latin: " + item.id,
                Regex("[A-Za-z]").containsMatchIn(item.sourceShort)
            )
        }
    }

    @Test fun theClaimRowHasNoCapOfItsOwnAndItsOwnArticle() {
        // F01: المادة ١/١ وسنة ١٩٤٤ معدلة ١٩٦٤، ومفيش حد أقصى خاص بيه.
        // F01: article 1/1, the year 1944 amended 1964, and no cap of its own.
        val claim = table.items.first { it.id == "F01" }
        assertEquals("م 1/1", claim.article)
        assertEquals("1944، معدلة 1964", claim.year)
        assertEquals(null, claim.max)
        assertEquals(null, claim.min)
    }

    @Test fun everyRowCarriesItsTextAndItsSource() {
        for (item in table.items) {
            assertTrue("بند من غير نص / a row with no text: " + item.id, item.amountText.isNotBlank())
            assertTrue("بند من غير مصدر / a row with no source: " + item.id, item.source.isNotBlank())
            assertTrue("بند من غير عنوان / a row with no title: " + item.id, item.title.isNotBlank())
        }
    }
}
