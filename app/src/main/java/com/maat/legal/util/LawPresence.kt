package com.maat.legal.util

import com.maat.legal.model.LawDocument

/**
 * A law whose text is not in the app yet, when the question names it. A law with no articles must
 * never look like a real law with nothing to read, and a search for it must not answer with a bare
 * "no results": it says plainly that the text has not been brought in yet, and gives the law's own
 * recorded status line.
 *
 * The answer is only given when the named law is the one that matches and it has no text. If any
 * law that does have text matches the same words, nothing is said — the reader is asking about that
 * one, and the ordinary search answers.
 */
object LawPresence {
    private val SPLIT = Regex("[^\\u0621-\\u064A0-9]+")
    private val COMMAND = setOf(
        "قانون", "القانون", "بقانون", "لقانون", "بشان", "الخاص", "رقم", "لسنه",
        "في", "من", "علي", "عن", "هذا", "هذه", "نص", "مواد", "الماده"
    )

    fun missingTextLaw(query: String?, laws: List<LawDocument>): LawDocument? {
        val q = ArabicTextNormalizer.normalize(query)
        if (q.isEmpty() || laws.isEmpty()) return null
        val words = SPLIT.split(q)
            .filter { it.length >= 3 && it !in COMMAND && !it.all { c -> c in '0'..'9' } }
        if (words.isEmpty()) return null
        val matching = laws.filter { l ->
            val title = ArabicTextNormalizer.normalize(l.lawTitle + " " + l.instrument)
            words.all { w -> title.contains(w) }
        }
        if (matching.isEmpty()) return null
        // Only when every law that answers to those words has no text; otherwise the question is
        // about a law that is in the app, and the ordinary search answers it.
        if (matching.any { it.articleCount > 0 }) return null
        return matching.firstOrNull()
    }
}
