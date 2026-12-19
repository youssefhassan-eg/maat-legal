package com.maat.legal.data

import android.content.Context
import com.maat.legal.model.LawArticle
import com.maat.legal.util.ArabicTextNormalizer
import com.maat.legal.util.SynonymExpander

/**
 * البحث في المواد: بناء شرط البحث العربي، المرادفات، وترتيب النتائج. اتطلع من كلاس قاعدة البيانات
 * الكبير ومفيش فيه أي تغيير في السلوك.
 */
class ArticleSearchStore(base: Context) {

    private val context: Context = base.applicationContext
    // الاتصال بياخد من MaatDatabase كل مرة، فلو حد صفّر الـsingleton (الاختبارات) مفيش مقبض قديم.
    // The connection comes from MaatDatabase every time, so a reset singleton (tests) leaves no
    // stale handle behind.
    private val db: MaatDatabase get() = MaatDatabase.getInstance(context)

    /**
     * شرط البحث: مصدر واحد للبحث والعدّ. قبل كده كان في نسختين، وواحدة منهم مابتعرفش حالة «رقم مادة
     * مع قانون» أصلًا، فكان العدد يطلع أكبر من الصفوف (١٩٨٩ مقابل ١٤٩٧ في «المادة 3»).
     * The search filter: one source for both the search and the count. There used to be two copies, and
     * one of them did not handle the "article number with a law" case at all, so the count came out
     * bigger than the rows (1989 against 1497 for «المادة 3»).
     */
    private class Filter(
        val where: String,
        val args: ArrayList<String>,
        val match: String,
        val exactNumberKey: String
    )

    private fun filterOf(text: String, lawId: String?): Filter {
        val ref = com.maat.legal.util.ArticleReference.parse(text)
        val refLaws = if (ref != null && ref.lawWords.isNotEmpty()) {
            com.maat.legal.util.ArticleReference.matchLaws(ref.lawWords, lawTitles())
        } else emptyList()
        // A number with a law name that is one of ours goes straight to that article.
        // رقم مادة لوحده مع قانون مطلوب بيروح على المادة نفسها على طول، مش بحث نصي.
        // An article number on its own with a law asked for goes straight to that article.
        val direct = ref != null && (refLaws.isNotEmpty() || (lawId != null && ref.lawWords.isEmpty()))
        val numberKey = ref?.key ?: ArabicTextNormalizer.articleNumberSearchKey(text)
        // A number on its own (maybe with "مادة" and glue words) searches by the number.
        // A number beside real words keeps the words too: "الحبس 3 سنوات" is a topic search.
        val normalized = if (ref != null && ref.lawWords.isEmpty()) ref.number else ArabicTextNormalizer.normalize(text)

        var where: StringBuilder
        val args: ArrayList<String>
        if (direct) {
            val built = directWhere(ref!!, refLaws, lawId)
            where = built.first
            args = built.second
        } else {
            val built = likeWhere(text, normalized, numberKey, ref)
            where = built.first
            args = built.second
        }

        if (lawId != null) {
            where.append(" AND a.law_id = ?")
            args.add(lawId)
        }

        // An exact article-number match ("53", "المادة 53") is hoisted above every
        // row whose body merely contains that number.
        val exactNumberKey = if (ref != null) numberKey else ""

        // الفهرس بيضيف نتايج، مابيشيلش: الـLIKE بيفضل هو الأساس، ونتايج الفهرس بتتضم له وبتتقدم
        // في الترتيب. مجموعة النتايج عمرها ما تضيق بسبب الفهرس — الزيادة في بحث قانوني أحسن من النقص.
        // The index adds results, it never removes any: the LIKE stays the base, the index results are
        // added to it and ordered first. The result set never narrows because of the index - in legal
        // search a few extra rows beat a missing one.
        val match = if (!direct && normalized.isNotEmpty() && wordIndexReady()) matchOf(normalized) else ""
        if (match.isNotEmpty()) {
            where = StringBuilder("(($where) OR a.id IN (SELECT docid FROM articles_fts WHERE articles_fts MATCH ?))")
            args.add(match)
        }
        return Filter(where.toString(), args, match, exactNumberKey)
    }

    /**
     * شرط «رقم مادة مع قانون»: بيروح على المادة نفسها، ومابيدوّرش في النص.
     * The "article number with a law" filter: it goes to the article itself and does not search text.
     */
    private fun directWhere(
        ref: com.maat.legal.util.ArticleReference.Parsed,
        refLaws: List<String>,
        lawId: String?
    ): Pair<StringBuilder, ArrayList<String>> {
        // «مكرر» و«مكررًا» رقم واحد: الملف بيرقّم بالمكرر بالتنوين، والقارئ بيكتبه من غيره.
        // "مكرر" and "مكررًا" are the same number: the file numbers with the tanween, the reader types without it.
        // الأقواس هنا مش تكرار: `lawId!!` بيتنفذ بس لما مفيش قانون مذكور في الاستعلام، لأن الشاشة
        // ممكن تيجي بقانون مذكور بالاسم من غير فلتر. لو الـ`!!` اتنفذ قبل الـif كان بيرمي NPE.
        // The `!!` here is not redundant: it runs only when the query names no law, because a screen can
        // arrive with a law named in the text and no filter. Evaluating it before the if threw an NPE.
        val laws = if (refLaws.isNotEmpty()) refLaws else listOf(lawId!!)
        val where = StringBuilder(
            "((a.article_number_search = ? OR a.article_number_search = ? || 'ا') AND a.law_id IN (" +
                laws.joinToString(",") { "?" } + "))"
        )
        val args = ArrayList<String>()
        args.add(ref.key)
        args.add(ref.key)
        args.addAll(laws)
        return where to args
    }

    /**
     * شرط البحث النصي: النص كامل، وكل كلمة في أي مكان، والمرادفات، والرقم.
     * The text filter: the whole query, every word anywhere, the synonyms, and the number.
     */
    private fun likeWhere(
        text: String,
        normalized: String,
        numberKey: String,
        ref: com.maat.legal.util.ArticleReference.Parsed?
    ): Pair<StringBuilder, ArrayList<String>> {
        val where = StringBuilder()
        val args = ArrayList<String>()
        if (normalized.isEmpty()) {
            where.append("1 = 1")
            return where to args
        }
        // The whole search block must be wrapped in ONE outer pair of parentheses.
        // Without it SQL applies AND before OR, so "AND law_id = ?" would filter only
        // the last OR branch and rows from other laws would leak into a filtered search.
        val like = "%$normalized%"
        where.append("((a.normalized_text LIKE ? OR a.normalized_chapter LIKE ?")
        args.add(like)
        args.add(like)
        if (numberKey.isNotEmpty()) {
            where.append(" OR a.article_number_search LIKE ?")
            args.add("%$numberKey%")
        }
        if (ref == null || ref.lawWords.isNotEmpty()) {
            // Every word, anywhere in the article, in any order: "نائبا يعين" finds "يعين نائبا".
            // Punctuation, a missing or extra ال, and word order no longer matter.
            // A letter held too long ("الموووت") matches its collapsed form ("الموت") as well.
            val words = searchWords(normalized)
            if (words.size >= 2) {
                where.append(" OR (")
                words.forEachIndexed { i, w ->
                    if (i > 0) where.append(" AND ")
                    val variants = ArabicTextNormalizer.repeatedLetterVariants(w)
                    if (variants.isNotEmpty()) {
                        where.append("(")
                        where.append("a.normalized_text LIKE ?")
                        args.add("%$w%")
                        for (v in variants) {
                            where.append(" OR a.normalized_text LIKE ?")
                            args.add("%$v%")
                        }
                        where.append(")")
                    } else {
                        where.append("a.normalized_text LIKE ?")
                        args.add("%$w%")
                    }
                }
                where.append(")")
            } else if (words.size == 1) {
                // One word only: the whole-query LIKE above needs the exact spelling, so a
                // lengthened letter gets its own branch or the misspelling finds nothing.
                for (v in ArabicTextNormalizer.repeatedLetterVariants(words[0])) {
                    where.append(" OR a.normalized_text LIKE ?")
                    args.add("%$v%")
                }
            }
        }
        appendSynonyms(where, args, text, "a.")
        where.append("))")
        return where to args
    }

    /** الفهرس موجود فعلًا على الجهاز. / The word index really exists on this device. */
    private fun wordIndexReady(): Boolean = try {
        db.readableDatabase.rawQuery(
            "SELECT name FROM sqlite_master WHERE type='table' AND name='articles_fts'", null
        ).use { it.moveToFirst() }
    } catch (e: Exception) {
        false
    }

    /**
     * استعلام المطابقة: كل كلمة بين علامتي تنصيص عشان رموز المستخدم ماتتكسرش كصيغة FTS، والكلمات
     * بتتوصل بـAND زي ما البحث بيعمل.
     * The match query: every word in quotes so the user's punctuation never breaks the FTS syntax, with
     * the words joined by AND the way search already works.
     */
    private fun matchOf(normalized: String): String =
        searchWords(normalized).joinToString(" AND ") { "\"" + it.replace("\"", "") + "\"" }

    /**
     * @param query free text, an article number, or blank to browse
     * @param lawId null means every law ("كل القوانين")
     */
    fun searchArticles(query: String?, lawId: String?, limit: Int = 200): List<LawArticle> {
        val filter = filterOf((query ?: "").trim(), lawId)
        val args = ArrayList(filter.args)
        val indexOrder = if (filter.match.isNotEmpty()) {
            "CASE WHEN a.id IN (SELECT docid FROM articles_fts WHERE articles_fts MATCH ?) THEN 0 ELSE 1 END, "
        } else ""
        val exactOrder = if (filter.exactNumberKey.isNotEmpty()) "CASE WHEN a.article_number_search = ? THEN 0 ELSE 1 END, " else ""
        val orderBy = "ORDER BY " + indexOrder + exactOrder + "l.hierarchy_level ASC, l.law_title ASC, a.sort_order ASC "
        if (indexOrder.isNotEmpty()) args.add(filter.match)          // in SQL text order, after the WHERE args
        if (exactOrder.isNotEmpty()) args.add(filter.exactNumberKey)

        val sql = "SELECT a.id, a.law_id, l.law_title, a.article_number, a.chapter, a.text, a.sort_order, " +
            "a.marker, a.note, a.amendment_text, l.status_line, l.status_warn, l.source_official, l.verification, l.last_verified_at, a.amend_history, l.source_url, l.in_force " +
            "FROM articles a JOIN laws l ON l.law_id = a.law_id " +
            "WHERE ${filter.where} " + orderBy + "LIMIT ?"
        args.add(limit.toString())

        return ArticleRows.map(db.readableDatabase.rawQuery(sql, args.toTypedArray()))
    }

    private fun lawTitles(): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        db.readableDatabase.rawQuery("SELECT law_id, law_title || ' ' || instrument FROM laws", null).use { c ->
            while (c.moveToNext()) out.add(c.getString(0) to c.getString(1))
        }
        return out
    }

    /** Query words worth matching: punctuation off, a leading ال off, question and filler words dropped. */
    private fun searchWords(normalized: String): List<String> {
        val all = normalized.split(Regex("[^\\u0621-\\u064A0-9]+")).filter { it.isNotEmpty() }
        val kept = all.filter { it !in com.maat.legal.util.SmartSearch.STOP_WORDS }
        // "يعرض عليه" keeps one word once the filler is dropped; ANDing what is left must
        // still use both words, or the two-word lookup finds nothing.
        return (if (kept.size >= 2 || all.size <= 1) kept else all)
            .map { if (it.startsWith("ال") && it.length > 4) it.substring(2) else it }
            .filter { it.length >= 2 }.distinct().take(8)
    }

    /** Adds OR branches for the formal terms behind colloquial wording; offline, from the bundled asset. */
    private fun appendSynonyms(where: StringBuilder, args: ArrayList<String>, text: String, prefix: String) {
        for (term in com.maat.legal.util.SynonymExpander.get(context.applicationContext).expand(text)) {
            where.append(" OR ${prefix}normalized_text LIKE ?")
            args.add("%$term%")
        }
    }

    fun countArticles(query: String?, lawId: String?): Int {
        // نفس شرط البحث بالحرف، فالعدد اللي الشاشة بتقوله بيساوي الصفوف اللي بترجع.
        // The very same filter the search uses, so the number the screen says equals the rows.
        val filter = filterOf((query ?: "").trim(), lawId)
        db.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM articles a WHERE ${filter.where}",
            filter.args.toTypedArray()
        ).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }
}
