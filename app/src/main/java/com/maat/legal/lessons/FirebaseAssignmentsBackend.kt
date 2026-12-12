package com.maat.legal.lessons

import com.google.firebase.firestore.FieldValue

/**
 * التكليفات: إنشاؤها وقائمتها وحذفها، وتعليم الطالب إنه خلّصها.
 *
 * Assignments: creating, listing and deleting them, and a student marking one done.
 */
class FirebaseAssignmentsBackend : AssignmentsBackend {

    private fun toAssignment(doc: com.google.firebase.firestore.DocumentSnapshot) =Assignment(
        id = doc.id,
        title = doc.getString("title").orEmpty(),
        kind = doc.getString("kind").orEmpty(),
        lessonId = doc.getString("lessonId").orEmpty(),
        articles = (doc.get("articles") as? List<*>).orEmpty().map { it.toString() },
        dueMillis = doc.getLong("dueMillis") ?: 0L,
        assignedTo = (doc.get("assignedTo") as? List<*>).orEmpty().map { it.toString() }
    )

    override fun createAssignment(a: Assignment, teacherEmail: String, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val data = HashMap<String, Any>()
            data["title"] = a.title; data["kind"] = a.kind; data["lessonId"] = a.lessonId
            data["articles"] = a.articles; data["dueMillis"] = a.dueMillis; data["assignedTo"] = a.assignedTo
            data["createdBy"] = teacherEmail; data["createdAt"] = FieldValue.serverTimestamp()
            d.collection("assignments").add(data).addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun listAssignments(done: (Result<List<Assignment>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection("assignments").get().addOnCompleteListener { t ->
                if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                done(Result.success(t.result?.documents?.map { toAssignment(it) }.orEmpty().sortedByDescending { it.dueMillis }))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun deleteAssignment(id: String, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection("assignments").document(id).delete().addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun listMyAssignments(user: SignedInUser, done: (Result<List<Assignment>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection("assignments").whereArrayContains("assignedTo", user.uid).get().addOnCompleteListener { t ->
                if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                done(Result.success(t.result?.documents?.map { toAssignment(it) }.orEmpty().sortedBy { it.dueMillis }))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun markAssignmentDone(a: Assignment, user: SignedInUser, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val data = HashMap<String, Any>()
            data["assignmentId"] = a.id; data["uid"] = user.uid; data["email"] = user.email; data["doneAt"] = FieldValue.serverTimestamp()
            d.collection("assignmentDone").document(a.id + "_" +user.uid).set(data).addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun listMyDone(user: SignedInUser, done: (Result<Set<String>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection("assignmentDone").whereEqualTo("uid", user.uid).get().addOnCompleteListener { t ->
                if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                done(Result.success(t.result?.documents?.mapNotNull { it.getString("assignmentId") }.orEmpty().toSet()))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun listAllDone(done: (Result<Set<String>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection("assignmentDone").get().addOnCompleteListener { t ->
                if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                done(Result.success(t.result?.documents?.mapNotNull { doc ->
                    val a = doc.getString("assignmentId"); val u = doc.getString("uid")
                    if (a != null && u != null) "$a|$u" else null
                }.orEmpty().toSet()))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }
}
