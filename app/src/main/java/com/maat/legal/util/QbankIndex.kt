package com.maat.legal.util

import android.content.Context
import org.json.JSONObject

/**
 * فهرس بنك الأسئلة في الذاكرة: ملف `search/qbank_index.json` (٨٣٠٩ سؤال بشرحهم، حوالي ٤.٧ ميجا) بيتقرا
 * ويتفك مرة واحدة في عمر العملية، والنسخة دي بتتشارك بين بحث المواد ([QuestionIndex]) وشاشة بنك
 * الأسئلة ([com.maat.legal.ui.QbankActivity]). قبل كده كل واحد كان بيقرا الملف ويفكّه لنفسه، فكان
 * في نسختين من نفس الكلمات المفهرسة في الذاكرة، وكل مرة الشاشة تتقفل وتتفتح كانت بتعيد القراءة.
 *
 * The question-bank index in memory: `search/qbank_index.json` (8,309 questions with their
 * explanations, about 4.7 MB) is read and parsed once in the process's life, and that one copy is
 * shared by the article search ([QuestionIndex]) and the question-bank screen
 * ([com.maat.legal.ui.QbankActivity]). Before this, each of them read and parsed the file for
 * itself, so the same indexed words lived in memory twice, and every time the screen closed and
 * reopened it read the file again from the start.
 */
object QbankIndex {

    /**
     * سؤال واحد من الملف: نصه زي ما بيتعرض، وكلماته المفهرسة بنفس تطبيع وتجذيع البحث العادي،
     * والقانون ورقم المادة اللي بيشير ليهم، والشرح المبسط اللي بيتعرض تحت السؤال.
     *
     * One question from the file: its wording as displayed, its indexed words under the ordinary
     * search's normalization and stemming, the law and article number it points at, and the short
     * explanation shown under the question.
     */
    class Entry(
        val question: String,
        val terms: Set<String>,
        val lawId: String,
        val number: String,
        /** الشرح المبسط من الحقل `e`؛ فاضي لو المدخل ملوش شرح. / The `e` field; empty when there is none. */
        val explanation: String
    )

    @Volatile private var shared: List<Entry>? = null

    /** عدد مرات قراءة الملف؛ الاختبار بيتأكد إنه مرة واحدة مهما اتفتحت الشاشة. */
    /** How many times the file was read; a test checks it stays one however often the screen opens. */
    @Volatile var builds: Int = 0
        private set

    /** كل الأسئلة، من نفس النسخة المشتركة. / Every question, from the one shared copy. */
    fun entries(context: Context): List<Entry> {
        shared?.let { return it }
        synchronized(this) {
            shared?.let { return it }
            val built = load(context.applicationContext)
            builds++
            shared = built
            return built
        }
    }

    /**
     * صف واحد من الملف لسؤال مفهرس. النص بيتشال منه الفراغات الزايدة زي ما شاشة بنك الأسئلة كانت
     * بتعمله، والكلمات بتتفهرس بنفس الطريقة اللي فهرس البحث كان بيعملها.
     *
     * One row of the file as an indexed question. The text is trimmed the way the question-bank
     * screen always trimmed it, and the words are indexed exactly the way the search index did.
     */
    internal fun entry(o: JSONObject): Entry {
        val q = o.optString("q")
        return Entry(
            q.trim(),
            (SmartSearch.terms(q) + SmartSearch.terms(o.optString("k"))).toSet(),
            o.optString("l").trim(),
            o.optString("n").trim(),
            // الحقل الخامس من نفس التفكيك؛ مدخل من غير `e` بيرجع فاضي بدل ما يرمي.
            // The fifth field from that same parse; a row with no `e` comes back empty, never throws.
            o.optString("e").trim()
        )
    }

    /** قراية واحدة للملف. لو الملف مكسور، اللي اتفك بيتفضل والباقي بيتساب، ومفيش انهيار. */
    /** The one read of the file. A broken file keeps what parsed and drops the rest, never crashing. */
    private fun load(ctx: Context): List<Entry> {
        val out = ArrayList<Entry>()
        try {
            val text = ctx.assets.open("search/qbank_index.json").bufferedReader().use { it.readText() }
            val arr = JSONObject(text).getJSONArray("entries")
            for (i in 0 until arr.length()) out.add(entry(arr.getJSONObject(i)))
        } catch (e: Exception) {
            // فهرس مكسور معناه مفيش تعزيز بالأسئلة ومفيش صفوف في بنك الأسئلة، مش انهيار في البحث.
            // A broken index means no question boost and no rows in the question bank, never a crash.
        }
        return out
    }

    /** للاختبارات: ترجّع الحالة لأولها. / For tests: back to the starting state. */
    fun reset() {
        synchronized(this) {
            shared = null
            builds = 0
        }
    }
}
