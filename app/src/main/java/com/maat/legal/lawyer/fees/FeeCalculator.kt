package com.maat.legal.lawyer.fees

/**
 * حاسبة الرسوم: النسبة المتدرجة على قيمة الدعوى، والحد الأدنى والأقصى مطبقين، والمبلغ الثابت،
 * والمبالغ بحسب الحالة، والبند المستبعد مابيطلعش منها خالص.
 *
 * The fees calculator: the graduated rate on the claim's value with the floor and the cap applied, the
 * fixed amount, the amounts by case, and the excluded row never comes out of it.
 *
 * كل رقم فيها بيوصلها في [ProportionalRules] أو في [FeeItem] من جدول الـassets، ومفيش رقم مكتوب هنا.
 *
 * Every number reaches it in [ProportionalRules] or in [FeeItem] from the table in the assets; no
 * number is written here.
 */
class FeeCalculator(private val rules: ProportionalRules) {

    /**
     * نتيجة بند واحد: المستبعد بيرجع null عشان مايظهرش في الشاشة أصلًا، وصاحب حالة «مراجعة» بيرجع
     * مراجعة مهما كان نوعه، عشان مايتعرضش رقم نهائي على بند مش متحقق.
     *
     * One row's result: the excluded row returns null so it never appears on the screen at all, and a
     * row whose status is review returns review whatever its kind, so no final number is shown for an
     * unverified row.
     */
    fun outcome(item: FeeItem, claimValue: Double?): FeeOutcome? {
        if (item.kind == FeeKind.EXCLUDED) return null
        if (item.review) return FeeOutcome.Review(item.amountText)
        return when (item.kind) {
            FeeKind.PERCENT -> if (claimValue == null) FeeOutcome.NeedsValue else FeeOutcome.Percent(percentFee(claimValue))
            FeeKind.FIXED -> FeeOutcome.Amount(item.amount ?: 0.0, item.perExtra)
            FeeKind.VARIANTS -> FeeOutcome.Choices(item.variants, item.max)
            FeeKind.MANUAL -> FeeOutcome.Manual(item.amountText)
            FeeKind.RULE -> FeeOutcome.NotAFee
            FeeKind.EXCLUDED -> null
        }
    }

    /**
     * الرسم النسبي على قيمة الدعوى: كل فئة بتتحسب على الجزء اللي فيها بس، مش على القيمة كلها،
     * وبعدها الحد الأقصى اللي بيخص القيمة، وبعدها الحد الأدنى.
     *
     * The proportional fee on the claim's value: each bracket applies to its own part only, not to the
     * whole value, then the cap that fits the value, then the floor.
     */
    fun percentFee(value: Double): PercentFee {
        val steps = ArrayList<BracketStep>()
        var raw = 0.0
        var from = 0.0
        for (bracket in rules.brackets) {
            val upTo = bracket.upTo
            val portionEnd = if (upTo == null) value else minOf(value, upTo)
            if (portionEnd > from) {
                val amount = (portionEnd - from) * bracket.percent / 100.0
                steps += BracketStep(from = from, upTo = upTo, percent = bracket.percent, amount = round2(amount))
                raw += amount
            }
            if (upTo == null || value <= upTo) break
            from = upTo
        }
        val cap = capFor(value)
        val capped = minOf(raw, cap)
        val floor = if (value <= rules.floor.smallUpTo) rules.floor.smallAmount else rules.floor.amount
        return PercentFee(
            fee = round2(maxOf(capped, floor)),
            raw = round2(raw),
            cap = cap,
            capArticle = rules.capArticle,
            capApplied = raw > cap,
            floorApplied = capped < floor,
            steps = steps
        )
    }

    /** الحد الأقصى اللي بيخص قيمة الدعوى. / The cap that fits the claim's value. */
    fun capFor(value: Double): Double {
        for (cap in rules.caps) {
            val upTo = cap.upTo
            if (upTo == null || value <= upTo) return cap.cap
        }
        return rules.caps.lastOrNull()?.cap ?: 0.0
    }

    /** مبلغ بمنزلتين عشريتين على الأكثر، عشان المقارنة والحدود يبقوا واضحين. */
    /** An amount to at most two decimals, so the comparison and the limits stay clear. */
    private fun round2(value: Double): Double = Math.round(value * 100.0) / 100.0
}
