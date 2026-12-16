package com.maat.legal.util

import com.maat.legal.model.LawArticle
import kotlin.math.ln

/**
 * Offline relevance search over the bundled laws. Pure Kotlin, no network, no model.
 *
 * It only ranks articles that exist in the corpus and returns them untouched: it never
 * writes, summarises or rewords legal text.
 *
 * Pipeline, identical for documents and queries:
 * 1. ArabicTextNormalizer.normalize (tashkeel, tatweel, alef/hamza/yaa/taa forms, digits)
 * 2. tokenize on anything that is not an Arabic letter or digit
 * 3. drop stopwords (question words, particles, pronouns)
 * 4. light stemming: strip one or two prefixes (ال وال بال كال فال لل و ب ل ك ف) and one
 * suffix (ات ون ين ان ها هم ه ي), only while at least 3 letters remain
 * Ranking: BM25 (k1 1.2, b 0.75) over article text plus chapter heading (heading counted twice),
 * scaled by how many of the query terms were found, plus boosts for a law-name match, an
 * article-number match and a consecutive-word match.
 */
class SmartSearch(
    articles: List<LawArticle>,
    private val synonyms: SynonymExpander? = null,
    private val questions: QuestionIndex? = null
) {

    data class Hit(val article: LawArticle, val score: Double)

    private class Doc(val article: LawArticle, val tf: Map<String, Int>, val len: Int, val titleTerms: Set<String>, val numberKey: String, val flat: String)

    private val docs: List<Doc>
    private val df = HashMap<String, Int>()
    private val avgLen: Double
    private val lawNameTerms: Set<String>

    init {
        val built = ArrayList<Doc>(articles.size)
        for (a in articles) {
            val tf = HashMap<String, Int>()
            var len = 0
            for (t in terms(a.text)) { tf.merge(t, 1, Int::plus); len++ }
            for (t in terms(a.chapter)) { tf.merge(t, 2, Int::plus); len += 2 }
            val title = terms(a.lawTitle).toSet()
            built.add(Doc(a, tf, len, title, ArabicTextNormalizer.articleNumberSearchKey(a.articleNumber),
                " " + tokens(a.text).joinToString(" ") + " "))
            for (t in tf.keys) df.merge(t, 1, Int::plus)
        }
        docs = built
        lawNameTerms = built.flatMap { it.titleTerms }.filter { it !in TITLE_IGNORE }.toSet()
        avgLen = if (built.isEmpty()) 1.0 else built.sumOf { it.len }.toDouble() / built.size
    }

    fun search(query: String, limit: Int = 20): List<Hit> {
        // "الماده 41 قانون عقوبات" is an address, not a bag of words: the number, the
        // instruction words and the law name each play a different part.
        val ref = ArticleReference.parse(query)
        val rawTokens = tokens(query)
        val digitTokens = if (ref != null) listOf(ref.number) else rawTokens.filter { it.all { c -> c in '0'..'9' } }
        val wantsMukarar = rawTokens.contains(MUKARRAR) || (ref != null && ref.key !=ref.number)
        val baseWords = (if (ref != null) ref.lawWords
            else rawTokens.filter { it !in digitTokens && !(it == MUKARRAR &&digitTokens.isNotEmpty()) })
            .filter { it !in STOP }
            .map { stem(it) }
            .filter { it.length >= 2 }
            .distinct()
        // Laws whose title carries the law words, so the exact article in them ranks first.
        val refLawIds: Set<String>? = if (ref != null && ref.lawWords.isNotEmpty()) {
            ArticleReference.matchLaws(ref.lawWords, docs.map { it.article.lawId to it.article.lawTitle }.distinct())
                .toSet().ifEmpty { null }
        } else null
        // Colloquial wording: add the formal terms, and drop query words no article contains.
        val extra = (synonyms?.expand(query) ?: emptyList())
            .flatMap { it.split(" ") }.filter { it !in STOP }.map { stem(it) }.filter { it.length >= 2 }
        val allWords = if (extra.isEmpty()) baseWords
            else (baseWords.filter { (df[it] ?: 0) > 0 } + extra).distinct()
        // Terms that name a law ("الدستور") steer toward that law instead of counting as content.
        val lawWords = allWords.filter { it in lawNameTerms }
        val contentWords = allWords.filter { it !in lawNameTerms }
        val words = if (contentWords.isNotEmpty()) contentWords else allWords
        val steer = if (contentWords.isNotEmpty()) lawWords else emptyList()
        if (words.isEmpty() && digitTokens.isEmpty()) return emptyList()

        // A letter held too long ("الموووت") is one typing slip, not another word: the plausible
        // intended spellings count as the same term when articles actually contain them.
        val variants: List<List<String>> = words.map { w ->
            val vs = ArabicTextNormalizer.repeatedLetterVariants(w).filter { (df[it] ?: 0) > 0 }
            if (vs.isEmpty()) listOf(w) else listOf(w) + vs
        }
        val n = docs.size.toDouble()
        // أسئلة بنك الأسئلة: السؤال اللي بيطابق استعلام المستخدم بيرفع المادة اللي هو مربوط بيها.
        // Question-bank wording: a question that matches the query lifts the article it points to.
        val questionScores = questions?.scores(query).orEmpty()
        val out = ArrayList<Hit>()
        for (d in docs) {
            var bm = 0.0
            var matched = 0
            for (i in words.indices) {
                val f = variants[i].firstNotNullOfOrNull { d.tf[it] } ?: continue
                val w = variants[i].first { d.tf[it] != null }
                matched++
                val dfw = (df[w] ?: 1).toDouble()
                val idf = ln(1.0 + (n - dfw + 0.5) / (dfw + 0.5))
                bm += idf * (f * (K1 + 1)) / (f + K1 * (1 - B + B * d.len / avgLen))
            }
            var score = 0.0
            if (words.isNotEmpty()) {
                val frac = matched.toDouble() / words.size
                score = bm * (0.4 + 0.6 * frac)
                // Law-name boost counts toward matching too: "دستور رئيس" finds the constitution.
                if (steer.isNotEmpty()) {
                    val titleHits = steer.count { it in d.titleTerms }
                    if (titleHits > 0) score += 2.0 * titleHits else score *= 0.5
                }
                // Words next to each other in the query and in the article.
                if (words.size >= 2 && matched >= 2) {
                    for (i in 0 until words.size - 1) {
                        if (d.flat.contains(" ${words[i]} ${words[i + 1]} ")) score += 0.8
                    }
                }
                // A law-name-only match with no body match is too weak to list.
                if (matched == 0) score = 0.0
            }
            for (dg in digitTokens) {
                val exact = if (wantsMukarar) dg + MUKARRAR else dg
                val other = if (wantsMukarar) dg else dg + MUKARRAR
                if (d.numberKey == exact) score += 25.0
                else if (d.numberKey == other) score += 8.0
            }
            // Number plus a law name that resolves: that article, in that law, is the answer.
            if (refLawIds != null && ref != null && d.article.lawId in refLawIds &&d.numberKey == ref.key) score += 1000.0
            // تعزيز السؤال جايز يخلي مادة ملهاش تطابق نصي تدخل النتيجة، وده المقصود: الطالب بيسأل
            // بكلامه، والسؤال في البنك هو اللي بيوصّله للمادة.
            // The question boost may bring in an article with no textual match, which is the point:
            // the student asks in their own words and the bank's question leads to the article.
            if (questionScores.isNotEmpty()) {
                val qb = questionScores[d.article.lawId + "|" + d.article.articleNumber.trim()]
                if (qb != null) score += 6.0 * qb
            }
            if (score > 0.0) out.add(Hit(d.article, score))
        }
        out.sortWith(compareByDescending<Hit> { it.score }
            .thenBy { it.article.lawTitle }.thenBy { it.article.sortOrder })
        return if (out.size > limit) out.subList(0, limit) else out
    }
    companion object {
        private const val K1 = 1.2
        private const val B = 0.75
        private const val MUKARRAR = "مكرر"
        private val SPLIT = Regex("[^\\u0621-\\u064A0-9]+")

        // Stored in normalized form (alef, yaa, haa unified).
        val STOP_WORDS: Set<String> get() = STOP
        private val STOP: Set<String> = ("في من على الي عن ان او ما ماذا هل هو هي هم هن هذا هذه ذلك تلك الذي التي الذين اللذان " +
            "كل بعد قبل ثم كما لا لم لن قد كان كانت يكون تكون عند حتي اذا اذ اي كيف متي لماذا اين مع بين ضد دون " +
            "غير بل لكن او ام ايضا فقط هناك هنا نحن انا انت انتم الي لدي له لها لهم به بها بهم فيه فيها منه منها عليه عليها " +
            "ماده الماده المواد مواد يتم يجب يجوز عليهم بشان بخصوص حول اريد ابحث عن اعرف اعرفه عايز اشوف ممكن لو " +
            // سؤال الطالب بالعامية المصرية: «إيه» و«ازاي» و«امتى» كلمات بتسأل، مش كلمات بتتدور في نص المادة،
            // وكانت بتتحسب معاهم فالسؤال كله بيرجع صفر نتيجة. و«إيه» في النص الرسمي هي «أية» بمعنى «أي»،
            // فوجودها في البحث مابيضيفش معنى قانوني.
            // The student's Egyptian question words ask; they are not searched for inside the article text,
            // and counting them made whole questions return nothing. In formal text «إيه» is «أية» ("any"),
            // so keeping it adds no legal meaning to a query.
            "ايه ازاي ليه ليش امتي فين مين يعني عايزه قاللي قولي بتاع بتاعه").split(" ").map { ArabicTextNormalizer.normalize(it) }.toSet()

        // Words that appear in law names but say nothing about which law is meant.
        private val TITLE_IGNORE = setOf("قانون", "مصري", "مصر", "جمهوريه", "عربيه")

        private val PREFIXES = listOf("وبال", "وال", "بال", "كال", "فال", "لل", "ال", "و", "ب", "ل", "ك", "ف")
        private val SUFFIXES = listOf("ات", "ون", "ين", "ان", "ها", "هم", "ه", "ي")

        fun tokens(s: String?): List<String> =
            ArabicTextNormalizer.normalize(s).split(SPLIT).filter { it.isNotEmpty() }

        fun stem(word: String): String {
            if (word.all { it in '0'..'9' }) return word
            var w = word
            repeat(2) {
                for (p in PREFIXES) {
                    // single-letter prefixes only on longer words so short words survive
                    val min = if (p.length == 1) 5 else 3
                    if (w.startsWith(p) && w.length - p.length >= min) { w =w.substring(p.length); break }
                }
            }
            for (s in SUFFIXES) {
                if (w.endsWith(s) && w.length - s.length >= 3) { w = w.substring(0, w.length -s.length); break }
            }
            return w
        }

        fun terms(s: String?): List<String> =
            tokens(s).filter { it !in STOP && !it.all { c -> c in '0'..'9' } }.map { stem(it) }.filter { it.length >= 2 }
    }
}
