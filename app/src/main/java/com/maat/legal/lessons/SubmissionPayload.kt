package com.maat.legal.lessons

/**
 * One document per student per lesson in the Firestore collection "submissions", id =uid_lessonId.
 * The first write also carries createdAt. Exam and essay writes merge into the same document.
 */
object SubmissionPayload {
    const val COLLECTION = "submissions"

    fun docId(uid: String, lessonId: String) = "${uid}_$lessonId"

    /**
     * معرّف محاولة برقمها: الأولى بلا لاحقة زي ما كانت بالحرف، واللي بعدها `_a2` و`_a3`. المحاولة
     * الأولى مابتتغيّرش عشان بيانات الناس اللي موجودة تفضل مقروءة من غير أي هجرة.
     *
     * An attempt's id: the first carries no suffix, exactly as before, and the ones after it are
     * `_a2`, `_a3`. The first attempt never changes shape, so the data already in the database stays
     * readable with no migration.
     */
    fun docId(uid: String, lessonId: String, attempt: Int): String =
        if (attempt <= 1) docId(uid, lessonId) else docId(uid, lessonId) + "_a" + attempt

    /** رقم المحاولة من معرّفها: 1 للمعرّف الأساسي، و0 لمعرّف مش بتاع الدرس ده. */
    /** An attempt's number from its id: 1 for the base id, and 0 for an id that is not this lesson's. */
    fun attemptOf(uid: String, lessonId: String, docId: String): Int {
        val base = docId(uid, lessonId)
        if (docId == base) return 1
        val tail = docId.removePrefix(base + "_a")
        if (tail == docId) return 0
        return tail.toIntOrNull() ?: 0
    }

    /** أعلى رقم محاولة موجود، و1 لو مفيش أي محاولة بعد. / The highest attempt there is, 1 when there is none yet. */
    fun newestAttempt(uid: String, lessonId: String, ids: Collection<String>): Int =
        ids.map { attemptOf(uid, lessonId, it) }.filter { it > 0 }.maxOrNull() ?: 1

    /**
     * المحاولة اللي الكتابة تروحلها: المحاولة اللي المعلم صححها مابتتكتبش تاني، فالكتابة بعدها بتروح
     * محاولة جديدة، والنص القديم والتصحيح بتاعه بيفضلوا زي ما هما.
     *
     * The attempt a write lands on: the one the teacher graded is never written again, so a write
     * after it opens a new attempt, and the old text with its grade stays exactly as it was.
     */
    fun targetAttempt(newest: Int, newestIsGraded: Boolean): Int =
        if (newestIsGraded) newest + 1 else newest

    /** Fields every write carries. userId is exactly the signed-in uid. */
    private fun base(userId: String, lessonId: String, email: String): MutableMap<String, Any> =
        linkedMapOf("userId" to userId, "lessonId" to lessonId, "email" to email)

    fun exam(userId: String, lessonId: String, email: String, answers: List<AnswerRecord>):Map<String, Any> =
        base(userId, lessonId, email).apply {
            put("answers", answers.map { it.toMap() })
        }

    fun essay(userId: String, lessonId: String, email: String, essay: String): Map<String, Any> =
        base(userId, lessonId, email).apply { put("essay", essay) }
}

/** A short code for a failed call, so the screen can say what actually went wrong instead of a generic message. */
