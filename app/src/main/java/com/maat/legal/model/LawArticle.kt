package com.maat.legal.model

/** One article of one law. [lawTitle] is filled by joins so the UI can show the source. */data class LawArticle(
    val id: Long = 0L,
    val lawId: String,
    val articleNumber: String,
    val chapter: String,
    val text: String,
    val sortOrder: Int = 0,
    val lawTitle: String = "",
    /** Short flags such as "ملغاة" or "قد يكون قديماً"; empty when the article has none. */
    val marker: String = "",
    val note: String = "",
    val amendmentText: String = "",
    /** Set only for a law that is not current law (for example issued but not yet in force).*/
    val lawWarning: String = "",
    /** The law is in force; false for a law issued but not yet applicable. */
    val lawInForce: Boolean = true,
    val lawSourceOfficial: Int = -1,
    val lawVerification: String = "",
    val lastVerifiedAt: String = "",
    /** Amendment records taken from the source data, one per line; empty when the source records none. */
    val amendmentHistory: String = "",
    /** The official page this law was read from; empty when the file records none. */
    val lawSourceUrl: String = ""
) {
    /** What to show as the article body: the text, or a plain statement when there is none.*/
    val bodyText: String
        get() = when {
            text.isNotBlank() -> text
            amendmentText.isNotBlank() -> note + "\n\nنص التعديل:\n" + amendmentText
            note.isNotBlank() -> note
            else -> "لا يوجد نص لهذه المادة في المحتوى الحالي."
        }

    /** Warning lines shown before the article text: law status and article flags. */
    fun statusBlock(): String {
        val sb = StringBuilder()
        if (lawWarning.isNotBlank()) sb.append(lawWarning).append("\n")
        if (marker.isNotBlank()) sb.append("تنبيه على هذه المادة: ").append(marker).append(".\n")
        return if (sb.isEmpty()) "" else sb.append("\n").toString()
    }

    /** Provenance and review lines for the dialog, always shown with the article. */
    fun provenanceLines(): String {
        val src = when (lawSourceOfficial) { 1 -> "رسمي"; 0 -> "غير رسمي"; else -> "غير محدد" }
        val sb = StringBuilder()
        if (text.isNotBlank() && note.isNotBlank()) sb.append(note).append("\n")
        sb.append("المصدر: ").append(src)
        if (lawVerification.isNotBlank()) sb.append("، حالة التحقق: ").append(lawVerification)
        if (lastVerifiedAt.isNotBlank()) sb.append("، آخر تحقق: ").append(lastVerifiedAt)
        sb.append(".")
        return sb.toString()
    }

    /** Always a plain sentence: the recorded amendment history, or a statement that none is documented. */
    fun amendmentLine(): String {
        if (amendmentHistory.isBlank()) return "تاريخ التعديل غير موثق."
        val lines = amendmentHistory.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
            .map { if (it.endsWith(".") || it.endsWith("؟") || it.endsWith("!")) it else "$it." }
        return "سجل التعديل: " + lines.joinToString(" ")
    }

    /** "53" -> "المادة 53", "53 مكرر" -> "المادة 53 مكرر". */
    val displayNumber: String
        get() = com.maat.legal.util.ArabicTextNormalizer.formatArticleNumber(articleNumber)

    /** "الدستور المصري - المادة 53: النص" for clipboard and share. */
    fun toCitation(): String {
        val source = if (lawTitle.isBlank()) "" else "$lawTitle - "
        return "$source$displayNumber: $bodyText\n${amendmentLine()}"
    }
}
