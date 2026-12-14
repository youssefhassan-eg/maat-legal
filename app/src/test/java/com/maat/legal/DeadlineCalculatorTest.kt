package com.maat.legal

import com.maat.legal.lawyer.deadlines.CivilDates
import com.maat.legal.lawyer.deadlines.DeadlineCalculator
import com.maat.legal.lawyer.deadlines.Procedure
import com.maat.legal.lawyer.deadlines.ReviewReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * حاسبة المواعيد على قواعد الجدول: الأيام التقويمية، ويوم الصدور مش محسوب، والعطلة في وسط المدة
 * مابتغيرش حاجة، والامتداد بس لما آخر يوم يقع في عطلة، وأيام المسافة بحدودها.
 *
 * The deadline calculator on the table's rules: calendar days, the day of issuance not counted, a
 * holiday in the middle changing nothing, the extension only when the last day itself falls on a
 * holiday, and the distance days with their limits.
 */
class DeadlineCalculatorTest {

    private fun procedure(
        days: Int,
        review: Boolean = false,
        disagreement: String = ""
    ) = Procedure(
        id = "test",
        title = "اختبار",
        days = days,
        startsAtService = false,
        articleRef = "م ١",
        article = "نص",
        effective = "نافذ",
        source = "مصدر",
        review = review,
        reviewNote = "",
        disagreement = disagreement
    )

    private fun day(y: Int, m: Int, d: Int): Long = CivilDates.epochDay(y, m, d)

    @Test fun fortyDaysFromIssuanceLandOnTheRightDay() {
        val result = DeadlineCalculator.compute(
            start = day(2026, 1, 1),
            procedure = procedure(40),
            holidays = emptySet(),
            holidayListLoaded = true
        )
        assertEquals("2026-02-10", CivilDates.iso(result.lastDay))
        assertFalse(result.extended)
    }

    @Test fun aFridayAsTheLastDayMovesToSaturdayAndSaysItAssumed() {
        // ٢٠٢٦-٠٣-٠١ + ٤٠ يوم = الجمعة ٢٠٢٦-٠٤-١٠.
        // 2026-03-01 + 40 days = Friday 2026-04-10.
        val result = DeadlineCalculator.compute(
            start = day(2026, 3, 1),
            procedure = procedure(40),
            holidays = emptySet(),
            holidayListLoaded = true
        )
        assertEquals("2026-04-11", CivilDates.iso(result.lastDay))
        assertTrue(result.extended)
        assertTrue(
            "الجمعة لازم تظهر كافتراض / a Friday must show as an assumption",
            result.review.contains(ReviewReason.FRIDAY_ASSUMED)
        )
    }

    @Test fun aHolidayInTheMiddleOfThePeriodChangesNothing() {
        val result = DeadlineCalculator.compute(
            start = day(2026, 1, 1),
            procedure = procedure(40),
            holidays = setOf(day(2026, 1, 15)),
            holidayListLoaded = true
        )
        assertEquals("2026-02-10", CivilDates.iso(result.lastDay))
        assertFalse(result.extended)
    }

    @Test fun aHolidayOnTheLastDayMovesToTheNextWorkingDay() {
        val one = DeadlineCalculator.compute(
            start = day(2026, 1, 1),
            procedure = procedure(40),
            holidays = setOf(day(2026, 2, 10)),
            holidayListLoaded = true
        )
        assertEquals("2026-02-11", CivilDates.iso(one.lastDay))

        // يومين ورا بعض في الآخر: بيعدّي الاتنين. / Two holidays in a row at the end: both are passed.
        val two = DeadlineCalculator.compute(
            start = day(2026, 1, 1),
            procedure = procedure(40),
            holidays = setOf(day(2026, 2, 10), day(2026, 2, 11)),
            holidayListLoaded = true
        )
        assertEquals("2026-02-12", CivilDates.iso(two.lastDay))
    }

    @Test fun theDistanceDaysFollowTheArticles() {
        assertEquals(0, DeadlineCalculator.distanceDays(0, abroad = false, border = false))
        assertEquals(1, DeadlineCalculator.distanceDays(80, abroad = false, border = false))
        assertEquals(2, DeadlineCalculator.distanceDays(85, abroad = false, border = false))
        assertEquals(2, DeadlineCalculator.distanceDays(120, abroad = false, border = false))
        assertEquals(4, DeadlineCalculator.distanceDays(300, abroad = false, border = false))
        assertEquals(15, DeadlineCalculator.distanceDays(0, abroad = false, border = true))
        assertEquals(60, DeadlineCalculator.distanceDays(0, abroad = true, border = false))
    }

    @Test fun theDistanceDaysAreAddedToThePeriod() {
        val result = DeadlineCalculator.compute(
            start = day(2026, 1, 1),
            procedure = procedure(40),
            holidays = emptySet(),
            holidayListLoaded = true,
            distanceKm = 120
        )
        assertEquals(2, result.distanceDays)
        assertEquals("2026-02-12", CivilDates.iso(result.lastDay))
    }

    @Test fun aFlaggedProcedureAndADisagreementBothShowAsReview() {
        val result = DeadlineCalculator.compute(
            start = day(2026, 1, 1),
            procedure = procedure(40, review = true, disagreement = "المصادر مختلفة"),
            holidays = emptySet(),
            holidayListLoaded = true
        )
        assertTrue(result.review.contains(ReviewReason.PROCEDURE_FLAGGED))
        assertTrue(result.review.contains(ReviewReason.DISAGREEMENT))
    }

    @Test fun noHolidayListMeansTheResultNeedsAReview() {
        val result = DeadlineCalculator.compute(
            start = day(2026, 1, 1),
            procedure = procedure(40),
            holidays = emptySet(),
            holidayListLoaded = false
        )
        assertTrue(result.review.contains(ReviewReason.NO_HOLIDAY_LIST))
    }

    @Test fun theStartDayIsNotCounted() {
        val result = DeadlineCalculator.compute(
            start = day(2026, 6, 10),
            procedure = procedure(10),
            holidays = emptySet(),
            holidayListLoaded = true
        )
        // ١٠ يونيو + ١٠ أيام = ٢٠ يونيو (السبت، ومش عطلة في الجدول).
        // 10 June + 10 days = 20 June, a Saturday, which is not a holiday in the table.
        assertEquals("2026-06-20", CivilDates.iso(result.lastDay))
    }
}
