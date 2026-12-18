package com.maat.legal.lawyer.fees

/**
 * نوع البند في جدول الرسوم: نسبة على قيمة الدعوى، أو مبلغ ثابت، أو مبالغ بحسب الحالة، أو قاعدة
 * بتتقرا، أو خانة يدخلها المحامي، أو بند مستبعد مايظهرش خالص.
 *
 * The kind of row in the fees table: a percentage of the claim's value, a fixed amount, amounts by
 * case, a rule that is read, a box the lawyer fills, or an excluded row that never appears.
 */
enum class FeeKind { PERCENT, FIXED, VARIANTS, RULE, MANUAL, EXCLUDED }

/** مبلغ واحد من مبالغ البند، واسم الحالة اللي بيتحسب فيها. / One of a row's amounts, with its case. */
data class FeeVariant(val label: String, val amount: Double)

/**
 * بند رسوم واحد كما هو في الأصل: نوعه، ونصه، وحدوده، والمبلغ أو المبالغ لو له، ومادته وسنتها
 * ومصدرها، وهل حالته «مراجعة».
 *
 * One fees row as the source writes it: its kind, its text, its limits, its amount or amounts when it
 * has them, its article, year and source, and whether its status is "review".
 */
data class FeeItem(
    val id: String,
    val title: String,
    val kind: FeeKind,
    val amountText: String,
    val minText: String,
    val maxText: String,
    val min: Double?,
    val max: Double?,
    val amount: Double?,
    val perExtra: Double?,
    val variants: List<FeeVariant>,
    val article: String,
    val year: String,
    /** المصدر كاملًا كما في الجدول، وبروابطه، للبيانات والسجل. / The full source with its links. */
    val source: String,
    /** وصف عربي قصير للمصدر بيتقال، من غير رابط. / A short Arabic source line that is spoken. */
    val sourceShort: String,
    /** رابط المصدر لو الجدول فيه واحد، وبيتفتح من زرار. / The source's link, opened from a button. */
    val sourceUrl: String,
    val review: Boolean
)

/** فئة نسبة: النسبة اللي بتتحسب على الجزء اللي لغاية [upTo]، أو على اللي بعده لو null. */
/** A percentage bracket: the rate on the part up to [upTo], or on everything above it when null. */
data class FeeBracket(val upTo: Double?, val percent: Int)

/** حد أقصى للرسم النسبي بحسب قيمة الدعوى. / The proportional fee's cap, by the claim's value. */
data class FeeCap(val upTo: Double?, val cap: Double)

/** الحد الأدنى للرسم النسبي: جنيه، وخمسون قرشًا لو القيمة خمسة جنيهات أو أقل (م ٥٤). */
/** The proportional fee's floor: one pound, or fifty piasters when the value is five pounds or less. */
data class FeeFloor(val amount: Double, val smallAmount: Double, val smallUpTo: Double)

/**
 * أرقام الرسم النسبي كلها من بنود الجدول نفسها: الفئات من بند، والحدود القصوى من بند، والحد الأدنى
 * من بند، وكل واحد بمادته.
 *
 * Every number of the proportional fee comes from the table's own rows: the brackets from one, the
 * caps from another, the floor from a third, each with its article.
 */
data class ProportionalRules(
    val brackets: List<FeeBracket>,
    val caps: List<FeeCap>,
    val floor: FeeFloor,
    val bracketArticle: String,
    val capArticle: String,
    val floorArticle: String
)

/** خطوة واحدة في الحساب: الجزء اللي اتحسب، ونسبته، ومبلغه. / One step: the part, its rate and its amount. */
data class BracketStep(val from: Double, val upTo: Double?, val percent: Int, val amount: Double)

/**
 * الرسم النسبي: المبلغ النهائي، والمبلغ قبل الحدود، والحد الأقصى اللي بيخص القيمة، وهل الحد الأدنى
 * أو الأقصى اطبق، والخطوات عشان الشاشة تشرح الحساب.
 *
 * The proportional fee: the final amount, the amount before the limits, the cap that applies to this
 * value, whether the floor or the cap applied, and the steps so the screen can explain the sum.
 */
data class PercentFee(
    val fee: Double,
    val raw: Double,
    val cap: Double,
    val capArticle: String,
    val capApplied: Boolean,
    val floorApplied: Boolean,
    val steps: List<BracketStep>
)

/** نتيجة بند واحد من بنود الرسوم. / The result of one fees row. */
sealed class FeeOutcome {
    /** نسبة مطبق عليها الحد الأدنى والأقصى. / A rate with its floor and cap applied. */
    class Percent(val result: PercentFee) : FeeOutcome()

    /** مبلغ ثابت، ومعه مبلغ كل ورقة تزيد لو البند بيقول كده. / A fixed amount, with its per-extra. */
    class Amount(val amount: Double, val perExtra: Double?) : FeeOutcome()

    /** مبالغ بحسب الحالة، والحد الأقصى لو البند ليه حد. / Amounts by case, with the cap when it has one. */
    class Choices(val variants: List<FeeVariant>, val cap: Double?) : FeeOutcome()

    /** البند حالته «مراجعة»: مفيش رقم نهائي. / The row's status is review: no final number. */
    class Review(val amountText: String) : FeeOutcome()

    /** خانة يدخلها المحامي، ومفيش رقم متحقق. / A box the lawyer fills; no verified number. */
    class Manual(val note: String) : FeeOutcome()

    /** قاعدة بتتقرا ومابتدّيش مبلغًا. / A rule that is read and gives no amount. */
    object NotAFee : FeeOutcome()

    /** البند النسبي محتاج قيمة الدعوى الأول. / The proportional row needs the claim's value first. */
    object NeedsValue : FeeOutcome()
}
