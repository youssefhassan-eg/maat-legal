package com.maat.legal.lessons

import com.google.firebase.firestore.FieldValue

/**
 * لوحة الأدمن — المراقبة: متابعة التسليمات والطلبات، وسجل الأخطاء اللي بيوصل من التطبيق.
 *
 * The admin dashboard, monitoring: watching submissions and requests, and the error log
 * the app sends.
 */
class FirebaseAdminMonitorBackend(
    store: SubmissionStore = FirebaseSubmissionStoreBackend()
) : AdminMonitorBackend, SubmissionStore by store {

    override fun watchAdminRequests(onData: (Result<List<TeacherRequest>>) -> Unit): () -> Unit = watch(
        "teacherRequests", "pending", onData
    ) { doc ->
        TeacherRequest(doc.id, doc.getString("email").orEmpty(), doc.getString("name").orEmpty())
    }

    override fun watchAdminSubmissions(onData: (Result<List<SubmissionRow>>) -> Unit): () -> Unit = watch(
        "submissions", null, onData
    ) { doc ->
        SubmissionRow(
            doc.id, doc.getString("userId").orEmpty(), doc.getString("lessonId").orEmpty(),
            doc.getString("email").orEmpty(), doc.getString("essay"), doc.getString("feedback"),
            (doc.get("answers") as? List<*>)?.mapNotNull { it as? Map<*, *> }?.map {
                SubmittedAnswer(it["questionId"]?.toString().orEmpty(), it["question"]?.toString().orEmpty(), it["chosen"]?.toString().orEmpty())
            }.orEmpty(),
            (doc.get("essayScore") as? Number)?.toInt()
        )
    }

    override fun adminListRequests(done: (Result<List<TeacherRequest>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection("teacherRequests").whereEqualTo("status", "pending").get().addOnCompleteListener { t ->
                if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                done(Result.success(t.result?.documents?.map { doc ->
                    TeacherRequest(doc.id, doc.getString("email").orEmpty(), doc.getString("name").orEmpty())
                }.orEmpty()))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun submitErrorReport(fields: Map<String, Any>, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val data = HashMap<String, Any>(fields)
            data["createdAt"] = FieldValue.serverTimestamp()
            d.collection("errorReports").add(data)
                .addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }
}
