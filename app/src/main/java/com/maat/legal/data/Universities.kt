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
