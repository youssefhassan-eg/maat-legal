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

    @Test fun aFridayAsTheLastDayIsNotAHolidayButItIsFlagged() {
        // ٢٠٢٦-٠٣-٠١ + ٤٠ يوم = الجمعة ٢٠٢٦-٠٤-١٠. الجمعة مش عطلة رسمية بنص، فالميعاد مايمتدش،
        // والنتيجة بتقول للمحامي يراجع يوم العمل في المحكمة.
        // 2026-03-01 + 40 days = Friday 2026-04-10. Friday is not an official holiday by any text, so
        // the period does not extend, and the result tells the lawyer to check the court's working day.
        val result = DeadlineCalculator.compute(
            start = day(2026, 3, 1),
            procedure = procedure(40),
            holidays = emptySet(),
            holidayListLoaded = true
        )
        assertEquals("2026-04-10", CivilDates.iso(result.lastDay))
        assertFalse(result.extended)
        assertTrue(
            "الجمعة لازم تظهر كتنبيه / a Friday must show as a warning",
            result.review.contains(ReviewReason.WEEKEND_CHECK)
        )
    }

    @Test fun aSaturdayAsTheLastDayIsFlaggedTheSameWay() {
        // ٢٠٢٦-٠٦-١٠ + ١٠ أيام = السبت ٢٠٢٦-٠٦-٢٠.
        // 2026-06-10 + 10 days = Saturday 2026-06-20.
        val result = DeadlineCalculator.compute(
            start = day(2026, 6, 10),
            procedure = procedure(10),
            holidays = emptySet(),
            holidayListLoaded = true
        )
        assertEquals("2026-06-20", CivilDates.iso(result.lastDay))
        assertFalse(result.extended)
        assertTrue(result.review.contains(ReviewReason.WEEKEND_CHECK))
    }

    @Test fun anOfficialHolidayOnTheLastDayExtendsToTheNextDay() {
        // آخر يوم ٢٠٢٦-٠٤-١٠، ولو المحامي ضاف الجمعة نفسها للقائمة، الميعاد يمتد للسبت، والسبت
        // بيتنبه عليه لأنه مش يوم عمل مضمون.
        // The last day is 2026-04-10; when the lawyer adds that Friday to the list itself, the period
        // moves to Saturday, and Saturday is flagged because it is not a guaranteed working day.
        val result = DeadlineCalculator.compute(
            start = day(2026, 3, 1),
            procedure = procedure(40),
            holidays = setOf(day(2026, 4, 10)),
            holidayListLoaded = true
        )
        assertEquals("2026-04-11", CivilDates.iso(result.lastDay))
        assertTrue(result.extended)
        assertTrue(result.review.contains(ReviewReason.WEEKEND_CHECK))
    }

    @Test fun aRunOfOfficialHolidaysAtTheEndIsPassedAsAWhole() {
        // إجازة عيد الأضحى ٢٠٢٦: ٢٦ إلى ٣١ مايو. آخر يوم ٢٩ مايو، فالنتيجة ١ يونيو الاثنين.
        // Eid al-Adha 2026 runs 26 to 31 May. The last day is 29 May, so the result is Monday 1 June.
        val result = DeadlineCalculator.compute(
            start = day(2026, 5, 1),
            procedure = procedure(28),
            holidays = setOf(
                day(2026, 5, 26), day(2026, 5, 27), day(2026, 5, 28),
                day(2026, 5, 29), day(2026, 5, 30), day(2026, 5, 31)
            ),
            holidayListLoaded = true
        )
        assertEquals("2026-06-01", CivilDates.iso(result.lastDay))
        assertTrue(result.extended)
        assertFalse(result.review.contains(ReviewReason.WEEKEND_CHECK))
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
        // ١٠ يونيو + ١٠ أيام = ٢٠ يونيو (السبت). يوم الصدور نفسه مش محسوب، والسبت مش عطلة رسمية.
        // 10 June + 10 days = 20 June, a Saturday. The start day itself is not counted, and Saturday
        // is not an official holiday.
        assertEquals("2026-06-20", CivilDates.iso(result.lastDay))
    }
}
