package com.maat.legal.model

/**
 * حكم من محكمة النقض زي ما هو في ملف المصدر: النص حرفي، والتصنيف قائمة زي ما المصدر سجّلها.
 * A Court of Cassation ruling as the source file has it: the text verbatim, and the
 * classification as the source recorded it (a list, sometimes empty).
 */
data class CassationRuling(
    val id: Long,
    val sourceId: String,
    val appealNumber: String,
    val judicialYear: String,
    val issueDate: String,
    val classifications: List<String>,
    val title: String,
    val text: String,
    val sourceUrl: String,
    /** معرّف مجموعة الحكم المشترك، أو null لو الحكم اتنشر تحت طعن واحد. / The joint-ruling group, or null. */
    val jointGroup: String?
)

/**
 * صف القائمة: كل حاجة ما عدا النص، عشان قايمة ١١٣٥ حكم ماتشيلش ٩ ميجا نص في الذاكرة.
 * A list row: everything except the text, so a list of 1135 rulings does not hold 9 MB of text.
 */
data class CassationSummary(
    val id: Long,
    val appealNumber: String,
    val judicialYear: String,
    val issueDate: String,
    val classifications: List<String>,
    val title: String,
    val sourceUrl: String,
    val jointGroup: String?
)
