package com.maat.legal.lessons

/**
 * شكل الأكواد اللي بيدخل بيها الطالب والمعلم: التوليد والتنضيف وأشكال البحث.
 *
 * The shape of the codes a student or a teacher gets in with: generating, cleaning and
 * the lookup shapes.
 */
object CodeFormats {

// ===== نظام الأكواد =====
// الكود أرقام بس، فمفيش حرف يتلخبط مع رقم ولا رموز تتوه في النطق.
// The code is digits only, so no letter is confused with a digit and no symbol is lost in speech.
/**
 * الكود بيتقري بالحروف الكبيرة والمسافات بتتشال، عشان اللي بيتكتب بالإيد أو بيتقال بصوت يعدي.
 * A code is read in capitals with the spaces removed, so one typed by hand or read out loud works.
 */
internal fun cleanCode(code: String): String {
    val tight = code.trim().uppercase().replace(" ", "")
    // الكلمة اللي في آخر الكود بترجع لشكلها القياسي الصغير، عشان مفتاح المستند يبقى واحد مهما
    // كتبها اللي بيكتب بحروف كبيرة ولا صغيرة.
    // The word at the end of the code goes back to its canonical small form, so the document key is
    // one whatever case the person typing used.
    val suffix = AccessCode.suffixOf(tight)
    return if (suffix.isEmpty()) tight else AccessCode.digitsOf(tight) + suffix
}

/**
 * كود الطالب ١٤ رقم بالظبط، أرقام بس: ٣ كود الجامعة، و٤ سنة الإصدار، و٧ عشوائية.
 * مفيش حروف ولا رموز ولا شُرَط ولا أي امتداد بريد.
 * A student code is exactly 14 digits, digits only: three for the university, four for the issue
 * year and seven random ones. No letters, no symbols, no dashes, no mail extension.
 */
internal fun newCode(
    university: String = "",
    year: Int = currentYear(),
    random: java.util.Random = java.security.SecureRandom()
): String = digitsFor(university, year, random) + AccessCode.TYPE_STUDENT

/**
 * كود الخريج: نفس الأربعتاشر رقم، وبعدهم كلمة graduate. الخريج مش مربوط بجامعة، فأرقامه بتاخد
 * كود «غير ذلك» زي ما كانت.
 */
internal fun newGraduateCode(
    university: String = "",
    year: Int = currentYear(),
    random: java.util.Random = java.security.SecureRandom()
): String = digitsFor(university, year, random) + AccessCode.TYPE_GRADUATE

/** الأربعتاشر رقم اللي قبل كلمة النوع: ٣ كود الجامعة، و٤ سنة الإصدار، و٧ عشوائية. */
internal fun digitsFor(university: String, year: Int, random: java.util.Random): String {
    val sb = StringBuilder(14)
    sb.append(com.maat.legal.data.Universities.codeOf(university))
    sb.append(year.toString().padStart(4, '0'))
    repeat(7) { sb.append(random.nextInt(10)) }
    return sb.toString()
}

/**
 * كود المدرّس ١٤ رقم بنفس شكل كود الطالب: ٦٠٠، وبعدها سنة الإصدار، وبعدها ٧ أرقام عشوائية.
 * البادئة دي مش بادئة أي جامعة، فالكود مايتلخبطش مع كود طالب، ومش بيدخل في `codeOf` خالص.
 */
internal fun newTeacherCode(
    year: Int = currentYear(),
    random: java.util.Random = java.security.SecureRandom()
): String = teacherDigitsFor(year, random) + AccessCode.TYPE_TEACHER

/** الأربعتاشر رقم بتاعة المدرّس: ٦٠٠، وسنة الإصدار، و٧ عشوائية. */
internal fun teacherDigitsFor(year: Int, random: java.util.Random): String {
    val sb = StringBuilder(14)
    sb.append(AccessCode.TEACHER_PREFIX)
    sb.append(year.toString().padStart(4, '0'))
    repeat(7) { sb.append(random.nextInt(10)) }
    return sb.toString()
}

/** سنة التوليد اللي بتدخل جوه الكود. / The issue year that goes inside the code. */
internal fun currentYear(): Int = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)

/**
 * أشكال البحث عن الكود بالترتيب: زي ما اتكتب، ومن غير الشُرَط، وبعدهم — لو كان أربعتاشر رقم بس —
 * التلاتة أشكال بالكلمة (student وteacher وgraduate)، وأول واحد بيلاقي مستنده هو اللي بيمشي.
 * فاضية لو الكود فاضي، وnull لو شكله غلط.
 */
internal fun codeCandidates(code: String): List<String>? {
    val clean = cleanCode(code)
    if (clean.isBlank()) return emptyList()
    val tight = clean.replace("-", "")
    if (!AccessCode.shapeOk(tight)) return null
    val out = LinkedHashSet<String>()
    out.add(clean)
    out.add(tight)
    if (AccessCode.suffixOf(tight).isEmpty()) {
        val digits = AccessCode.digitsOf(tight)
        out.add(digits + AccessCode.TYPE_STUDENT)
        out.add(digits + AccessCode.TYPE_TEACHER)
        out.add(digits + AccessCode.TYPE_GRADUATE)
    }
    return out.toList()
}
}
