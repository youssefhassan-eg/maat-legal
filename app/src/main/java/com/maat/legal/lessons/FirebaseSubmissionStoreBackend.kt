package com.maat.legal.lessons

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions

/**
 * الواجبات والدرجات: كتابة تسليم الطالب، وقراءته، وقائمة التسليمات، وحفظ التصحيح.
 *
 * Submissions and grades: writing a student submission, reading it back, listing
 * submissions, and saving a grade.
 */
class FirebaseSubmissionStoreBackend : SubmissionStore {

    override fun upsert(user: SignedInUser, lessonId: String, fields: Map<String, Any>, done:(Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val col = d.collection(SubmissionPayload.COLLECTION)
            // الكتابة بتروح أحدث محاولة، إلا لو المعلم صححها: ساعتها المحاولة دي مابتتلمسش، والكتابة
            // بتفتح محاولة جديدة بنصها، والنص القديم وتصحيحه بيفضلوا زي ما هما.
            //
            // A write lands on the newest attempt, unless the teacher graded it: then that attempt is
            // left alone and the write opens a new one with its own text, so the old text and its
            // grade stay exactly as they were.
            col.whereEqualTo("userId", user.uid).whereEqualTo("lessonId", lessonId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .get()
                .addOnCompleteListener { q ->
                    if (!q.isSuccessful) {
                        // الاستعلام نفسه فشل (فهرس مركّب مش موجود مثلًا): بنرجع للمستند الأساسي زي الأول
                        // بالحرف، فالكتابة مابتقفش بسبب الفهرس.
                        // The query itself failed (a missing composite index, say): fall back to the
                        // base document exactly as before, so a missing index never stops a write.
                        val base = col.document(SubmissionPayload.docId(user.uid, lessonId))
                        base.get().addOnCompleteListener { g ->
                            writeAttempt(base, fields, !(g.isSuccessful && g.result?.exists() == true), done)
                        }
                        return@addOnCompleteListener
                    }
                    val docs = q.result?.documents.orEmpty()
                    val newest = SubmissionPayload.newestAttempt(user.uid, lessonId, docs.map { it.id })
                    val newestDoc = docs.firstOrNull {
                        SubmissionPayload.attemptOf(user.uid, lessonId, it.id) == newest
                    }
                    val attempt = SubmissionPayload.targetAttempt(newest, newestDoc?.contains("gradedAt") == true)
                    val ref = col.document(SubmissionPayload.docId(user.uid, lessonId, attempt))
                    writeAttempt(ref, fields, newestDoc == null || attempt > newest, done)
                }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    /** الكتابة نفسها: merge عشان حقول التصحيح مابتتمسحش، وcreatedAt بيتكتب للمستند الجديد بس. */
    /** The write itself: a merge so the graded fields are never wiped, and createdAt only on a new document. */
    private fun writeAttempt(ref: DocumentReference, fields: Map<String, Any>, isNew: Boolean, done: (Result<Unit>) -> Unit) {
        try {
            val data = HashMap<String, Any>(fields)
            if (isNew) data["createdAt"] = FieldValue.serverTimestamp()
            ref.set(data, SetOptions.merge()).addOnCompleteListener { t ->
                if (t.isSuccessful) done(Result.success(Unit)) else done(Result.failure(t.exception ?: IllegalStateException("failed")))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun fetch(user: SignedInUser, lessonId: String, done: (Result<RemoteSubmission?>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val col = d.collection(SubmissionPayload.COLLECTION)
            col.whereEqualTo("userId", user.uid).whereEqualTo("lessonId", lessonId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .get()
                .addOnCompleteListener { q ->
                    try {
                        if (!q.isSuccessful) {
                            return@addOnCompleteListener readOne(
                                col.document(SubmissionPayload.docId(user.uid, lessonId)), done
                            )
                        }
                        val docs = q.result?.documents.orEmpty()
                        if (docs.isEmpty()) return@addOnCompleteListener done(Result.success(null))
                        val newest = SubmissionPayload.newestAttempt(user.uid, lessonId, docs.map { it.id })
                        val newestDoc = docs.firstOrNull {
                            SubmissionPayload.attemptOf(user.uid, lessonId, it.id) == newest
                        }
                        // التعليق بيجي من آخر محاولة متصححة، حتى لو الطالب سلّم محاولة بعدها.
                        // The note comes from the newest graded attempt, even when the student has
                        // sent another one after it.
                        val graded = docs.filter { it.contains("gradedAt") }
                            .maxByOrNull { SubmissionPayload.attemptOf(user.uid, lessonId, it.id) }
                        done(
                            Result.success(
                                RemoteSubmission(
                                    newestDoc?.getString("essay"),
                                    (graded ?: newestDoc)?.getString("feedback")?.takeIf { it.isNotBlank() }
                                )
                            )
                        )
                    } catch (e: Throwable) { done(Result.failure(e)) }
                }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    /** قراءة مستند واحد: الطريق اللي بيمشي لما استعلام المحاولات نفسه يفشل. */
    /** A single document read: the way taken when the attempts query itself fails. */
    private fun readOne(ref: DocumentReference, done: (Result<RemoteSubmission?>) -> Unit) {
        try {
            ref.get().addOnCompleteListener { t ->
                try {
                    if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                    val doc = t.result
                    if (doc == null || !doc.exists()) done(Result.success(null))
                    else done(Result.success(RemoteSubmission(doc.getString("essay"), doc.getString("feedback")?.takeIf { it.isNotBlank() })))
                } catch (e: Throwable) { done(Result.failure(e)) }
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    /** بيقرا تسليم من مستند. / Reads one submission from a document. */
    private fun readSubmission(doc: com.google.firebase.firestore.DocumentSnapshot) =SubmissionRow(
        docId = doc.id,
        userId = doc.getString("userId").orEmpty(),
        lessonId = doc.getString("lessonId").orEmpty(),
        email = doc.getString("email").orEmpty(),
        essay = doc.getString("essay"),
        note = doc.getString("feedback"),
        answers = (doc.get("answers") as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.map {
            SubmittedAnswer(it["questionId"]?.toString().orEmpty(), it["question"]?.toString().orEmpty(), it["chosen"]?.toString().orEmpty())
        },
        essayScore = doc.getLong("essayScore")?.toInt(),
        createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time,
        gradedAtMillis = doc.getTimestamp("gradedAt")?.toDate()?.time
    )

    override fun listMySubmissions(user: SignedInUser, done: (Result<List<SubmissionRow>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection(SubmissionPayload.COLLECTION).whereEqualTo("userId", user.uid).get().addOnCompleteListener { t ->
                if (!t.isSuccessful) {
                    done(Result.failure(t.exception ?: IllegalStateException("failed")))
                    return@addOnCompleteListener
                }
                done(Result.success(t.result?.documents?.map { doc -> readSubmission(doc) }.orEmpty()))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun listSubmissions(done: (Result<List<SubmissionRow>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection(SubmissionPayload.COLLECTION).get().addOnCompleteListener { t ->
                if (!t.isSuccessful) {
                    done(Result.failure(t.exception ?: IllegalStateException("failed")))
                    return@addOnCompleteListener
                }
                done(Result.success(t.result?.documents?.map { doc -> readSubmission(doc) }.orEmpty()))
            }
        } catch (e: Throwable) {
            done(Result.failure(e))
        }
    }

    override fun saveGrade(row: SubmissionRow, note: String, essayScore: Int?, teacherEmail:String, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val data = HashMap<String, Any>()
            data["feedback"] = note
            data["gradedBy"] = teacherEmail
            data["gradedAt"] = FieldValue.serverTimestamp()
            if (essayScore != null) data["essayScore"] = essayScore
            d.collection(SubmissionPayload.COLLECTION).document(row.docId)
                .update(data as Map<String, Any>)
                .addOnCompleteListener { t ->
                    if (t.isSuccessful) done(Result.success(Unit))
                    else done(Result.failure(t.exception ?: IllegalStateException("failed")))
                }
        } catch (e: Throwable) {
            done(Result.failure(e))
        }
    }
}
