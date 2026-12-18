package com.maat.legal

import com.maat.legal.lawyer.deadlines.CivilDates
import com.maat.legal.lawyer.deadlines.DeadlineCalculator
import com.maat.legal.lawyer.deadlines.DistanceRules
import com.maat.legal.lawyer.deadlines.Procedure
import com.maat.legal.lawyer.deadlines.ProcedureKind
import com.maat.legal.lawyer.deadlines.Residence
import com.maat.legal.lawyer.deadlines.ReviewReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * حاسبة المواعيد على قواعد الجدول: الأيام التقويمية، ويوم الصدور مش محسوب، والعطلة في وسط المدة
 * مابتغيرش حاجة، والامتداد بس لما آخر يوم يقع في عطلة، وأيام المسافة بحدودها، والمدخل الغلط مابيكسرش
 * حاجة.
 *
 * The deadline calculator on the table's rules: calendar days, the day of issuance not counted, a
 * holiday in the middle changing nothing, the extension only when the last day itself falls on a
 * holiday, the distance days with their limits, and bad input breaking nothing.
 */
class DeadlineCalculatorTest {

    private val distance = DistanceRules(
        article = "م 16 و م 17",
        kmPerDay = 50,
        fractionOverKm = 30,
        maxDays = 4,
        borderDays = 15,
        abroadDays = 60
    )
    private val calculator = DeadlineCalculator(distance)

    private fun procedure(
        days: Int?,
        review: Boolean = false,
        kind: ProcedureKind = ProcedureKind.PERIOD
    ) = Procedure(
        id = "D01",
        title = "الاستئناف في المواد المدنية",
        kind = kind,
        days = days,
        start = "تاريخ صدور الحكم",
        rule = "الميعاد أربعون يومًا",
        article = "م 227/1",
        year = "1968",
        source = "نسخة مركز معلومات النقض",
        sourceShort = "قانون المرافعات المدنية والتجارية",
        sourceUrl = "",
        review = review
    )

    private fun day(y: Int, m: Int, d: Int): Long = CivilDates.epochDay(y, m, d)

    @Test fun fortyDaysFromIssuanceLandOnTheRightDay() {
        val result = calculator.compute(day(2026, 1, 1), procedure(40), emptySet(), true)
        assertEquals("2026-02-10", CivilDates.iso(result!!.lastDay))
        assertFalse(result.extended)
        assertTrue(result.review.isEmpty())
    }

    @Test fun theStartDayIsNotCounted() {
        // ١٠ يونيو + ١٠ أيام = ٢٠ يونيو. يوم الإعلان نفسه مش محسوب.
        // 10 June + 10 days = 20 June. The day of service itself is not counted.
        val result = calculator.compute(day(2026, 6, 10), procedure(10), emptySet(), true)
        assertEquals("2026-06-20", CivilDates.iso(result!!.lastDay))
    }

    @Test fun aFridayAsTheLastDayIsNotAHolidayButItIsFlagged() {
        // ٢٠٢٦-٠٣-٠١ + ٤٠ يوم = الجمعة ٢٠٢٦-٠٤-١٠. الجمعة مش عطلة رسمية بنص، فالميعاد مايمتدش.
        // 2026-03-01 + 40 days = Friday 2026-04-10. Friday is not an official holiday by any text, so
        // the period does not extend.
        val result = calculator.compute(day(2026, 3, 1), procedure(40), emptySet(), true)
        assertEquals("2026-04-10", CivilDates.iso(result!!.lastDay))
        assertFalse(result.extended)
        assertTrue(result.review.contains(ReviewReason.WEEKEND_CHECK))
    }

    @Test fun anOfficialHolidayOnTheLastDayMovesToTheNextWorkingDay() {
        val one = calculator.compute(day(2026, 1, 1), procedure(40), setOf(day(2026, 2, 10)), true)
        assertEquals("2026-02-11", CivilDates.iso(one!!.lastDay))
        assertTrue(one.extended)

        val two = calculator.compute(
            day(2026, 1, 1),
            procedure(40),
            setOf(day(2026, 2, 10), day(2026, 2, 11)),
            true
        )
        assertEquals("2026-02-12", CivilDates.iso(two!!.lastDay))
    }

    @Test fun aHolidayInTheMiddleOfThePeriodChangesNothing() {
        val result = calculator.compute(day(2026, 1, 1), procedure(40), setOf(day(2026, 1, 15)), true)
        assertEquals("2026-02-10", CivilDates.iso(result!!.lastDay))
        assertFalse(result.extended)
    }

    @Test fun theDistanceDaysFollowTheArticles() {
        assertEquals(0, calculator.distanceDays(0, Residence.INSIDE))
        assertEquals(0, calculator.distanceDays(-40, Residence.INSIDE))
        assertEquals(1, calculator.distanceDays(80, Residence.INSIDE))
        assertEquals(2, calculator.distanceDays(85, Residence.INSIDE))
        assertEquals(2, calculator.distanceDays(120, Residence.INSIDE))
        assertEquals(4, calculator.distanceDays(300, Residence.INSIDE))
        assertEquals(15, calculator.distanceDays(0, Residence.BORDER))
        assertEquals(60, calculator.distanceDays(0, Residence.ABROAD))
    }

    @Test fun theDistanceDaysAreAddedToThePeriod() {
        val inside = calculator.compute(day(2026, 1, 1), procedure(40), emptySet(), true, distanceKm = 120)
        assertEquals(2, inside!!.distanceDays)
        assertEquals("2026-02-12", CivilDates.iso(inside.lastDay))

        val border = calculator.compute(day(2026, 1, 1), procedure(40), emptySet(), true, residence = Residence.BORDER)
        assertEquals("2026-02-25", CivilDates.iso(border!!.lastDay))

        val abroad = calculator.compute(day(2026, 1, 1), procedure(40), emptySet(), true, residence = Residence.ABROAD)
        assertEquals("2026-04-11", CivilDates.iso(abroad!!.lastDay))
    }

    @Test fun aFlaggedProcedureAndAnEmptyListBothShowAsReview() {
        val result = calculator.compute(day(2026, 1, 1), procedure(40, review = true), emptySet(), false)
        assertTrue(result!!.review.contains(ReviewReason.PROCEDURE_FLAGGED))
        assertTrue(result.review.contains(ReviewReason.NO_HOLIDAY_LIST))
    }

    @Test fun aRuleRowGivesNoDateInsteadOfAGuessedOne() {
        val result = calculator.compute(day(2026, 1, 1), procedure(null, kind = ProcedureKind.RULE), emptySet(), true)
        assertNull("بند بلا مدة مايطلعش منه تاريخ / a row with no period gives no date", result)
    }

    @Test fun theDateIsReadWithArabicDigitsAndRefusesWhatIsNotADate() {
        assertEquals(day(2026, 1, 15), CivilDates.parseIso("٢٠٢٦-٠١-١٥"))
        assertEquals(day(2026, 1, 15), CivilDates.parseIso("2026-01-15"))
        assertNull("تاريخ فاضي / an empty date", CivilDates.parseIso(""))
        assertNull("يوم مش موجود / a day that does not exist", CivilDates.parseIso("2026-02-31"))
        assertNull("شهر غلط / a wrong month", CivilDates.parseIso("2026-13-01"))
        assertNull("كلام مش تاريخ / words, not a date", CivilDates.parseIso("بكرة"))
    }
}
