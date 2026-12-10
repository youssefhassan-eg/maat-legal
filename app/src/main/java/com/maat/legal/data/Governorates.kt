package com.maat.legal.data

/**
 * محافظات مصر الـ٢٧، جوه التطبيق عشان الاختيار يشتغل من غير إنترنت.
 * The 27 governorates of Egypt, bundled so the choice works with no network.
 *
 * الترتيب أبجدي مش جغرافي، عشان المستخدم يلاقي محافظته بسرعة في قائمة طويلة بقارئ الشاشة.
 * Alphabetical, not geographic, so a screen-reader user finds their governorate quickly in a long list.
 */
object Governorates {
    val ALL = listOf(
        "أسوان",
        "أسيوط",
        "الإسكندرية",
        "الإسماعيلية",
        "الأقصر",
        "البحر الأحمر",
        "البحيرة",
        "الجيزة",
        "الدقهلية",
        "السويس",
        "الشرقية",
        "الغربية",
        "الفيوم",
        "القاهرة",
        "القليوبية",
        "المنوفية",
        "المنيا",
        "الوادي الجديد",
        "بني سويف",
        "بورسعيد",
        "جنوب سيناء",
        "دمياط",
        "سوهاج",
        "شمال سيناء",
        "قنا",
        "كفر الشيخ",
        "مطروح"
    )

    /** نفس القائمة كـSet، عشان التحقق يبقى بحث واحد مش لفة على ٢٧ عنصر. */
    private val ALL_SET = ALL.toSet()

    fun isValid(name: String): Boolean = name in ALL_SET
}
