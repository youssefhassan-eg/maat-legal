package com.maat.legal.update

/**
 * إعلان التقدم لقارئ الشاشة.
 *
 * التنزيل بيبعت نسبة كل شوية، ولو كل نسبة اتعلنت قارئ الشاشة كان هيتكلم من غير ما يسكت. الشاشة
 * بتعلن النسبة على خطوات ([STEP] بالمئة)، والعدّاد الظاهر بيفضل بيتحرك مع كل نسبة.
 *
 * The progress announcement for the screen reader.
 *
 * The download reports a percentage every so often, and announcing every one of them would make the
 * screen reader talk without pause. The screen announces on steps of [STEP] percent, while the
 * visible counter keeps moving with every percentage.
 */
object UpdateProgress {

    /** الخطوة اللي بيتكلم عندها: كل ١٠ بالمئة. / The step it speaks at: every 10 percent. */
    const val STEP = 10

    /**
     * الخطوة اللي لازم تتعلن دلوقتي: آخر خطوة وصلتلها النسبة وأكبر من اللي اتعلنت قبل كده، أو
     * null لو لسه ماوصلتش خطوة جديدة.
     *
     * The step to announce now: the last step the percentage reached that is above the one already
     * announced, or null when no new step has been reached yet.
     */
    fun milestone(percent: Int, announced: Int): Int? {
        val p = percent.coerceIn(0, 100)
        val step = p / STEP * STEP
        return if (step > announced.coerceAtLeast(0)) step else null
    }
}
