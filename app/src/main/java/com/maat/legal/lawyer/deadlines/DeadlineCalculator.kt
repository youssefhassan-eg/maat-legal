package com.maat.legal.lawyer.deadlines

/**
 * حاسبة المواعيد: أيام تقويمية، ويوم الصدور أو الإعلان مش محسوب، والعطلة في وسط المدة مابتقدمش
 * حاجة، والامتداد لأول يوم عمل بيحصل بس لما آخر يوم يقع في عطلة.
 *
 * The deadline calculator: calendar days, the day of issuance or service is not counted, a holiday in
 * the middle of the period changes nothing, and the move to the next working day happens only when the
 * last day itself falls on a holiday.
 *
 * كل الأرقام دي من الجدول اللي في assets/deadlines/procedures.json، ومصادرها بنصوص المواد. الحاسبة
 * مابتحسبش حاجة من نفسها، وبترجّع أسباب المراجعة مع النتيجة بدل ما تختار بصمت.
 *
 * Every number here comes from the table in assets/deadlines/procedures.json, whose sources are the
 * article texts. The calculator works nothing out on its own, and it returns the review reasons with
 * the result instead of choosing silently.
 */
object DeadlineCalculator {

    /** يوم لكل ٥٠ كم (م ١٦). / One day per 50 km (art. 16). */
    const val KM_PER_DAY = 50

    /** الكسر فوق ٣٠ كم بيبقى يوم كامل (م ١٦). / A fraction over 30 km is a whole day (art. 16). */
    const val FRACTION_OVER_KM = 30

    /** أقصى أيام مسافة (م ١٦). / The most distance days (art. 16). */
    const val MAX_DISTANCE_DAYS = 4

    /** موطن في مناطق الحدود (م ١٧). / A home in the border areas (art. 17). */
    const val BORDER_DAYS = 15

    /** موطن في الخارج (م ١٧). / A home abroad (art. 17). */
    const val ABROAD_DAYS = 60

    /**
     * نصاب الطعن بالنقض (م ٢٤٨) بعد القانون ١٥٧ لسنة ٢٠٢٤ النافذ من ١ أكتوبر ٢٠٢٤. النصاب بيتغير
     * بقانون، فمكانه هنا لوحده وبيتحدث في سطر واحد.
     *
     * The cassation threshold (art. 248) after Law 157/2024, in force from 1 October 2024. The
     * threshold changes by law, so it lives here alone and is updated in one line.
     */
    const val NAQD_NISAB_EGP = 500_000

    /** تاريخ نفاذ النصاب اللي فوق. / When the threshold above took effect. */
    const val NAQD_NISAB_SINCE = "2024-10-01"

    /** سقف حماية لو قائمة العطلات فيها مدى طويل، عشان الحساب مايدورش للأبد. */
    /** A guard so a long run of holidays cannot loop forever. */
    private const val GUARD_DAYS = 60

    /**
     * أيام المسافة: في الخارج ٦٠ يومًا، وفي مناطق الحدود ١٥ يومًا، وغير كده يوم لكل ٥٠ كم والكسر
     * فوق ٣٠ كم يوم كامل بحد أقصى ٤ أيام (م ١٦ و١٧).
     *
     * Distance days: 60 abroad, 15 in the border areas, otherwise one per 50 km with a fraction over
     * 30 km counting as a whole day, capped at four days (arts. 16 and 17).
     */
    fun distanceDays(distanceKm: Int, abroad: Boolean, border: Boolean): Int {
        if (abroad) return ABROAD_DAYS
        if (border) return BORDER_DAYS
        if (distanceKm <= 0) return 0
        var days = distanceKm / KM_PER_DAY
        if (distanceKm % KM_PER_DAY > FRACTION_OVER_KM) days += 1
        return minOf(days, MAX_DISTANCE_DAYS)
    }

    /**
     * الحساب كامل. [holidays] أرقام أيام العطلات المستوردة، و[holidayListLoaded] بتقول إن فيه قائمة
     * محمّلة أصلًا، عشان النتيجة تعرف تقول «محتاجة مراجعة» لو مفيش قائمة.
     *
     * The whole computation. [holidays] holds the day numbers of the imported holidays, and
     * [holidayListLoaded] says whether a list is loaded at all, so the result can say it needs a
     * review when there is none.
     */
    fun compute(
        start: Long,
        procedure: Procedure,
        holidays: Set<Long>,
        holidayListLoaded: Boolean,
        distanceKm: Int = 0,
        abroad: Boolean = false,
        border: Boolean = false
    ): DeadlineResult {
        val distance = distanceDays(distanceKm, abroad, border)
        val periodEnd = start + procedure.days + distance
        var last = periodEnd
        var steps = 0
        // الامتداد بس لو آخر يوم نفسه عطلة رسمية من القائمة المستوردة (م ١٨). الجمعة والسبت مش في
        // القائمة، فمابيمدوش المدة، وبيتنبه عليهم تحت بدل ما يعدوا كأنهم يوم عمل عادي.
        // The extension only when the last day itself is an official holiday from the imported list
        // (art. 18). Friday and Saturday are not in that list, so they do not extend the period; they
        // are warned about below instead of being passed as ordinary working days.
        while (last in holidays && steps < GUARD_DAYS) {
            last += 1
            steps += 1
        }

        val reasons = ArrayList<ReviewReason>()
        if (procedure.review) reasons += ReviewReason.PROCEDURE_FLAGGED
        if (procedure.disagreement.isNotBlank()) reasons += ReviewReason.DISAGREEMENT
        if (!holidayListLoaded) reasons += ReviewReason.NO_HOLIDAY_LIST
        // آخر يوم وقع جمعة أو سبت: مفيش نص بيخليهم عطلة رسمية، ومفيش نص بيضمن إن المحكمة شغالة
        // فيهم، فالحاسبة بتوقف عند التنبيه.
        // The last day fell on a Friday or a Saturday: no text makes them official holidays, and none
        // guarantees the court sits then, so the calculator stops at the warning.
        if (CivilDates.isWeekend(last)) reasons += ReviewReason.WEEKEND_CHECK
        return DeadlineResult(lastDay = last, periodEnd = periodEnd, distanceDays = distance, review = reasons)
    }

    /**
     * عطلة رسمية: اليوم في القائمة المستوردة وبس. مفيش يوم أسبوعي بيتعامل كعطلة في الكود، لأن
     * القانون مابيسميش أي يوم.
     *
     * An official holiday: the day is in the imported list and nothing else. No weekday is treated as
     * a holiday in code, because the law names none.
     */
    fun isHoliday(day: Long, holidays: Set<Long>): Boolean = day in holidays
}
