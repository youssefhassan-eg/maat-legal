package com.maat.legal.lessons

import android.content.Context
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Random

/**
 * One question of the bank. For true/false, options are صح then خطأ and correctIndex is 0 or 1.
 * [difficulty] is the level the bank file gives it (easy, medium, hard, very_hard), or empty when the file has none.
 */
data class BankQuestion(
    val id: String,
    val isTrueFalse: Boolean,
    val text: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val difficulty: String = ""
)

/** A drawn question. [order] lists original option indexes in the order they are shown. */data class ExamQuestion(val q: BankQuestion, val order: List<Int>)

data class AnswerRecord(
    val questionId: String,
    val type: String,
    val question: String,
    val chosen: String,
    val correctAnswer: String,
    val correct: Boolean
) {
    /** What goes to the cloud: the answer the student gave, never a verdict. The score is worked out from these. */
    fun toMap(): Map<String, Any> = linkedMapOf(
        "questionId" to questionId, "type" to type, "question" to question, "chosen" to chosen
    )
}

/** A stored answer as read back from the cloud. */
data class SubmittedAnswer(val questionId: String, val question: String, val chosen: String)

/**
 * The exam score, worked out from the answers and the bank bundled in the app. The phone never sends a score,
 * so a grade can only change by changing an answer, and the answers behind every grade stay readable.
 */
object ExamScorer {
    fun isRight(bank: List<BankQuestion>, a: SubmittedAnswer): Boolean {
        val q = bank.firstOrNull { it.id == a.questionId } ?: return false
        return q.options.getOrNull(q.correctIndex) == a.chosen
    }

    /** Right answers and total answers, or null when the submission holds no exam answers. */
    fun score(context: Context, row: SubmissionRow): Pair<Int, Int>? {
        if (row.answers.isEmpty()) return null
        val bank = try { LessonRepository.lesson(context, row.lessonId)?.bank.orEmpty() } catch (e: Throwable) { emptyList() }
        return row.answers.count { isRight(bank, it) } to row.answers.size
    }
}

object ExamBuilder {
    /** Questions per exam. The one place to change it. */
    const val EXAM_SIZE = 10

    /** The levels a bank can label its questions with, easiest first. */
    val LEVELS = listOf("easy", "medium", "hard", "very_hard")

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

    /**
     * How many questions each level contributes to one exam. The share follows the bank, so an
     * exam is a mix of levels and never ten easy ones; every level in the bank gets at least one
     * question when the exam is long enough. Empty when the bank carries no level labels.
     */
    fun quotas(bank: List<BankQuestion>, size: Int = EXAM_SIZE): Map<String, Int> {
        val levels = bank.map { it.difficulty }.filter { it.isNotBlank() }.distinct()
        if (levels.size < 2) return emptyMap()
        val ordered = LEVELS.filter { it in levels } + levels.filter { it !in LEVELS }.sorted()
        val counts = ordered.map { level -> bank.count { it.difficulty == level } }
        val total = size.coerceAtMost(bank.size)
        val exact = counts.map { it.toDouble() * total / bank.size }
        val q = exact.map { it.toInt() }.toMutableList()
        var left = total - q.sum()
        // Largest remainder first, so the rounding never favours one level twice by accident.
        val byRemainder = exact.indices.sortedWith(compareByDescending<Int> { exact[it] -q[it] }.thenBy { it })
        var guard = 0
        while (left > 0 && guard++ < 100) {
            var placed = false
            for (i in byRemainder) if (left > 0 && q[i] < counts[i]) { q[i]++; left--; placed = true }
            if (!placed) break
        }
        if (total >= ordered.size) {
            for (i in q.indices) {
                if (q[i] != 0 || counts[i] == 0) continue
                val donor = q.indices.filter { q[it] > 1 }.maxByOrNull { q[it] } ?: break
                q[donor]--; q[i]++
            }
        }
        return ordered.zip(q).toMap()
    }

    /** Draws min(size, bank.size) questions; question order, the level mix and option order all come from the seed. */
    fun build(bank: List<BankQuestion>, uid: String, lessonId: String, size: Int = EXAM_SIZE):List<ExamQuestion> {
        val rnd = Random(seed(uid, lessonId))
        val total = size.coerceAtMost(bank.size)
        val plan = quotas(bank, size)
        val picked: List<Int> = if (plan.isEmpty()) {
            val idx = bank.indices.toMutableList()
            shuffle(idx, rnd)
            idx.take(total)
        } else {
            val chosen = ArrayList<Int>(total)
            for ((level, count) in plan) {
                val pool = bank.indices.filter { bank[it].difficulty == level }.toMutableList()
                shuffle(pool, rnd)
                chosen.addAll(pool.take(count))
            }
            if (chosen.size < total) {
                val rest = bank.indices.filter { it !in chosen }.toMutableList()
                shuffle(rest, rnd)
                chosen.addAll(rest.take(total - chosen.size))
            }
            shuffle(chosen, rnd)
            chosen
        }
        return picked.map { i ->
            val q = bank[i]
            val order = q.options.indices.toMutableList()
            if (!q.isTrueFalse) shuffle(order, rnd)
            ExamQuestion(q, order)
        }
    }

    fun record(e: ExamQuestion, chosenOriginal: Int) = AnswerRecord(
        e.q.id, if (e.q.isTrueFalse) "true_false" else "mcq", e.q.text,
        e.q.options[chosenOriginal], e.q.options[e.q.correctIndex], chosenOriginal ==e.q.correctIndex
    )
}

/** Answers are kept on the device per student and lesson, and stay changeable until the exam is finished. */
class ExamStore(context: Context, uid: String, lessonId: String) {
    private val prefs = context.applicationContext.getSharedPreferences("maat_exams", Context.MODE_PRIVATE)
    private val key = "exam_${uid}_$lessonId"

    private fun load(): JSONObject = try { JSONObject(prefs.getString(key, "{}") ?: "{}") } catch (e: Exception) { JSONObject() }
    private fun save(o: JSONObject) { prefs.edit().putString(key, o.toString()).apply() }

    fun answers(): Map<String, Int> {
        val a = load().optJSONObject("a") ?: return emptyMap()
        return a.keys().asSequence().associateWith { a.getInt(it) }
    }

    /**
     * يحفظ الإجابة، أو يغيّرها لو كان فيه إجابة قبلها: الاختيار الجديد بيمسح القديم فورًا.
     * Saves the answer, or replaces it when one was already there: a new choice takes the old one's
     * place at once.
     */
    fun setAnswer(questionId: String, originalIndex: Int) {
        val o = load()
        val a = o.optJSONObject("a") ?: JSONObject().also { o.put("a", it) }
        a.put(questionId, originalIndex)
        save(o)
    }

    var finished: Boolean
        get() = load().optBoolean("finished", false)
        set(v) { save(load().put("finished", v)) }

    var synced: Boolean
        get() = load().optBoolean("synced", false)
        set(v) { save(load().put("synced", v)) }

    /** Correct answers at the moment the exam was finished; -1 before that. */
    var score: Int
        get() = load().optInt("score", -1)
        set(v) { save(load().put("score", v)) }

    /** How many questions the exam had. */
    var total: Int
        get() = load().optInt("total", -1)
        set(v) { save(load().put("total", v)) }
}
