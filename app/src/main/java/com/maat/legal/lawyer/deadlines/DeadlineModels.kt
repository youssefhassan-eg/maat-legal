package com.maat.legal.lawyer.deadlines

/**
 * نوع البند في جدول المواعيد: بند له مدة بيتحسب منها تاريخ، وبند ميعاد مسافة بيتضاف للمدة، وبند
 * معلوماتي بيتقرا ومابيتحسبش منه تاريخ، وبند قاعدة بتتقرا ومابيتحسبش منها تاريخ.
 *
 * The kind of row in the deadlines table: a period whose length gives a date, a distance period that
 * is added to the period, an informational row that is read and gives no date, and a rule that is
 * read and gives no date.
 */
enum class ProcedureKind { PERIOD, DISTANCE, INFO, RULE }

/**
 * بند واحد من جدول المواعيد كما هو في الأصل: المدة، ومن إمتى بتبدأ، ونص القاعدة والمادة وسنتها
 * ومصدرها، وهل حالته «مراجعة».
 *
 * One row of the deadlines table as the source writes it: the length, what starts it, the rule's text
 * with its article, year and source, and whether its status is "review".
 */
data class Procedure(
    val id: String,
    val title: String,
    val kind: ProcedureKind,
    /** المدة بالأيام، أو null لبند قاعدة أو لبند المسافة بالكيلومتر. / The length in days, or null. */
    val days: Int?,
    val start: String,
    val rule: String,
    val article: String,
    val year: String,
    /** المصدر كاملًا كما في الجدول، وبروابطه، للبيانات والسجل. / The full source with its links, for the record. */
    val source: String,
    /** وصف عربي قصير للمصدر بيتقال، من غير رابط. / A short Arabic source line that is spoken, with no link. */
    val sourceShort: String,
    /** رابط المصدر لو الجدول فيه واحد، وبيتفتح من زرار. / The source's link when the table has one. */
    val sourceUrl: String,
    val review: Boolean
)

/**
 * أرقام ميعاد المسافة من بنود الجدول نفسها (م ١٦ و١٧): يوم لكل خمسين كيلومترًا، والكسر فوق ثلاثين
 * كيلومترًا يوم كامل، بحد أقصى أربعة أيام، ومناطق الحدود خمسة عشر يومًا، والخارج ستون يومًا.
 *
 * The distance numbers from the table's own rows (arts. 16 and 17): one day per fifty kilometres, a
 * fraction over thirty kilometres counting as a whole day, four days at most, fifteen days for the
 * border areas and sixty days abroad.
 */
data class DistanceRules(
    val article: String,
    val kmPerDay: Int,
    val fractionOverKm: Int,
    val maxDays: Int,
    val borderDays: Int,
    val abroadDays: Int
)

/** موطن المحامي بالنسبة للمحكمة: داخل مصر، أو مناطق الحدود، أو خارج مصر. */
/** Where the lawyer's home is relative to the court: inside Egypt, the border areas, or abroad. */
enum class Residence { INSIDE, BORDER, ABROAD }

/**
 * أسباب «يحتاج مراجعة» اللي بتظهر مع النتيجة. الحاسبة مابتخبيش سبب، وكل سبب ليه جملة في الشاشة.
 *
 * The reasons a result needs a review. The calculator never hides a reason, and every reason has its
 * own line on the screen.
 */
enum class ReviewReason {
    /** البند نفسه حالته «مراجعة» في الجدول. / The row's own status in the table is "review". */
    PROCEDURE_FLAGGED,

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
