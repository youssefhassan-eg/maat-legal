package com.maat.legal

import com.maat.legal.lawyer.fees.FeeBracket
import com.maat.legal.lawyer.fees.FeeCalculator
import com.maat.legal.lawyer.fees.FeeCap
import com.maat.legal.lawyer.fees.FeeFloor
import com.maat.legal.lawyer.fees.FeeItem
import com.maat.legal.lawyer.fees.FeeKind
import com.maat.legal.lawyer.fees.FeeOutcome
import com.maat.legal.lawyer.fees.FeeText
import com.maat.legal.lawyer.fees.FeeVariant
import com.maat.legal.lawyer.fees.ProportionalRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * حاسبة الرسوم على جدولها: النسبة المتدرجة على الجزء اللي في كل فئة، والحد الأقصى اللي بيخص القيمة،
 * والحد الأدنى، والبند المعلّم «مراجعة» مايطلعش منه رقم، والبند المستبعد مايظهرش أصلًا.
 *
 * The fees calculator on its table: the graduated rate on each bracket's own part, the cap that fits
 * the value, the floor, a row flagged review giving no number, and an excluded row never appearing.
 */
class FeeCalculatorTest {

    private val rules = ProportionalRules(
        brackets = listOf(
            FeeBracket(upTo = 250.0, percent = 2),
            FeeBracket(upTo = 2000.0, percent = 3),
            FeeBracket(upTo = 4000.0, percent = 4),
            FeeBracket(upTo = null, percent = 5)
        ),
        caps = listOf(
            FeeCap(upTo = 40000.0, cap = 1000.0),
            FeeCap(upTo = 100000.0, cap = 2000.0),
            FeeCap(upTo = 1000000.0, cap = 5000.0),
            FeeCap(upTo = null, cap = 10000.0)
        ),
        floor = FeeFloor(amount = 1.0, smallAmount = 0.5, smallUpTo = 5.0),
        bracketArticle = "م 1/1",
        capArticle = "م 9",
        floorArticle = "م 54"
    )
    private val calculator = FeeCalculator(rules)

    private fun item(
        kind: FeeKind,
        review: Boolean = false,
        amount: Double? = null,
        perExtra: Double? = null,
        variants: List<FeeVariant> = emptyList(),
        max: Double? = null
    ) = FeeItem(
        id = "F",
        title = "بند",
        kind = kind,
        amountText = "نص البند",
        minText = "—",
        maxText = "—",
        min = null,
        max = max,
        amount = amount,
        perExtra = perExtra,
        variants = variants,
        article = "م 1",
        year = "2009",
        source = "نص القانون",
        sourceShort = "قانون 126 لسنة 2009",
        sourceUrl = "",
        review = review
    )

    @Test fun theBracketsApplyToTheirOwnPartOnly() {
        // ٤٠٠٠: ٢٥٠×٢٪ + ١٧٥٠×٣٪ + ٢٠٠٠×٤٪ = ٥ + ٥٢٫٥ + ٨٠ = ١٣٧٫٥
        // 4000: 250x2% + 1750x3% + 2000x4% = 5 + 52.5 + 80 = 137.5
        val fee = calculator.percentFee(4000.0)
        assertEquals(137.5, fee.fee, 0.001)
        assertEquals(3, fee.steps.size)
        assertFalse(fee.capApplied)
        assertFalse(fee.floorApplied)
    }

    @Test fun theCapThatFitsTheValueIsApplied() {
        // ٢٥٠٠٠: ٥ + ٥٢٫٥ + ٨٠ + ٢١٠٠٠×٥٪ = ١١٨٧٫٥، والحد الأقصى لهذه القيمة ١٠٠٠.
        // 25000: 5 + 52.5 + 80 + 21000x5% = 1187.5, and the cap for this value is 1000.
        val fee = calculator.percentFee(25000.0)
        assertEquals(1187.5, fee.raw, 0.001)
        assertEquals(1000.0, fee.cap, 0.001)
        assertTrue(fee.capApplied)
        assertEquals(1000.0, fee.fee, 0.001)

        // ٥٠٠٠٠٠: الحد الأقصى ٥٠٠٠. / 500000: the cap is 5000.
        assertEquals(5000.0, calculator.percentFee(500000.0).fee, 0.001)
        assertEquals(10000.0, calculator.percentFee(2000000.0).fee, 0.001)
    }

    @Test fun theFloorIsAppliedOnASmallValue() {
        // قيمة ٥ جنيهات: ٢٪ = ٠٫١، والحد الأدنى ٥٠ قرشًا.
        // A value of 5 pounds: 2% is 0.1, and the floor is 50 piasters.
        val small = calculator.percentFee(5.0)
        assertEquals(0.5, small.fee, 0.001)
        assertTrue(small.floorApplied)

        // قيمة ١٠٠: ٢ جنيه، فوق الحد الأدنى. / A value of 100: 2 pounds, above the floor.
        val normal = calculator.percentFee(100.0)
        assertEquals(2.0, normal.fee, 0.001)
        assertFalse(normal.floorApplied)
    }

    @Test fun aReviewRowGivesNoFinalNumber() {
        val review = calculator.outcome(item(FeeKind.FIXED, review = true, amount = 200.0), 1000.0)
        assertTrue("بند المراجعة لازم يرجع مراجعة / a review row must come back as review", review is FeeOutcome.Review)
    }

    @Test fun theExcludedRowNeverComesOut() {
        assertNull(
            "البند المستبعد مايطلعش من الحاسبة / the excluded row never comes out",
            calculator.outcome(item(FeeKind.EXCLUDED), 1000.0)
        )
    }

    @Test fun aFixedAmountAndItsPerExtraAreKept() {
        val fixed = calculator.outcome(item(FeeKind.FIXED, amount = 5.0, perExtra = 1.0), null)
        assertTrue(fixed is FeeOutcome.Amount)
        fixed as FeeOutcome.Amount
        assertEquals(5.0, fixed.amount, 0.001)
        assertEquals(1.0, fixed.perExtra!!, 0.001)
    }

    @Test fun theAmountsByCaseComeWithTheirCap() {
        val choices = calculator.outcome(
            item(
                FeeKind.VARIANTS,
                variants = listOf(FeeVariant("جزئي", 0.25), FeeVariant("كلي", 0.75)),
                max = 100.0
            ),
            null
        )
        assertTrue(choices is FeeOutcome.Choices)
        choices as FeeOutcome.Choices
        assertEquals(2, choices.variants.size)
        assertEquals(100.0, choices.cap!!, 0.001)
    }

    @Test fun aPercentRowWithoutAValueAsksForOne() {
        assertTrue(calculator.outcome(item(FeeKind.PERCENT), null) is FeeOutcome.NeedsValue)
    }

    @Test fun theValueIsReadWithArabicDigitsAndRefusesWhatIsNotPositive() {
        assertEquals(25000.0, FeeText.parseValue("٢٥٠٠٠")!!, 0.001)
        assertEquals(1500.5, FeeText.parseValue("1500٫5")!!, 0.001)
        assertEquals(25000.0, FeeText.parseValue("25,000")!!, 0.001)
        assertNull("قيمة سالبة / a negative value", FeeText.parseValue("-100"))
        assertNull("قيمة فاضية / an empty value", FeeText.parseValue(""))
        assertNull("كلام مش رقم / words, not a number", FeeText.parseValue("خمسة"))
        assertNull("صفر / zero", FeeText.parseValue("0"))
    }

    @Test fun theAmountsAreWrittenInArabicDigits() {
        assertEquals("١٠٥٠", FeeText.amount(1050.0))
        assertEquals("١٣٧٫٥", FeeText.amount(137.5))
        assertEquals("٠٫٢٥", FeeText.amount(0.25))
        assertEquals("١", FeeText.amount(1.0))
    }
}
