package com.maat.legal.lessons

import android.content.Context
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Random

/** One question of the bank. For true/false, options are صح then خطأ and correctIndex is 0 or 1. */
data class BankQuestion(
    val id: String,
    val isTrueFalse: Boolean,
    val text: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

/** A drawn question. [order] lists original option indexes in the order they are shown. */
data class ExamQuestion(val q: BankQuestion, val order: List<Int>)

data class AnswerRecord(
    val questionId: String,
    val type: String,
    val question: String,
    val chosen: String,
    val correctAnswer: String,
    val correct: Boolean
) {
    fun toMap(): Map<String, Any> = linkedMapOf(
        "questionId" to questionId, "type" to type, "question" to question,
        "chosen" to chosen, "correctAnswer" to correctAnswer, "correct" to correct
    )
}

object ExamBuilder {
    /** Questions per exam. The one place to change it. */
    const val EXAM_SIZE = 10

    /** Same student and lesson always give the same seed. */
    fun seed(uid: String, lessonId: String): Long {
        val h = MessageDigest.getInstance("SHA-256").digest("$uid|$lessonId".toByteArray(Charsets.UTF_8))
        var v = 0L
        for (i in 0 until 8) v = (v shl 8) or (h[i].toLong() and 0xff)
        return v
    }

    private fun <T> shuffle(list: MutableList<T>, rnd: Random) {
        for (i in list.size - 1 downTo 1) {
            val j = rnd.nextInt(i + 1)
            val t = list[i]; list[i] = list[j]; list[j] = t
        }
    }

    /** Draws min(size, bank.size) questions; question order and multiple-choice option order come from the seed. */
    fun build(bank: List<BankQuestion>, uid: String, lessonId: String, size: Int = EXAM_SIZE): List<ExamQuestion> {
        val rnd = Random(seed(uid, lessonId))
        val idx = bank.indices.toMutableList()
        shuffle(idx, rnd)
        return idx.take(size.coerceAtMost(bank.size)).map { i ->
            val q = bank[i]
            val order = q.options.indices.toMutableList()
            if (!q.isTrueFalse) shuffle(order, rnd)
            ExamQuestion(q, order)
        }
    }

    fun record(e: ExamQuestion, chosenOriginal: Int) = AnswerRecord(
        e.q.id, if (e.q.isTrueFalse) "true_false" else "mcq", e.q.text,
        e.q.options[chosenOriginal], e.q.options[e.q.correctIndex], chosenOriginal == e.q.correctIndex
    )
}

/** Answers are final, so they are kept on the device per student and lesson. */
class ExamStore(context: Context, uid: String, lessonId: String) {
    private val prefs = context.applicationContext.getSharedPreferences("maat_exams", Context.MODE_PRIVATE)
    private val key = "exam_${uid}_$lessonId"

    private fun load(): JSONObject = try { JSONObject(prefs.getString(key, "{}") ?: "{}") } catch (e: Exception) { JSONObject() }
    private fun save(o: JSONObject) { prefs.edit().putString(key, o.toString()).apply() }

    fun answers(): Map<String, Int> {
        val a = load().optJSONObject("a") ?: return emptyMap()
        return a.keys().asSequence().associateWith { a.getInt(it) }
    }

    /** Locks the first answer. Returns false and changes nothing when the question was already answered. */
    fun lock(questionId: String, originalIndex: Int): Boolean {
        val o = load()
        val a = o.optJSONObject("a") ?: JSONObject().also { o.put("a", it) }
        if (a.has(questionId)) return false
        a.put(questionId, originalIndex)
        save(o)
        return true
    }

    var finished: Boolean
        get() = load().optBoolean("finished", false)
        set(v) { save(load().put("finished", v)) }

    var synced: Boolean
        get() = load().optBoolean("synced", false)
        set(v) { save(load().put("synced", v)) }
}
