package com.maat.legal.util

/**
 * Arabic search normalization for Ma'at.
 *
 * The same function runs on text at ingestion time (into the normalized_* columns)
 * and on the user's query, so both sides are always compared in the same form.
 *
 * Rules:
 * - remove tashkeel (harakat), Quranic marks and tatweel
 * - unify alef forms أ إ آ ٱ -> ا
 * - unify hamza carriers ؤ -> و , ئ -> ي
 * - unify alef maqsura ى -> ي
 * - unify ta marbuta ة -> ه
 * - convert Arabic-Indic digits ٩-٠ and Persian digits ۰-۹ to ASCII 0-9
 * - collapse whitespace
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
        '\u0623', '\u0625', '\u0622', '\u0671' -> '\u0627' // أ إ آ ٱ -> ا
        '\u0624' -> '\u0648' // ؤ -> و
        '\u0626', '\u0649', '\u06CC' -> '\u064A' // ئ ى ی -> ي
        '\u06A9' -> '\u0643' // ک -> ك
        '\u0629' -> '\u0647' // ة -> ه
        in '\u0660'..'\u0669' -> ('0' + (c - '\u0660')) // ٩-٠
        in '\u06F0'..'\u06F9' -> ('0' + (c - '\u06F0')) // ۰-۹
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
     *
     * الوثائق اللي مش مواد مرقّمة (الديباجة، البند أ، المادة الأولى من الملحق الأول) بتيجي بلافتتها
     * المكتوبة، فمابيتضافلهاش «المادة» قدامها. الأرقام لوحدها هي اللي بتاخد اللافتة.
     * A document whose parts are not numbered articles (the preamble, clause A, an annex article)
     * already carries its own label, so "المادة" is not put in front of it. Bare numbers take it.
     */
    fun formatArticleNumber(raw: String?): String {
        val value = (raw ?: "").trim()
        if (value.isEmpty()) return "المادة"
        // «إصدار 1» و«إصدار-1» لافتتان لنفس الشيء: مواد الإصدار في قانون بإصدار.
        // "إصدار 1" and "إصدار-1" are the same label: the issuing articles of a law with an issuance part.
        if (value.startsWith("إصدار ") || value.startsWith("إصدار-")) {
            return "مادة الإصدار " + value.removePrefix("إصدار ").removePrefix("إصدار-").trim()
        }
        val first = value.firstOrNull()
        val startsWithNumber = first != null && (first in '0'..'9' || first in '\u0660'..'\u0669')
        return if (startsWithNumber) "المادة $value" else value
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
        // «50 مكرر» و«05 مكررًا» و«05 مكررا» رقم مادة واحد: التنوين بيتشال في التطبيع،
        // والألف اللي بعده بتفضل، فبتتشال هنا كمان.
        // "50 مكرر", "05 مكررًا" and "50 مكررا" are one article number: normalization drops the
        // tanween but keeps the alef that follows it, so the alef is dropped here too.
        return rest.isEmpty() || rest.trimEnd('\u0627') == "\u0645\u0643\u0631\u0631" //
"مكرر"
    }

    /**
     * A run of the same letter read once: "الموووت" -> "الموت", "قتتل" -> "قتل".
     * A common typing slip is holding a letter too long; the stored text holds the
     * letter once, so the query's extra copies are collapsed before matching.
     */
    fun collapseRepeatedLetters(word: String): String {
        if (word.length < 2) return word
        val sb = StringBuilder(word.length)
        var last = '\u0000'
        for (c in word) {
            if (c != last) sb.append(c)
            last = c
        }
        return sb.toString()
    }

    /**
     * The plausible intended spellings behind a held-too-long letter, the word itself
     * not included. "محرررا" could be "محررا" (one ر held) and "الموووت" could be
     * "الموت" (the whole run held), so the list carries the full collapse plus the
     * word with each run shortened by one letter, and nothing that changes nothing.
     * A legal double letter ("الاعتباريين" with يي) survives because its runs are
     * shortened one at a time, never all at once.
     */
    fun repeatedLetterVariants(word: String): List<String> {
        if (word.length < 2) return emptyList()
        val runs = ArrayList<Int>() // start index of each run of 2+
        var i = 0
        while (i < word.length) {
            var j = i + 1
            while (j < word.length && word[j] == word[i]) j++
            if (j - i >= 2) runs.add(i)
            i = j
        }
        if (runs.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        val collapsed = collapseRepeatedLetters(word)
        if (collapsed.length >= 2) out.add(collapsed)
        for (start in runs.take(3)) {
            var end = start + 1
            while (end < word.length && word[end] == word[start]) end++
            val v = word.substring(0, start) + word.substring(start + 1)
            if (v.length >= 2) out.add(v)
        }
        out.remove(word)
        return out.take(4)
    }

    /** Fills {{PLACEHOLDER}} slots. Unknown keys are left untouched so nothing silently disappears. */
    fun fillTemplate(template: String, values: Map<String, String>): String =
        PLACEHOLDER.replace(template) { match ->
            values[match.groupValues[1]] ?: match.value
        }
}
