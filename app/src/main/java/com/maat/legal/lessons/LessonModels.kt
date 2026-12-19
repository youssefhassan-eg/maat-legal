package com.maat.legal.lessons

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class CurriculumLesson(val label: String, val title: String, val lessonId: String?) {
    val available: Boolean get() = lessonId != null
}

data class CurriculumUnit(val title: String, val lessons: List<CurriculumLesson>)

data class LessonSection(val heading: String, val paragraphs: List<String>)
data class McqItem(val question: String, val options: List<String>, val correctIndex: Int, val explanation: String)
data class TfItem(val statement: String, val correct: Boolean, val explanation: String)
data class Essay(val prompt: String, val modelAnswer: String, val rubric: List<String>)
data class Lesson(
    val lessonId: String,
    val title: String,
    val sections: List<LessonSection>,
    val mcq: List<McqItem>,
    val trueFalse: List<TfItem>,
    val essay: Essay,
    /** Every question the exam can draw from: the file's "bank" when present, else its mcq and true/false items. */
    val bank: List<BankQuestion> = emptyList()
)

/** Reads the curriculum and lessons from the bundled assets. Lesson text is shown exactly as shipped. */
object LessonRepository {

    /**
     * المنهج بيتفك مرة واحدة في عمر العملية. الملف جزء من الأصول ومابيتغيرش إلا ببناء جديد، وست
     * شاشات بتنده على [curriculum] في كل رسم، فكانت كل مرة بتقرا الملف وتفك الـJSON على الخيط
     * اللي نادى عليها — ومنهم الخيط الرئيسي.
     *
     * The curriculum is parsed once per process. The file ships in the assets and only changes with a
     * new build, and six screens call [curriculum] on every redraw, so each call used to read the file
     * and parse the JSON on whichever thread asked - the main thread among them.
     */
    @Volatile private var cached: List<CurriculumUnit>? = null

    /** اتقرا المنهج فعلًا ولا لسه، للاختبارات والفحص. / Whether the curriculum is parsed yet, for tests. */
    internal val isCached: Boolean get() = cached != null

    /**
     * بيسخّن المنهج في الخلفية عند بدء التطبيق، فأول شاشة بتقراه بتلاقيه جاهز ومابيتقراش ملف على
     * الخيط الرئيسي.
     * Warms the curriculum in the background at app start, so the first screen that asks finds it
     * ready and no file is read on the main thread.
     */
    fun warm(context: Context) {
        com.maat.legal.util.AppExecutors.diskIO.execute { runCatching { curriculum(context.applicationContext) } }
    }

    /** للتستات: بيرجّع الحالة لأول مرة عشان كل تست يشوف ملفه. / For tests: back to first read. */
    internal fun clearCache() {
        cached = null
    }

    fun curriculum(context: Context): List<CurriculumUnit> =
        cached ?: synchronized(this) { cached ?: parseCurriculum(context).also { cached = it } }

    private fun parseCurriculum(context: Context): List<CurriculumUnit> {
        val root = JSONObject(read(context, "lessons/curriculum.json"))
        val units = root.getJSONArray("units")
        return (0 until units.length()).map { i ->
            val u = units.getJSONObject(i)
            val ls = u.getJSONArray("lessons")
            CurriculumUnit(u.getString("unit"), (0 until ls.length()).map { j ->
                val l = ls.getJSONObject(j)
                CurriculumLesson(l.getString("label"), l.getString("title"), if (l.isNull("available")) null else l.getString("available"))
            })
        }
    }
    fun lesson(context: Context, lessonId: String): Lesson? = try {
        val base = parse(read(context, "lessons/$lessonId.json"))
        // The question bank file is the single source for the exam; without it the lesson's own items are used.
        val bank = try { parseBank(read(context, "lessons/$lessonId-bank.json"), "question_bank") } catch (e: Exception) { emptyList() }
        if (bank.isEmpty()) base else base.copy(bank = bank)
    } catch (e: Exception) { null }

    private val TF_LABELS = listOf("صح", "خطأ")

    /** Reads a bank: "multiple_choice" (or "mcq") with question/options/correct_index, and "true_false" with statement/correct. */
    fun parseBank(json: String, key: String): List<BankQuestion> {
        val b = JSONObject(json).getJSONArray(key)
        return (0 until b.length()).map { i ->
            val q = b.getJSONObject(i)
            val id = q.optString("id", "q$i")
            val explanation = q.getString("explanation")
            val level = q.optString("difficulty", "")
            if (q.optString("type") == "true_false" || q.has("statement")) {
                BankQuestion(id, true, q.optString("statement", q.optString("question")), TF_LABELS, if (q.getBoolean("correct")) 0 else 1, explanation, level)
            } else {
                val o = q.getJSONArray("options")
                BankQuestion(id, false, q.getString("question"), (0 until o.length()).map { o.getString(it) }, q.getInt("correct_index"), explanation, level)
            }
        }
    }

    fun parse(json: String): Lesson {
        val r = JSONObject(json)
        fun strings(a: JSONArray) = (0 until a.length()).map { a.getString(it) }
        val secs = r.getJSONArray("sections")
        val mcq = r.getJSONArray("mcq")
        val tf = r.getJSONArray("true_false")
        val e = r.getJSONObject("essay")
        val bank: List<BankQuestion> = if (r.has("bank")) {
            parseBank(json, "bank")
        } else {
            (0 until mcq.length()).map { mcq.getJSONObject(it).let { q -> BankQuestion("m$it", false, q.getString("question"), strings(q.getJSONArray("options")), q.getInt("correct_index"), q.getString("explanation")) } } +
                (0 until tf.length()).map { tf.getJSONObject(it).let { q -> BankQuestion("t$it", true, q.getString("statement"), TF_LABELS, if (q.getBoolean("correct")) 0 else 1, q.getString("explanation")) } }
        }
        return Lesson(
            r.getString("lesson_id"), r.getString("title"),
            (0 until secs.length()).map { secs.getJSONObject(it).let { s -> LessonSection(s.getString("heading"), strings(s.getJSONArray("paragraphs"))) } },
            (0 until mcq.length()).map { mcq.getJSONObject(it).let { q -> McqItem(q.getString("question"), strings(q.getJSONArray("options")), q.getInt("correct_index"), q.getString("explanation")) } },
            (0 until tf.length()).map { tf.getJSONObject(it).let { q -> TfItem(q.getString("statement"), q.getBoolean("correct"), q.getString("explanation")) } },
            Essay(e.getString("prompt"), e.getString("model_answer"), strings(e.getJSONArray("rubric"))),
            bank
        )
    }

    private fun read(context: Context, path: String): String =
        context.applicationContext.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
}
