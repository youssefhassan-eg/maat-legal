package com.maat.legal.util

/**
 * Arabic search normalization for Ma'at.
 *
 * The same function runs on text at ingestion time (into the normalized_* columns)
 * and on the user's query, so both sides are always compared in the same form.
 *
 * Rules:
 *  - remove tashkeel (harakat), Quranic marks and tatweel
 *  - unify alef forms  أ إ آ ٱ  -> ا
 *  - unify hamza carriers  ؤ -> و ,  ئ -> ي
 *  - unify alef maqsura  ى -> ي
 *  - unify ta marbuta  ة -> ه
 *  - convert Arabic-Indic digits ٠-٩ and Persian digits ۰-۹ to ASCII 0-9
 *  - collapse whitespace
 */
object ArabicTextNormalizer {

    private val DIACRITICS = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED]")
    private val TATWEEL = Regex("\\u0640")
    private val WHITESPACE = Regex("[\\s\\u00A0]+")
    private val ARTICLE_WORD = Regex("(الماده|ماده)")
    private val PLACEHOLDER = Regex("\\{\\{\\s*([A-Z_]+)\\s*\\}\\}")

    fun normalize(input: String?): String {
        if (input.isNullOrEmpty()) return ""
        val sb = StringBuilder(input.length)
        for (ch in input) sb.append(normalizeChar(ch))
        var s = DIACRITICS.replace(sb.toString(), "")
        s = TATWEEL.replace(s, "")
        s = WHITESPACE.replace(s.trim(), " ")
        return s
    }

    private fun normalizeChar(c: Char): Char = when (c) {
        '\u0623', '\u0625', '\u0622', '\u0671' -> '\u0627'      // أ إ آ ٱ -> ا
        '\u0624' -> '\u0648'                                     // ؤ -> و
        '\u0626', '\u0649' -> '\u064A'                           // ئ ى -> ي
        '\u0629' -> '\u0647'                                     // ة -> ه
        in '\u0660'..'\u0669' -> ('0' + (c - '\u0660'))          // ٠-٩
        in '\u06F0'..'\u06F9' -> ('0' + (c - '\u06F0'))          // ۰-۹
        else -> c
    }

    /** ASCII digits only, so "٥٣" and "53" both become "53". */
    fun digitsOnly(input: String?): String {
        if (input.isNullOrEmpty()) return ""
        val sb = StringBuilder()
        for (ch in input) {
            val c = normalizeChar(ch)
            if (c in '0'..'9') sb.append(c)
        }
        return sb.toString()
    }

    /**
     * Search key for an article number, stored in articles.article_number_search.
     * "المادة ٥٣ مكرر" -> "53مكرر"
     */
    fun articleNumberSearchKey(input: String?): String {
        if (input.isNullOrEmpty()) return ""
        var s = normalize(input)
        s = ARTICLE_WORD.replace(s, "")
        s = WHITESPACE.replace(s, "")
        return s
    }

    /**
     * The form shown to the user and spoken by the screen reader.
     * "53" -> "المادة 53" ; "المادة 53" stays as it is ; "53 مكرر" -> "المادة 53 مكرر".
     */
    fun formatArticleNumber(raw: String?): String {
        val value = (raw ?: "").trim()
        if (value.isEmpty()) return "المادة"
        if (value.startsWith("إصدار ")) return "مادة الإصدار " + value.removePrefix("إصدار ")
        return if (normalize(value).startsWith("الماده")) value else "المادة $value"
    }

    /**
     * True when the query is only an article number the user wants to jump to,
     * such as "53", "٥٣", "المادة 53" or "53 مكرر".
     */
    fun looksLikeArticleNumber(query: String?): Boolean {
        val key = articleNumberSearchKey(query)
        if (key.isEmpty()) return false
        if (key.none { it in '0'..'9' }) return false
        val rest = key.filter { it !in '0'..'9' }
        return rest.isEmpty() || rest == "\u0645\u0643\u0631\u0631"   // "مكرر"
    }

    /** Fills {{PLACEHOLDER}} slots. Unknown keys are left untouched so nothing silently disappears. */
    fun fillTemplate(template: String, values: Map<String, String>): String =
        PLACEHOLDER.replace(template) { match ->
            values[match.groupValues[1]] ?: match.value
        }
}
