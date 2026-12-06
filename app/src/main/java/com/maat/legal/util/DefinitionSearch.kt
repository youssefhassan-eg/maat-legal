package com.maat.legal.util

import android.content.Context
import com.maat.legal.lessons.LessonRepository

/**
 * Answers a "what is X" question from the bundled legal-language lessons, verbatim.
 *
 * A definition question used to come back as a scatter of unrelated statutes, which reads as if
 * the app misunderstood. Here the question is matched against the teaching sections instead, and
 * the paragraph that defines the term is returned as it is written in the lesson. Nothing is
 * paraphrased, and when no section matches, the caller is told plainly that the bundled content
 * has no definition rather than being shown unrelated laws.
 */
class DefinitionSearch(private val context: Context) {

    data class Answer(
        val lessonId: String,
        val lessonTitle: String,
        val heading: String,
        val paragraphs: List<String>,
        val score: Double,
        /** Set when the answer came from the definitions corpus rather than a lesson. */
        val definitionId: String? = null,
        val sourceLine: String = "",
        val verificationNote: String? = null
    )

    private class Doc(
        val lessonId: String,
        val lessonTitle: String,
        val heading: String,
        val paragraphs: List<String>,
        val tokens: Set<String>,
        val headingTokens: Set<String>,
        val flat: String
    )

    private var docs: List<Doc>? = null

    private fun docs(): List<Doc> {
        docs?.let { return it }
        val out = ArrayList<Doc>()
        val units = try { LessonRepository.curriculum(context) } catch (e: Exception) { emptyList() }
        for (u in units) for (l in u.lessons) {
            val id = l.lessonId ?: continue
            val lesson = try { LessonRepository.lesson(context, id) } catch (e: Exception) { null } ?: continue
            for (s in lesson.sections) {
                val body = s.paragraphs.joinToString(" ")
                val flat = ArabicTextNormalizer.normalize(s.heading + " " + body)
                out.add(
                    Doc(
                        lessonId = id,
                        lessonTitle = lesson.title,
                        heading = s.heading,
                        paragraphs = s.paragraphs,
                        tokens = tokens(flat).toSet(),
                        headingTokens =tokens(ArabicTextNormalizer.normalize(s.heading)).toSet(),
                        flat = " $flat "
                    )
                )
            }
        }
        docs = out
        return out
    }

    /** True when the question asks for a meaning rather than for an article. */
    fun isDefinitionQuestion(query: String): Boolean {
        val q = ArabicTextNormalizer.normalize(query)
        if (q.isBlank()) return false
        val words = tokens(q)
        if (words.isEmpty()) return false
        // A query that names an article number wants the article, not a definition;
        // otherwise short lookups such as "الماده 41 قانون عقوبات" were swallowed by the
        // four-word rule below and answered with "no definition for this term".
        if (ArticleReference.parse(query) != null) return false
        return MARKERS.any { q.contains(it) } || words.size <= 4
    }

    /**
     * The definitions corpus answers first: it is the section built for this, every entry carries
     * its source, and it is the file that grows. The lessons are the second place a definition can
     * come from. Empty means the bundled content has no definition for the term.
     */
    fun find(query: String, limit: Int = 1): List<Answer> {
        val fromCorpus = findInCorpus(query, limit)
        if (fromCorpus.isNotEmpty()) return fromCorpus
        val q = ArabicTextNormalizer.normalize(query)
        val asked = tokens(q).filter { it !in STOP }.map { stem(it) }.filter { it.length >= 3 }.distinct()
        if (asked.isEmpty()) return emptyList()
        val phrase = " " + q.replace(Regex("\\s+"), " ").trim() + " "
        val scored = ArrayList<Answer>()
        for (d in docs()) {
            var hit = 0
            for (t in asked) if (d.tokens.any { it == t || it.startsWith(t) }) hit++
            val coverage = hit.toDouble() / asked.size
            val headingHit = asked.count { a -> d.headingTokens.any { it == a || it.startsWith(a) } }
            val headingCoverage = headingHit.toDouble() / asked.size
            val exact = phrase.length > 4 && d.flat.contains(phrase)
            val score = coverage * 0.6 + headingCoverage * 0.4 + (if (exact) 0.25 else 0.0)
            // A section qualifies only when it covers the whole question, not one word of it.
            if (coverage >= 0.99 || (coverage >= 0.75 && headingCoverage >= 0.5)) {
                scored.add(Answer(d.lessonId, d.lessonTitle, d.heading, d.paragraphs, score))
            }
        }
        return scored.sortedByDescending { it.score }.take(limit)
    }

    /** Terms and variants of the corpus, matched by coverage of the question. */
    private fun findInCorpus(query: String, limit: Int): List<Answer> {
        val q = ArabicTextNormalizer.normalize(query)
        val asked = tokens(q).filter { it !in STOP }.map { stem(it) }.filter { it.length >= 3 }.distinct()
        if (asked.isEmpty()) return emptyList()
        val out = ArrayList<Answer>()
        for (e in com.maat.legal.lessons.DefinitionRepository.all(context)) {
            val names = listOf(e.term) + e.variants
            var best = 0.0
            for (name in names) {
                val nt = tokens(ArabicTextNormalizer.normalize(name)).filter { it !in STOP }.map { stem(it) }.filter { it.isNotBlank() }.toSet()
                if (nt.isEmpty()) continue
                val hit = asked.count { a -> nt.any { it == a || it.startsWith(a) || a.startsWith(it) } }
                val coverage = hit.toDouble() / asked.size
                val nameCoverage = hit.toDouble() / nt.size
                val score = coverage * 0.7 + nameCoverage * 0.3
                if (score > best) best = score
            }
            // The whole question has to land on the term, not one word of it.
            if (best >= 0.899) {
                out.add(
                    Answer(
                        lessonId = "",
                        lessonTitle = "",
                        heading = e.term,
                        paragraphs = listOf(e.definition),
                        score = best,
                        definitionId = e.id,
                        sourceLine = e.sourceLine,
                        verificationNote = e.verificationNote
                    )
                )
            }
        }
        // Two entries can carry the same name; the one marked canonical answers it. An entry that
        // is not canonical is dropped when a canonical entry matched and lists that entry's term
        // as one of its own names, so a search by name always lands on the canonical record.
        val all = com.maat.legal.lessons.DefinitionRepository.all(context).associateBy { it.id }
        fun norm(x: String) = ArabicTextNormalizer.normalize(x).trim()
        val canonicalNames = out.mapNotNull { (it.definitionId?.let { id -> all[id] }) }.filter { it.canonical }
            .flatMap { listOf(it.term) + it.variants }.map { norm(it) }.toSet()
        val kept = out.filter { a ->
            val e = a.definitionId?.let { id -> all[id] }
            e == null || e.canonical || norm(e.term) !in canonicalNames
        }
        return kept.sortedWith(
            compareByDescending<Answer> { (it.definitionId?.let { id -> all[id] })?.canonical == true }.thenByDescending { it.score }
        ).take(limit)
    }

    private fun tokens(s: String): List<String> =
        s.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }

    private fun stem(w: String): String {
        var x = w
        for (p in PREFIXES) if (x.length - p.length >= 3 && x.startsWith(p)) { x =x.substring(p.length); break }
        for (s in SUFFIXES) if (x.length - s.length >= 3 && x.endsWith(s)) { x =x.substring(0, x.length - s.length); break }
        return x
    }

    private companion object {
        val MARKERS = listOf("تعريف", "يعني", "معني", "معنى", "ما هي", "ما هو", "المقصود", "عرف اشرح لي معني")
        val STOP = setOf("ما", "هي", "هو", "اي", "ايه", "إيه", "التي", "الذي", "في", "من", "على", "عن", "تعريف", "معنى", "معني", "يعني", "المقصود", "عرف", "اشرح", "لي", "و", "او", "هل", "دي", "ده")
        val PREFIXES = listOf("وال", "بال", "كال", "فال", "ال", "و", "ب", "ل", "ك", "ف")
        val SUFFIXES = listOf("ات", "ون", "ين", "ان", "ها", "هم", "ه", "ي")
    }
}
