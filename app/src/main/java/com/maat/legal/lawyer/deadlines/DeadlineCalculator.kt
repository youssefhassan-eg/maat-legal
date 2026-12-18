package com.maat.legal.lawyer.deadlines

/**
 * حاسبة المواعيد: أيام تقويمية، ويوم الصدور أو الإعلان مش محسوب، والعطلة في وسط المدة مابتقدمش
 * حاجة، والامتداد لأول يوم عمل بيحصل بس لما آخر يوم يقع في عطلة.
 *
 * The deadline calculator: calendar days, the day of issuance or service is not counted, a holiday in
 * the middle of the period changes nothing, and the move to the next working day happens only when the
 * last day itself falls on a holiday.
 *
 * كل الأرقام بتيجي من جدول الـassets: مدد البنود، وأرقام ميعاد المسافة. الحاسبة نفسها مابتعرّفش
 * رقمًا واحدًا من عندها، وكل رقم بتستخدمه بيوصلها في [DistanceRules] أو في [Procedure].
 *
 * Every number comes from the table in the assets: the periods and the distance numbers. The
 * calculator itself defines no number of its own; every number it uses reaches it in [DistanceRules]
 * or in [Procedure].
 */
class DeadlineCalculator(private val distance: DistanceRules) {

    /** سقف حماية لو قائمة العطلات فيها مدى طويل، عشان الحساب مايدورش للأبد. */
    /** A guard so a long run of holidays cannot loop forever. */
    private companion object {
        const val GUARD_DAYS = 60
    }

    /**
     * أيام المسافة: في الخارج ستون يومًا، وفي مناطق الحدود خمسة عشر يومًا، وغير كده يوم لكل خمسين
     * كيلومترًا والكسر فوق ثلاثين كيلومترًا يوم كامل بحد أقصى أربعة أيام (م ١٦ و١٧).
     *
     * Distance days: sixty abroad, fifteen in the border areas, otherwise one per fifty kilometres
     * with a fraction over thirty kilometres counting as a whole day, four days at most.
     */
    fun distanceDays(distanceKm: Int, residence: Residence): Int {
        if (residence == Residence.ABROAD) return distance.abroadDays
        if (residence == Residence.BORDER) return distance.borderDays
        if (distanceKm <= 0) return 0
        var days = distanceKm / distance.kmPerDay
        if (distanceKm % distance.kmPerDay > distance.fractionOverKm) days += 1
        return minOf(days, distance.maxDays)
    }

    /**
     * الحساب كامل. [holidays] أرقام أيام العطلات المستوردة، و[holidayListLoaded] بتقول إن فيه قائمة
     * محمّلة أصلًا، عشان النتيجة تعرف تقول «محتاجة مراجعة» لو مفيش قائمة. وبترجع null لو البند
     * مابيعرّفش مدة، فمفيش تاريخ بيتألف من عند الحاسبة.
     *
     * The whole computation. [holidays] holds the day numbers of the imported holidays, and
     * [holidayListLoaded] says whether a list is loaded at all, so the result can say it needs a
     * review when there is none. It returns null when the row defines no period, so no date is made up.
     */
    fun compute(
        start: Long,
        procedure: Procedure,
        holidays: Set<Long>,
        holidayListLoaded: Boolean,
        distanceKm: Int = 0,
        residence: Residence = Residence.INSIDE
    ): DeadlineResult? {
        val days = procedure.days ?: return null
        val extra = distanceDays(distanceKm, residence)
        // يوم الصدور أو الإعلان مش محسوب، والعد بيبدأ من اليوم اللي بعده، فآخر يوم = البداية + المدة.
        // The day of issuance or service is not counted and counting starts the day after, so the last
        // day is the start plus the period.
        val periodEnd = start + days + extra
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
        if (!holidayListLoaded) reasons += ReviewReason.NO_HOLIDAY_LIST
        if (CivilDates.isWeekend(last)) reasons += ReviewReason.WEEKEND_CHECK
        return DeadlineResult(lastDay = last, periodEnd = periodEnd, distanceDays = extra, review = reasons)
    }
}
