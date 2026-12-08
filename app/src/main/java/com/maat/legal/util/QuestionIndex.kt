package com.maat.legal.util

import android.content.Context
import org.json.JSONObject
import kotlin.math.ln

/**
 * فهرس البحث في بنك الأسئلة: صيغة السؤال وكلماته المفتاحية مربوطة بقانون ورقم مادة، والنتيجة
 * بترجّع المادة نفسها. الفهرس ده مش محتوى قانوني ومش بنك أسئلة للاختبارات — هو فهرس بحث بس،
 * زي قاموس المرادفات اللي جنبه.
 */
class QuestionIndex private constructor(source: List<QbankIndex.Entry>) {

    /** فهرس من نص JSON: للاختبارات، ولأي فهرس صغير جاي من بره الأصول. */
    /** An index from a JSON string: for tests, and any small index from outside the assets. */
    constructor(json: String) : this(parse(json))

    private class Entry(val terms: Set<String>, val lawId: String, val number: String)

    private val entries = ArrayList<Entry>()
    private val df = HashMap<String, Int>()

    init {
        // الكلمات المفهرسة هي نفس النسخة المشتركة، من غير تفكيك تاني للملف: اللي بيتبني هنا جدول
        // تكرار الكلمات بس، وهو خريطة صغيرة مقارنة بالكلمات نفسها.
        // The indexed words are that same shared copy, with no second parse of the file: all that is
        // built here is the term-frequency table, a small map compared with the words themselves.
        for (e in source) {
            if (e.terms.isEmpty()) continue
            entries.add(Entry(e.terms, e.lawId, e.number))
            for (x in e.terms) df.merge(x, 1, Int::plus)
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
        /**
         * الفهرس من النسخة المشتركة اللي شاشة بنك الأسئلة بتستخدمها كمان، ويرجّع null لو الملف مش
         * موجود أو مكسور.
         */
        fun load(ctx: Context): QuestionIndex? = try {
            QuestionIndex(QbankIndex.entries(ctx))
        } catch (e: Exception) { null }

        /** صفوف نص JSON لفهرس جاي من بره الأصول. / JSON rows for an index from outside the assets. */
        private fun parse(json: String): List<QbankIndex.Entry> {
            val out = ArrayList<QbankIndex.Entry>()
            try {
                val arr = JSONObject(json).getJSONArray("entries")
                for (i in 0 until arr.length()) out.add(QbankIndex.entry(arr.getJSONObject(i)))
            } catch (e: Exception) {
                // فهرس مكسور معناه مفيش تعزيز بالأسئلة، مش انهيار في البحث.
                // A broken index means no question boost, never a crash in search.
            }
            return out
        }
    }
}
