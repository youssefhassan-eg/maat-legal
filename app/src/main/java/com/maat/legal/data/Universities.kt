package com.maat.legal.data

/**
 * الجامعات المصرية والكليات، جوه التطبيق عشان الاختيار يشتغل من غير إنترنت.
 * Egyptian universities and their faculties, bundled so the choice works with no network.
 *
 * القايمة مش محاولة حصر كل كلية في كل جامعة — دي القايمة اللي بيختار منها الطالب، ومبنية على
 * الكليات اللي بتخرج طلبة حقوق وشريعة بالأساس، وبعدها الكليات الشائعة التانية.
 * The list is not an attempt to enumerate every faculty of every university: it is what a student
 * picks from, and it puts the law and sharia faculties a law student needs first.
 */
data class University(
    val name: String,
    val governorate: String,
    /** "gov" for a government university, "private" for a private one. */
    val kind: String,
    val faculties: List<String>
) {
    companion object {
        const val GOV = "gov"
        const val PRIVATE = "private"
    }
}

object Universities {

    /** الكليات المشتركة: كل جامعة حكومية عندها الحقوق أو الشريعة والقانون، ومعاها الشائعة. */
    private val LAW_AND_COMMON = listOf(
        "كلية الحقوق",
        "كلية الشريعة والقانون",
        "كلية دار العلوم",
        "كلية الدراسات الإسلامية والعربية",
        "كلية التجارة",
        "كلية الاقتصاد والعلوم السياسية",
        "كلية الآداب",
        "كلية الإعلام",
        "كلية التربية",
        "كلية الخدمة الاجتماعية",
        "كلية الحاسبات والمعلومات",
        "كلية العلوم",
        "كلية الهندسة",
        "كلية الطب",
        "كلية الصيدلة",
        "كلية التمريض",
        "كلية الزراعة",
        "كلية الألسن",
        "كلية الآثار",
        "كلية التربية الرياضية"
    )

    private fun gov(name: String, governorate: String) =
        University(name, governorate, University.GOV, LAW_AND_COMMON)

    private fun private(name: String, governorate: String, faculties: List<String> =
listOf("كلية الحقوق") + LAW_AND_COMMON) =
        University(name, governorate, University.PRIVATE, faculties)

    val ALL: List<University> = listOf(
        gov("جامعة القاهرة", "الجيزة"),
        gov("جامعة عين شمس", "القاهرة"),
        gov("جامعة حلوان", "القاهرة"),
        gov("جامعة بنها", "القليوبية"),
        gov("جامعة الإسكندرية", "الإسكندرية"),
        gov("جامعة دمنهور", "البحيرة"),
        gov("جامعة كفر الشيخ", "كفر الشيخ"),
        gov("جامعة طنطا", "الغربية"),
        gov("جامعة المنوفية", "المنوفية"),
        gov("جامعة المنصورة", "الدقهلية"),
        gov("جامعة دمياط", "دمياط"),
        gov("جامعة بورسعيد", "بورسعيد"),
        gov("جامعة قناة السويس", "الإسماعيلية"),
        gov("جامعة الزقازيق", "الشرقية"),
        gov("جامعة مدينة السادات", "المنوفية"),
        gov("جامعة بني سويف", "بني سويف"),
        gov("جامعة الفيوم", "الفيوم"),
        gov("جامعة المنيا", "المنيا"),
        gov("جامعة أسيوط", "أسيوط"),
        gov("جامعة سوهاج", "سوهاج"),
        gov("جامعة جنوب الوادي", "قنا"),
        gov("جامعة الأقصر", "الأقصر"),
        gov("جامعة أسوان", "أسوان"),
        gov("جامعة السويس", "السويس"),
        gov("جامعة مطروح", "مطروح"),
        gov("جامعة الوادي الجديد", "الوادي الجديد"),
        gov("جامعة العريش", "شمال سيناء"),
        gov("جامعة جنوب سيناء", "جنوب سيناء"),
        gov("جامعة البحر الأحمر", "البحر الأحمر"),
        private("جامعة الأزهر", "القاهرة", listOf("كلية الشريعة والقانون", "كلية أصول الدين", "كلية اللغة العربية كلية الدراسات الإسلامية والعربية", "كلية الحقوق") + LAW_AND_COMMON),
        private("الجامعة الأمريكية بالقاهرة", "القاهرة"),
        private("جامعة النيل", "الجيزة"),
        private("جامعة ٦ أكتوبر", "الجيزة"),
        private("جامعة مصر للعلوم والتكنولوجيا", "الجيزة"),
        private("جامعة أكتوبر للعلوم الحديثة والآداب", "الجيزة"),
        private("الجامعة الألمانية بالقاهرة", "القاهرة"),
        private("الجامعة البريطانية في مصر", "الشرقية"),
        private("جامعة المستقبل", "القاهرة"),
        private("جامعة مصر الدولية", "القاهرة"),
        private("جامعة بدر بالقاهرة", "القاهرة"),
        private("جامعة الجيزة الجديدة", "الجيزة"),
        private("جامعة السلام", "شمال سيناء"),
        private("جامعة النهضة", "بني سويف"),
        private("جامعة سيناء", "جنوب سيناء"),
        private("جامعة فاروس", "الإسكندرية"),
        private("جامعة بيروت العربية", "الإسكندرية"),
        private("جامعة الدلتا للعلوم والتكنولوجيا", "الدقهلية"),
        private("جامعة المنصورة الجديدة", "الدقهلية"),
        private("جامعة العلمين الدولية", "مطروح"),
        private("جامعة شرق بورسعيد", "بورسعيد")
    )

    fun inGovernorate(name: String): List<University> =
        if (name.isBlank()) ALL else ALL.filter { it.governorate == name }

    /**
     * الخريج مش جامعة، لكنه اختيار في نفس القايمة، عشان الطالب اللي خلص مالوش جامعة حالية.
     * A graduate is not a university, but it is a choice in the same list, because a student who
     * has finished has no current university.
     */
    const val GRADUATE = "graduate"

    /**
     * كود الجامعة في أول كود الطالب: تلات أرقام اصطلاحية جوه ماعت، مش ترقيم رسمي للجامعات المصرية.
     * الرقم = ترتيب الجامعة في القايمة + ١٠٠، إلا القاهرة وعين شمس اتبدلوا عشان القاهرة تبقى ١٠٢.
     * الحكومات ١٠١–١٢٩، والخاصة ١٣٠–١٥٠، واللي مش في القايمة — ومنهم الخريج — بياخد ١٠٠.
     *
     * A university code, the first three digits of a student code: three digits used inside Maat, not
     * an official numbering of Egyptian universities. The number is the university's place in the list
     * plus 100, except Cairo and Ain Shams, swapped so Cairo is 102. Government universities run
     * 101-129 and private ones 130-150; anything not in the list, the graduate among them, takes 100.
     */
    const val CODE_OTHER = "100"

    private val UNIVERSITY_CODES: Map<String, String> = mapOf(
        "جامعة القاهرة" to "102",
        "جامعة عين شمس" to "101",
        "جامعة حلوان" to "103",
        "جامعة بنها" to "104",
        "جامعة الإسكندرية" to "105",
        "جامعة دمنهور" to "106",
        "جامعة كفر الشيخ" to "107",
        "جامعة طنطا" to "108",
        "جامعة المنوفية" to "109",
        "جامعة المنصورة" to "110",
        "جامعة دمياط" to "111",
        "جامعة بورسعيد" to "112",
        "جامعة قناة السويس" to "113",
        "جامعة الزقازيق" to "114",
        "جامعة مدينة السادات" to "115",
        "جامعة بني سويف" to "116",
        "جامعة الفيوم" to "117",
        "جامعة المنيا" to "118",
        "جامعة أسيوط" to "119",
        "جامعة سوهاج" to "120",
        "جامعة جنوب الوادي" to "121",
        "جامعة الأقصر" to "122",
        "جامعة أسوان" to "123",
        "جامعة السويس" to "124",
        "جامعة مطروح" to "125",
        "جامعة الوادي الجديد" to "126",
        "جامعة العريش" to "127",
        "جامعة جنوب سيناء" to "128",
        "جامعة البحر الأحمر" to "129",
        "جامعة الأزهر" to "130",
        "الجامعة الأمريكية بالقاهرة" to "131",
        "جامعة النيل" to "132",
        "جامعة ٦ أكتوبر" to "133",
        "جامعة مصر للعلوم والتكنولوجيا" to "134",
        "جامعة أكتوبر للعلوم الحديثة والآداب" to "135",
        "الجامعة الألمانية بالقاهرة" to "136",
        "الجامعة البريطانية في مصر" to "137",
        "جامعة المستقبل" to "138",
        "جامعة مصر الدولية" to "139",
        "جامعة بدر بالقاهرة" to "140",
        "جامعة الجيزة الجديدة" to "141",
        "جامعة السلام" to "142",
        "جامعة النهضة" to "143",
        "جامعة سيناء" to "144",
        "جامعة فاروس" to "145",
        "جامعة بيروت العربية" to "146",
        "جامعة الدلتا للعلوم والتكنولوجيا" to "147",
        "جامعة المنصورة الجديدة" to "148",
        "جامعة العلمين الدولية" to "149",
        "جامعة شرق بورسعيد" to "150",
    )

    /** كود الجامعة اللي بيفتح كود الطالب. / The university code that opens a student code. */
    fun codeOf(university: String): String = UNIVERSITY_CODES[university] ?: CODE_OTHER

    /** هل الاختيار ده «خريج»؟ / Whether this choice is "graduate". */
    fun isGraduate(value: String): Boolean = value == GRADUATE

    /** القايمة اللي بتتعرض للاختيار: «خريج» الأول، وبعدها الجامعات. */
    /** The list offered for the choice: graduate first, then the universities. */
    fun choices(): List<String> = listOf(GRADUATE) + ALL.map { it.name }

    /** الكليات للخريج فاضية، لأنه خلص ومفيش كلية حالية. / No faculties for a graduate. */
    fun named(name: String): University? = ALL.firstOrNull { it.name == name }

    /** الكليات المتاحة للجامعة المختارة؛ لو مش معروفة، القايمة العامة. */
    fun facultiesOf(university: String): List<String> =
        if (isGraduate(university)) emptyList() else named(university)?.faculties ?:LAW_AND_COMMON
}
