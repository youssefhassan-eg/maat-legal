package com.maat.legal

import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.model.LawArticle
import com.maat.legal.util.ArabicTextNormalizer
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Every spelling a person might type for an article that exists must find it.
 * Targets are real articles from the bundled corpus; the report goes to /tmp/search_report.txt.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SearchAccuracyTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context> ()

    private fun toIndic(s: String) = s.map { if (it in '0'..'9') ('\u0660' + (it - '0')) else it }.joinToString("")
    private fun toPersian(s: String) = s.map { if (it in '0'..'9') ('\u06F0' + (it - '0')) else it }.joinToString("")

    private fun numberForms(n: String): List<Pair<String, String>> = listOf(
        "plain" to n, "indic" to toIndic(n), "persian" to toPersian(n),
        "المادة" to "المادة $n", "مادة" to "مادة $n", "المادة indic" to "المادة ${toIndic(n)}",
        "الماده (ha)" to "الماده $n", "المادة رقم" to "المادة رقم $n", "مادة رقم" to "مادة رقم $n",
        "رقم" to "رقم $n", "م" to "م $n", "م." to "م. $n", "م/" to "م/$n", "م indic" to "م ${toIndic(n)}",
        "المادة no space" to "المادة$n", "extra spaces" to " المادة $n ", "ماده tatweel" to "المـادة $n",
        "المادة colon" to "المادة: $n", "المادة dash" to "المادة - $n", "ال tashkeel" to "ٱلْمَادَّةُ $n"
    )

    @Test fun numberQueriesFindTheArticle() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val db = com.maat.legal.data.Db.search(ctx)
        val all = db.searchArticles(null, null, 100000)
        val laws = all.groupBy { it.lawId }
        val targets = ArrayList<LawArticle>()
        for ((_, arts) in laws) {
            val numeric = arts.filter { it.articleNumber.trim().all { c -> c in '0'..'9' } &&it.articleNumber.isNotBlank() }
            if (numeric.isEmpty()) continue
            targets += numeric[numeric.size / 2]
            targets += numeric.first()
        }
        val fails = LinkedHashMap<String, MutableList<String>>()
        var total = 0
        for (t in targets) for ((label, q) in numberForms(t.articleNumber.trim())) {
            total++
            val scoped = db.searchArticles(q, t.lawId, 200)
            val global = db.searchArticles(q, null, 200).take(60)
            val okScoped = scoped.firstOrNull()?.let { it.articleNumber.trim() ==t.articleNumber.trim() } == true
            val okGlobal = global.any { it.lawId == t.lawId && it.articleNumber.trim() ==t.articleNumber.trim() }
            if (!okScoped) fails.getOrPut("scoped-first: $label") { ArrayList() }.add("${t.lawId} ${t.articleNumber} q='$q'")
            if (!okGlobal) fails.getOrPut("global-top60: $label") { ArrayList() }.add("${t.lawId} ${t.articleNumber} q='$q'")
        }
        val sb = StringBuilder("number queries: $total, failing groups: ${fails.size}\n")
        fails.forEach { (k, v) -> sb.append("$k -> ${v.size} fails, e.g. ${v.first()}\n") }
        java.io.File("/tmp/search_numbers.txt").writeText(sb.toString())
        assertTrue(sb.toString(), fails.isEmpty())
    }

    private fun words(a: LawArticle) = ArabicTextNormalizer.normalize(a.text).split(Regex(" [^\\u0621-\\u064A]+")).filter { it.length >= 3 }

    private fun variants(a: LawArticle): List<Pair<String, String>> {
        // The phrase is matched with LIKE against the normalized text, so its three words must
        // be adjacent there with single spaces; a window that spans a comma never matches.
        val norm = ArabicTextNormalizer.normalize(a.text)
        val w = norm.split(Regex("[^\\u0621-\\u064A]+")).filter { it.length >= 3 }
        if (w.size < 8) return emptyList()
        var phrase: String? = null
        var start = 2
        for (i in 2..w.size - 3) {
            val candidate = w.subList(i, i + 3).joinToString(" ")
            if (norm.contains(candidate)) { phrase = candidate; start = i; break }
        }
        if (phrase == null) return emptyList()
        // The far word must differ from the near one; a repeated word ("ولا ولا") collapses
        // to a single search term and no longer tests a two-word lookup.
        // الكلمة البعيدة لازم تختلف عن القريبة بعد نفس التحويل اللي البحث بيعمله (شيل «ال»)،
        // وإلا الاستعلام يبقى كلمة واحدة مكررة والاختبار يفشل على نص سليم.
        // The far word must differ from the near one after the same key the search builds
        // (dropping a leading "ال"); otherwise the query collapses to one repeated word and the
        // test fails on sound content.
        fun searchKey(word: String): String {
            val n = ArabicTextNormalizer.normalize(word)
            return if (n.startsWith("ال") && n.length > 4) n.substring(2) else n
        }
        val nearKey = searchKey(w[start])
        val far = (start + 4 until w.size).firstOrNull { searchKey(w[it]) != nearKey }
            ?: (0 until w.size).firstOrNull { searchKey(w[it]) != nearKey }
            ?: return emptyList()
        val spread = listOf(w[start], w[far])
        return listOf(
            "phrase" to phrase,
            "tashkeel" to phrase.map { "$it\u064E" }.joinToString(""),
            "tatweel" to phrase.map { "$it\u0640" }.joinToString(""),
            "alef-hamza" to phrase.replace('ا', 'أ'),
            "alef-under" to phrase.replace('ا', 'إ'),
            "ta-to-ha" to phrase.replace('ة', 'ه'),
            "ha-to-ta" to phrase.replace('ه', 'ة'),
            "ya-to-maqsura" to phrase.replace('ي', 'ى'),
            "maqsura-to-ya" to phrase.replace('ى', 'ي'),
            "persian-ya-kaf" to phrase.replace('ي', 'ی').replace('ك', 'ک'),
            "extra spaces" to " " + phrase.replace(" ", " ") + " ",
            "punctuation" to "«$phrase»،؟",
            "reversed order" to phrase.split(" ").reversed().joinToString(" "),
            "non-adjacent words" to spread.joinToString(" "),
            "drop al" to phrase.split(" ").joinToString(" ") { if (it.startsWith("ال") &&it.length > 4) it.substring(2) else it },
            "add al" to phrase.split(" ").joinToString(" ") { if (!it.startsWith("ال" ))"ال$it" else it },
            "mid-word partial" to w[3].let { it.substring(1, maxOf(2, it.length - 1)) },
            // A letter held too long: the phrase's middle word with its middle letter doubled.
            "lengthened letter" to phrase.split(" ").let { parts ->
                val mid = parts[1]
                val long = mid.substring(0, mid.length / 2 + 1) + mid[mid.length / 2] +mid.substring(mid.length / 2 + 1)
                listOf(parts[0], long, parts[2]).joinToString(" ")
            }
        )
    }

    @Test fun textQueriesFindTheArticle() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val db = com.maat.legal.data.Db.search(ctx)
        val all = db.searchArticles(null, null, 100000)
        val picks = all.filter { it.text.length in 120..900 }.let { l -> (0 until 60).map { l[(it * l.size) / 60] } }
        val fails = LinkedHashMap<String, MutableList<String>>()
        var total = 0
        for (a in picks) for ((label, q) in variants(a)) {
            total++
            val res = db.searchArticles(q, a.lawId, 5000)
            if (res.none { it.id == a.id }) fails.getOrPut(label) { ArrayList() }.add("${a.lawId} ${a.articleNumber} q='$q'")
        }
        val sb = StringBuilder("text queries: $total, failing groups: ${fails.size}\n")
        fails.forEach { (k, v) -> sb.append("$k -> ${v.size} fails, e.g. ${v.first()}\n") }
        java.io.File("/tmp/search_text.txt").writeText(sb.toString())
        assertTrue(sb.toString(), fails.isEmpty())
    }

    /**
     * The queries the doctor actually typed: article 14 of the Penal Code (eg_penal_58_1937)
     * must come first, whichever spelling of "article" and "penal code" he used and whether
     * the digits are Latin or Arabic-Indic.
     */
    @Test fun doctorQueriesFindPenalArticle14() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val db = com.maat.legal.data.Db.search(ctx)
        val queries = listOf(
            "المادة رقم 14 قانون عقوبات", // what he said
            "الماده 14 قانون عقوبات", // the screenshot: no ta marbuta, Latin digits
            "مادة 14 عقوبات",
            "المادة ١٤ قانون العقوبات",
            "14 عقوبات",
            "م 14 عقوبات"
        )
        val fails = ArrayList<String>()
        val sb = StringBuilder()
        val engine by lazy {
            val all = db.searchArticles(null, null, 100000)
            com.maat.legal.util.SmartSearch(all, com.maat.legal.util.SynonymExpander.get(ctx))
        }
        for (q in queries) {
            val rows = db.searchArticles(q, null, 50)
            val first = rows.firstOrNull()
            val dbOk = first != null && first.lawId == "eg_penal_58_1937" &&first.articleNumber.trim() == "14"
            if (!dbOk) fails.add("db q='$q' first=${first?.lawId} ${first?.articleNumber}")
            sb.append("db q='$q' -> ${first?.lawId} ${first?.articleNumber}\n")
            val hits = engine.search(q, 10)
            val top = hits.firstOrNull()?.article
            val engineOk = top != null && top.lawId == "eg_penal_58_1937" &&top.articleNumber.trim() == "14"
            if (!engineOk) fails.add("engine q='$q' first=${top?.lawId} ${top?.articleNumber}")
            sb.append("engine q='$q' -> ${top?.lawId} ${top?.articleNumber} score=${hits.firstOrNull()?.score}\n")
        }
        assertTrue(sb.toString(), fails.isEmpty())
    }

    /** The doctor's call: an article number that a named law does not hold says "no results".*/
    @Test fun missingArticleInNamedLawReturnsNoResults() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val db = com.maat.legal.data.Db.search(ctx)
        val rows = db.searchArticles("المادة 999 عقوبات", null, 50)
        assertTrue(
            "expected no article, got ${rows.firstOrNull()?.lawId} ${rows.firstOrNull()?.articleNumber}",
            rows.none { it.articleNumber.trim() == "999" }
        )
        val engine = com.maat.legal.util.SmartSearch(db.searchArticles(null, null, 100000))
        val hits = engine.search("م 999 عقوبات", 10)
        assertTrue(
            "engine returned ${hits.firstOrNull()?.article?.lawId} ${hits.firstOrNull()?.article?.articleNumber}",
            hits.none { it.article.lawId == "eg_penal_58_1937" &&it.article.articleNumber.trim() == "999" }
        )
    }

    /**
     * Holding a letter too long is the slip the doctor named: "الموووت" for "الموت".
     * The misspelled word must still find its articles, alone and beside other words,
     * through the database and through the ranking engine.
     */
    @Test fun repeatedLettersFindTheArticle() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val db = com.maat.legal.data.Db.search(ctx)
        val all = db.searchArticles(null, null, 100000)
        val engine = com.maat.legal.util.SmartSearch(all)
        val fails = ArrayList<String>()
        // One lengthened word, alone: the whole-query match needs the collapsed branch.
        val solo = db.searchArticles("الموووت", null, 500)
        if (solo.none { ArabicTextNormalizer.normalize(it.text).contains("موت") }) {
            fails.add("db solo 'الموووت' found no article containing 'موت'")
        }
        val engSolo = engine.search("الموووت", 10)
        if (engSolo.none { ArabicTextNormalizer.normalize(it.article.text).contains("موت") }) {
            fails.add("engine solo 'الموووت' found no article containing 'موت'")
        }
        // A lengthened word inside a longer query: the per-word match needs the collapsed form.
        var total = 0
        val picks = all.filter { it.text.length in 150..900 }.let { l -> (0 until 40).map { l[(it * l.size) / 40] } }
        for (a in picks) {
            val ws = words(a).filter { it.length >= 4 }.distinct()
            if (ws.size < 2) continue
            val target = ws.maxByOrNull { it.length }!!
            val i = target.length / 2
            val long = target.substring(0, i) + target[i] + target[i] + target.substring(i +1)
            if (long == target) continue
            // The second word stays a content word so the engine keeps two terms to rank with.
            val other = ws.firstOrNull { it != target && it !in com.maat.legal.util.SmartSearch.STOP_WORDS }
                ?: ws.first { it != target }
            total++
            val q = "$long $other"
            if (db.searchArticles(q, a.lawId, 5000).none { it.id == a.id }) fails.add("db q='$q' missed ${a.lawId} ${a.articleNumber}")
            // The engine only has to show the misspelled term still reaches the article; where a
            // generic second word ("المحكمة") ranks it among hundreds of matches is BM25's call.
            if (engine.search(q, 200).none { it.article.id == a.id }) fails.add("engine q='$q' missed ${a.lawId} ${a.articleNumber}")
        }
        assertTrue("repeated-letter queries: $total, fails:\n" +fails.take(10).joinToString("\n"), fails.isEmpty())
    }

    /** A query carrying an article number asks for the article, never for a definition. */
    @Test fun numberQueriesAreNotDefinitionQuestions() {
        val defs = com.maat.legal.util.DefinitionSearch(ctx)
        val numbered = listOf("المادة رقم 14 قانون عقوبات", "الماده 14 قانون عقوبات", "14 عقوبات", "م 14 عقوبات", "المادة 53")
        val plain = listOf("ما هو الحبس الاحتياطي", "النفقة")
        val bad = numbered.filter { defs.isDefinitionQuestion(it) } +
            plain.filter { !defs.isDefinitionQuestion(it) }
        assertTrue("misclassified: $bad", bad.isEmpty())
    }
}
