package com.maat.legal.util

/**
 * نص الدستور: تقسيمه لوحدات تُقرأ، والبحث فيه برقم المادة أو بالاسم الإنجليزي.
 *
 * النصوص كلها إنجليزي، فالبحث بالعربي ما بيلاقيش حاجة وبيقول كده للقارئ بدل ما يرجّع «مفيش نتيجة»
 * من غير سبب. البحث برقم بيدوّر في سطور العناوين بس (Article، Section، Amendment)، وبيعدّي الرقم
 * الروماني كمان لأن دستور أمريكا الفيدرالي بيكتب «Article. I.»، والرقم اللي بيتكتب ٥ بالهندي بيتحوّل
 * لعادي قبل البحث.
 *
 * A constitution's text: split into units that can be read, and searched by article number or by
 * English name. The texts are all in English, so a search in Arabic finds nothing and the reader is
 * told that instead of getting a bare "no results". A number search looks at heading lines only
 * (Article, Section, Amendment), and accepts the Roman form too because the federal Constitution
 * writes "Article. I."; digits typed in Arabic-Indic form are turned into plain ones first.
 */
object ConstitutionText {

    /** أقصى عدد نتايج، عشان القائمة تفضل سريعة مع قارئ الشاشة. / The most results, so the list stays quick with a screen reader. */
    const val MAX_HITS = 200

    private val HEADING = Regex("""^\s*(?:ARTICLE|Art\.|Section|Sec\.|AMENDMENT|Amend\.)\b""", RegexOption.IGNORE_CASE)
    private val ARABIC_LETTERS = Regex("""[\u0621-\u064A]""")

    /** فيه حروف عربي في الاستعلام؟ / Does the query carry Arabic letters? */
    fun hasArabicLetters(query: String): Boolean = ARABIC_LETTERS.containsMatchIn(query)

    /** الأرقام الهندية والفارسية بتتحوّل لعادية، لأن النصوص إنجليزي وأرقامها لاتينية. */
    /** Arabic-Indic and Persian digits become plain ones, because the texts are English and use Latin digits. */
    fun toAsciiDigits(text: String): String = text.map { ch ->
        when (ch) {
            in '\u0660'..'\u0669' -> '0' + (ch - '\u0660')
            in '\u06F0'..'\u06F9' -> '0' + (ch - '\u06F0')
            else -> ch
        }
    }.joinToString("")

    /**
     * وحدات النص: فقرات مفصولة بسطر فاضي. النص اللي بيقسم بسطر واحد لكل مادة (زي بعض دساتير الولايات)
     * بيتقسم بسطوره، لأن فقرة واحدة طويلة بتخلي القراءة والتنقل أسوأ مش أحسن.
     *
     * The text's units: paragraphs separated by a blank line. A text that separates with a single
     * newline per section (some state constitutions do) is split on its lines instead, because one
     * huge paragraph reads and navigates worse, not better.
     */
    fun paragraphs(text: String): List<String> {
        val clean = text.replace("\r\n", "\n").replace('\r', '\n')
        val blocks = clean.split(Regex("""\n[ \t]*\n+""")).map { it.trim() }.filter { it.isNotEmpty() }
        if (blocks.size >= 10) return blocks
        val lines = clean.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        return if (lines.size > blocks.size) lines else blocks
    }

    /**
     * مواضع الوحدات المطابقة للاستعلام. الاستعلام الفاضي أو العربي بيرجّع قايمة فاضية، واللي بيقول
     * للقارئ ليه هو الشاشة نفسها.
     *
     * The indexes of the units the query matches. An empty or Arabic query returns an empty list; the
     * screen is what tells the reader why.
     */
    fun find(paragraphs: List<String>, query: String, limit: Int = MAX_HITS): List<Int> {
        val q = toAsciiDigits(query).trim()
        if (q.isEmpty() || hasArabicLetters(q)) return emptyList()
        val number = q.toIntOrNull()
        if (number != null) {
            val roman = romanOf(number)
            return paragraphs.indices.filter { matchesNumber(paragraphs[it], number, roman) }.take(limit)
        }
        val needle = q.lowercase()
        return paragraphs.indices.filter { paragraphs[it].lowercase().contains(needle) }.take(limit)
    }

    /** سطر عنوان فيه الرقم نفسه أو رقمه الروماني. / A heading line carrying the number itself or its Roman form. */
    private fun matchesNumber(paragraph: String, number: Int, roman: String): Boolean {
        if (!HEADING.containsMatchIn(paragraph)) return false
        val head = paragraph.take(80)
        if (token(head, number.toString())) return true
        return roman.isNotEmpty() && token(head, roman)
    }

    private fun token(text: String, word: String): Boolean =
        Regex("""(?<![A-Za-z0-9])""" + Regex.escape(word) + """(?![A-Za-z0-9])""", RegexOption.IGNORE_CASE)
            .containsMatchIn(text)

    /** الرقم الروماني لرقم من ١ لـ٣٩٩٩، وفاضي برّاه. / The Roman form of 1..3999, empty outside it. */
    fun romanOf(number: Int): String {
        if (number <= 0 || number > 3999) return ""
        val values = intArrayOf(1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1)
        val symbols = arrayOf("M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I")
        val out = StringBuilder()
        var left = number
        for (i in values.indices) {
            while (left >= values[i]) {
                out.append(symbols[i])
                left -= values[i]
            }
        }
        return out.toString()
    }
}
