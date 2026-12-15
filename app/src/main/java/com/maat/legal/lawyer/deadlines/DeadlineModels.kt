package com.maat.legal.lawyer.deadlines

/**
 * إجراء واحد من جدول مواعيد الطعن: المدة، وإيه اللي بيبدأها، ونص المادة وتاريخها ومصدرها، وهل
 * محتاج مراجعة، وفيه خلاف بين المصادر ولا لأ.
 *
 * One procedure from the appeal-deadlines table: the period, what starts it, the article's text with
 * its dates and source, whether it needs a review, and whether the sources disagree.
 */
data class Procedure(
    val id: String,
    val title: String,
    val days: Int,
    /** المدة بتبدأ من الإعلان مش من الصدور. / The period starts at service, not at issuance. */
    val startsAtService: Boolean,
    val articleRef: String,
    val article: String,
    val effective: String,
    val source: String,
    val review: Boolean,
    val reviewNote: String,
    val disagreement: String
)

/**
 * أسباب «يحتاج مراجعة» اللي بتظهر مع النتيجة. الحاسبة مابتخبيش سبب، وكل سبب ليه جملة في الشاشة.
 *
 * The reasons a result needs a review. The calculator never hides a reason, and every reason has its
 * own line on the screen.
 */
enum class ReviewReason {
    /** الإجراء نفسه معلَّم في الجدول إنه محتاج مراجعة. / The procedure itself is flagged in the table. */
    PROCEDURE_FLAGGED,

    /** المصادر مختلفة على القاعدة. / The sources disagree on the rule. */
    DISAGREEMENT,

    /**
     * اليوم الأخير وقع يوم جمعة أو سبت. القانون مابيسميهمش عطلة رسمية، فالحاسبة مابتعتبرهمش عطلة
     * ومابتعديهمش كأنهم يوم عمل عادي: بتقول للمحامي يراجع يوم العمل في المحكمة المختصة.
     *
     * The last day fell on a Friday or a Saturday. The law does not name them as official holidays, so
     * the calculator neither treats them as holidays nor passes them as ordinary working days: it
     * tells the lawyer to check the working day of the court in question.
     */
    WEEKEND_CHECK,

    /** قائمة العطلات فاضية، فالحاسبة ماعندهاش إيه اللي تمدد بيه. / No holiday list is loaded. */
    NO_HOLIDAY_LIST
}

/**
 * نتيجة الحساب: آخر يوم بعد الامتداد، وآخر يوم قبل الامتداد عشان الشاشة تقول الاتنين، وعدد أيام
 * المسافة اللي اتضافت، والأسباب اللي بتخلي النتيجة محتاجة مراجعة.
 *
 * The result: the last day after the extension, the same day before it so the screen can show both,
 * how many distance days were added, and the reasons the result needs a review.
 */
data class DeadlineResult(
    val lastDay: Long,
    val periodEnd: Long,
    val distanceDays: Int,
    val review: List<ReviewReason>
) {
    val extended: Boolean get() = lastDay != periodEnd
}
