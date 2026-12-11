package com.maat.legal.util

/**
 * مطابقة بنك الأسئلة لصيغة سؤال طبيعية: الاستعلام بيتنضّف من كلمات السؤال اللي مش محتوى (تعريف،
 * إيه، بتاع)، وبعدها كل كلمة بتتطبّع وتتجذّع زي بحث المواد بالظبط، والسؤال بيدخل لو طابق نص
 * الكلمات أو أكتر — مش كلها زي الأول. والترتيب بالأكتر تطابقًا، فالأسئلة اللي فيها كل كلمات
 * الاستعلام بتيجي الأول.
 *
 * Matching the question bank to the way a question is actually asked: the query is stripped of the
 * words that frame a question rather than carry its content (تعريف، إيه، بتاع), every remaining word
 * is normalized and stemmed exactly as the article search does it, and a question qualifies when it
 * matches half its words or more — not all of them as before. The ranking puts the questions that
 * matched the most words first, so a question holding every word of the query still leads.
 */
object QbankSearch {

    /**
     * كلمات بتسأل عن التعريف أو بتحيط بالسؤال ومش محتوى: «تعريف القاعدة القانونية» و«القاعدة
     * القانونية» نفس السؤال. مخزّنة بصيغتها المطبّعة، وبتتقارن قبل التجذيع.
     *
     * Words that ask for a definition or wrap a question and carry no content: "تعريف القاعدة
     * القانونية" and "القاعدة القانونية" are the same question. Stored in normalized form and
     * compared before stemming.
     */
    private val FRAMING: Set<String> = listOf(
        "تعريف", "تعريفه", "عرف", "عرفه", "معني", "معناه", "مقصود", "مقصوده", "مفهوم", "مفهومه",
        "ايه", "بتاع", "بتاعه", "اشرح", "شرح", "وضح", "توضيح", "اذكر"
    ).map { ArabicTextNormalizer.normalize(it) }.toSet()

    /**
     * كلمات الاستعلام بعد التنضيف والتطبيع والتجذيع، من غير المكرر. القايمة الفاضية معناها إن
     * الاستعلام كله كلمات سؤال، فمفيش حاجة تتطابق معاها.
     *
     * The query's words after cleaning, normalization and stemming, with no repeats. An empty list
     * means the whole query is question framing, so there is nothing to match on.
     */
    fun terms(query: String?): List<String> =
        SmartSearch.tokens(query)
            .filter { it !in FRAMING && it !in SmartSearch.STOP_WORDS }
            .filter { token -> token.any { it !in '0'..'9' } }
            .map { SmartSearch.stem(it) }
            .filter { it.length >= 2 }
            .distinct()

    /** عدد كلمات الاستعلام اللي لازم السؤال يطابقها: النص لو الاستعلام أطول، وكلها لو قصير. */
    /** How many of the query's words a question has to match: half when the query is long, all when short. */
    internal fun need(words: Int): Int = if (words <= 2) words else (words + 1) / 2

    /**
     * الأسئلة المطابقة بالترتيب: الأكتر تطابقًا الأول، واللي بيتساوى في التطابق بيفضل بترتيب
     * الفهرس (الفرز مستقر).
     *
     * The matching questions in order: the most words matched first, and questions that match the
     * same number keep their index order (the sort is stable).
     */
    fun <T> rank(items: List<T>, query: String?, termsOf: (T) -> Set<String>): List<T> {
        val words = terms(query)
        if (words.isEmpty()) return emptyList()
        val need = need(words.size)
        val scored = ArrayList<Pair<T, Int>>()
        for (item in items) {
            val t = termsOf(item)
            var matched = 0
            for (w in words) if (w in t) matched++
            if (matched >= need) scored.add(item to matched)
        }
        return scored.sortedByDescending { it.second }.map { it.first }
    }
}
