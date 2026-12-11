package com.maat.legal.lessons

/**
 * One document per student per lesson in the Firestore collection "submissions", id =uid_lessonId.
 * The first write also carries createdAt. Exam and essay writes merge into the same document.
 */
object SubmissionPayload {
    const val COLLECTION = "submissions"

    fun docId(uid: String, lessonId: String) = "${uid}_$lessonId"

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
