package com.maat.legal.lawyer

import com.maat.legal.util.ArabicTextNormalizer
import kotlin.random.Random

/**
 * كود الموكل: ستة أرقام بتتولد لوحدها، وبعدهم أول حرف من اسم الموكل وحرف تاني من اسم أبوه؛ ولو
 * مفيش اسم أب، الحرف التاني بيبقى آخر حرف في الاسم. الستة أرقام هي اللي بتمنع التكرار، والحروف
 * بيساعدوا المحامي يعرف الكود من غير ما يقرا الستة أرقام كلهم.
 *
 * A client's code: six digits generated automatically, then the first letter of the client's name
 * and a second letter from the father's name; with no father's name the second letter is the last
 * letter of the name. The digits are what make the code unique; the letters let the lawyer
 * recognise the code without reading all six digits.
 *
 * الكود مش مفتاح وصول: ده ليبل بحث جوه مساحة المحامي على الجهاز، والملفات محلية ومابتتزامنش.
 *
 * The code is not an access key: it is a search label inside the lawyer's space on the device, and
 * the files stay local and are never synced.
 */
object ClientCodes {

    /** عدد الأرقام قبل الحروف. / How many digits come before the letters. */
    const val DIGITS = 6

    /** أقصى محاولات قبل ما نسيب الرقم للمحامي. / Attempts before the lawyer takes over. */
    private const val ATTEMPTS = 50

    /** الحرف البديل لما الاسم مالوش حرف. / The stand-in letter when the name has none. */
    private const val DEFAULT_LETTER = "ا"

    /**
     * الحروف اللي بتيجي بعد الأرقام: أول حرف من الاسم، وبعده أول حرف من اسم الأب، أو آخر حرف في
     * الاسم لو مفيش اسم أب. اللي مش حرف بيتخطى (مسافة أو شرطة أو رقم).
     *
     * The letters after the digits: the first letter of the name, then the first letter of the
     * father's name, or the last letter of the name when there is no father's name. Anything that is
     * not a letter is skipped (a space, a dash, a digit).
     */
    fun lettersFor(name: String, fatherName: String?): String {
        // لو الاسم مالوش حرف واحد (أرقام أو رموز)، الحرف الأول بيبقى «ا» بدل ما الكود يطلع ناقص:
        // الكود لازم يفضل ستة أرقام وحرفين في كل الحالات، عشان التفرّد والبحث مايتأثرش.
        // When the name has no letter at all (digits or symbols), the first letter becomes "ا" instead
        // of leaving the code short: a code stays six digits and two letters in every case, so
        // uniqueness and search are not affected.
        val first = firstLetter(name).ifEmpty { DEFAULT_LETTER }
        val second = firstLetter(fatherName.orEmpty()).ifEmpty { lastLetter(name) }.ifEmpty { first }
        return first + second
    }

    /**
     * كود جديد مضمون إنه مش موجود في [taken]. [taken] فيها الأكواد المطبوعة ([normalise])، فالمقارنة
     * بتحصل على نفس الشكل اللي بيتخزن.
     *
     * A fresh code guaranteed not to be in [taken]. [taken] holds normalised codes ([normalise]), so
     * the comparison happens in the same shape that is stored.
     */
    fun generate(
        name: String,
        fatherName: String?,
        taken: Set<String>,
        random: Random = Random.Default
    ): String {
        val letters = lettersFor(name, fatherName)
        repeat(ATTEMPTS) {
            val digits = random.nextInt(1_000_000).toString().padStart(DIGITS, '0')
            val code = digits + letters
            if (normalise(code) !in taken) return code
        }
        // لو الستة أرقام وقعت في نفس الحروف خمسين مرة، بندوّر على أول رقم فاضي بترتيب صاعد.
        // If the same letters met the same six digits fifty times, take the first free number upwards.
        val letters2 = letters.ifEmpty { "xx" }
        for (n in 0 until 1_000_000) {
            val code = n.toString().padStart(DIGITS, '0') + letters2
            if (normalise(code) !in taken) return code
        }
        return System.currentTimeMillis().toString().takeLast(DIGITS) + letters2
    }

    /**
     * الشكل اللي بيتخزن ويتقارن ويتدوّر بيه: تطبيع عربي (أ/ا، ة/ه، ى/ي، أرقام عربية-هندية) وبلا
     * مسافات، وحروف إنجليزية كبيرة. فالكود اللي المحامي كتبه بشكل تاني بيلاقي نفسه.
     *
     * The shape that is stored, compared and searched: Arabic normalisation (alef forms, ta marbuta,
     * alef maqsura, Arabic-Indic digits), no spaces, and uppercase Latin letters. A code the lawyer
     * typed a different way still finds itself.
     */
    fun normalise(code: String): String =
        ArabicTextNormalizer.normalize(code).replace(" ", "").uppercase()

    private fun firstLetter(text: String): String {
        for (ch in ArabicTextNormalizer.normalize(text)) {
            if (ch.isLetter()) return ch.toString().uppercase()
        }
        return ""
    }

    private fun lastLetter(text: String): String {
        val normalised = ArabicTextNormalizer.normalize(text)
        for (i in normalised.indices.reversed()) {
            if (normalised[i].isLetter()) return normalised[i].toString().uppercase()
        }
        return ""
    }
}
