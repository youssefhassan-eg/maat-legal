package com.maat.legal.util

/**
 * Reads a query such as "الماده رقم 41 قانون عقوبات" as what it is: article 14 of the penal code.
 * "المادة", "رقم", "م" and "قانون" are instructions, not words to look for in the text.
 *
 * Works on normalized text, so ة/ه, hamza forms, tashkeel and Arabic-Indic digits all count the same.
 */
object ArticleReference {
    /** [number] is the digits; [key] is the form stored in articles.article_number_search
("14" or "14مكرر"). */
    data class Parsed(val number: String, val key: String, val lawWords: List<String>)

    private val SPLIT = Regex("[^\\u0621-\\u064A0-9]+")
    private val GLUED = Regex("(?<=[\\u0621-\\u064A])(?=[0-9])|(?<=[0-9])(?=[\\u0621-\\u064A])")
    private const val MUKARRAR = "مكرر"

    // Normalized forms (ة is ه, ى is ي).
    private val COMMAND = setOf("الماده", "ماده", "بالماده", "للماده", "رقم", "م", "نص", "المواد", "مواد المادتين")
    private val GLUE = setOf("قانون", "القانون", "بقانون", "لقانون", "من", "في", "ب", "ل", "و مصر", "المصري", "المصريه", "الخاص", "بشان", "علي")

    /** Null when the query is not "an article number, maybe with a law name". */
    fun parse(query: String?): Parsed? {
        val q = ArabicTextNormalizer.normalize(query)
        if (q.isEmpty()) return null
        val tokens = GLUED.replace(q, " ").split(SPLIT).filter { it.isNotEmpty() }
        val digits = tokens.filter { t -> t.all { it in '0'..'9' } }
        if (digits.size != 1) return null
        var mukarar = false
        val lawWords = ArrayList<String>()
        for (t in tokens) {
            when {
                t == digits[0] -> {}
                // «مكرر» و«مكررًا» و«مكررا» كلهم علامة التكرار: التنوين بيتشال في التطبيع،
                // والألف اللي بعده بتفضل، فبتتشال هنا كمان.
                // "مكرر", "مكررًا" and "مكررا" all mark the repeat: normalization drops the tanween
                // but keeps the alef after it, so the alef is dropped here too.
                t.trimEnd('\u0627') == MUKARRAR -> mukarar = true
                t in COMMAND || t in GLUE -> {}
                else -> lawWords += t
            }
        }
        val n = digits[0].trimStart('0').ifEmpty { "0" }
        return Parsed(n, n + if (mukarar) MUKARRAR else "", lawWords)
    }

    /** Ids of the laws whose title carries every law word ("عقوبات" finds "قانون العقوبات"). */
    fun matchLaws(lawWords: List<String>, laws: List<Pair<String, String>>): List<String> {
        if (lawWords.isEmpty()) return emptyList()
        val wanted = lawWords.map { SmartSearch.stem(it) }.filter { it.length >= 2 }
        if (wanted.isEmpty()) return emptyList()
        return laws.filter { (_, title) ->
            val have = SmartSearch.tokens(title).map { SmartSearch.stem(it) }
            wanted.all { w -> have.any { it == w || (w.length >= 3 && (it.startsWith(w) || w.startsWith(it) && it.length >= 3)) } }
        }.map { it.first }
    }
}
