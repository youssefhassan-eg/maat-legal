package com.maat.legal.util

import android.content.Context
import org.json.JSONObject
import kotlin.math.ln

/**
 * فهرس البحث في بنك الأسئلة: صيغة السؤال وكلماته المفتاحية مربوطة بقانون ورقم مادة، والنتيجة
 * بترجّع المادة نفسها. الفهرس ده مش محتوى قانوني ومش بنك أسئلة للاختبارات — هو فهرس بحث بس،
 * زي قاموس المرادفات اللي جنبه.
 *
 * Question-bank search index: each question's wording and keywords are linked to a law and an
 * article number, and a match returns that article. It holds no legal text of its own and is not a
 * quiz bank: it is a search index, sitting next to the synonym dictionary.
 */
class QuestionIndex(json: String) {

    private class Entry(val terms: Set<String>, val lawId: String, val number: String)

    private val entries = ArrayList<Entry>()
    private val df = HashMap<String, Int>()

    init {
        try {
            val arr = JSONObject(json).getJSONArray("entries")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                // نص السؤال وكلماته المفتاحية بيتفهرسوا بنفس تطبيع وتجذيع البحث العادي.
                // The question's wording and its keywords are indexed with the same normalization
                // and stemming the ordinary search uses.
                val t = (SmartSearch.terms(o.optString("q")) + SmartSearch.terms(o.optString("k"))).toSet()
                if (t.isEmpty()) continue
                entries.add(Entry(t, o.getString("l"), o.getString("n")))
                for (x in t) df.merge(x, 1, Int::plus)
            }
        } catch (e: Exception) {
            // فهرس مكسور معناه مفيش تعزيز بالأسئلة، مش انهيار في البحث.
            // A broken index means no question boost, never a crash in search.
        }
    }

    val size: Int get() = entries.size

    /**
     * درجة تطابق الأسئلة لكل مادة، مفتاحها «lawId|رقم المادة».
     * A question-match score per article, keyed "lawId|articleNumber".
     */
    fun scores(query: String): Map<String, Double> {
        if (entries.isEmpty()) return emptyMap()
        val words = SmartSearch.terms(query).distinct()
        if (words.isEmpty()) return emptyMap()
        val n = entries.size.toDouble()
        val best = HashMap<String, Double>()
        for (e in entries) {
            var matched = 0
            var s = 0.0
            for (w in words) {
                if (w in e.terms) {
                    matched++
                    val d = (df[w] ?: 1).toDouble()
                    s += ln(1.0 + (n - d + 0.5) / (d + 0.5))
                }
            }
            // كلمة واحدة مش كفاية للحكم إن السؤال هو نفسه لو الاستعلام فيه أكتر من كلمة.
            // One shared word does not make it the same question when the query has more than one.
            if (matched == 0 || (matched < 2 && words.size >= 2)) continue
            val score = s * matched.toDouble() / words.size
            val key = e.lawId + "|" + e.number
            if ((best[key] ?: 0.0) < score) best[key] = score
        }
        return best
    }

    companion object {
        /** بيقرا الفهرس من الأصول، ويرجّع null لو الملف مش موجود أو مكسور. */
        /** Reads the index from the assets, and returns null when it is missing or broken. */
        fun load(ctx: Context): QuestionIndex? = try {
            ctx.assets.open("search/qbank_index.json").bufferedReader().use { QuestionIndex(it.readText()) }
        } catch (e: Exception) { null }
    }
}
