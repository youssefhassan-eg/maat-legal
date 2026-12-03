package com.maat.legal.lessons

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

/** Firebase Auth (email and password) and Firestore. Every call is guarded: a failure becomes a Result, never a crash. */
class FirebaseSubmissionBackend : SubmissionBackend {

    private fun auth(): FirebaseAuth? = try { FirebaseAuth.getInstance() } catch (e: Throwable) { null }
    private fun db(): FirebaseFirestore? = try { FirebaseFirestore.getInstance() } catch (e: Throwable) { null }

    override fun currentUser(): SignedInUser? = try {
        val u = auth()?.currentUser
        if (u == null) null else SignedInUser(u.uid, u.email.orEmpty())
    } catch (e: Throwable) { null }

    override fun signIn(email: String, password: String, done: (Result<SignedInUser>) -> Unit) = sign(true, email, password, done)
    override fun signUp(email: String, password: String, done: (Result<SignedInUser>) -> Unit) = sign(false, email, password, done)

    private fun sign(existing: Boolean, email: String, password: String, done: (Result<SignedInUser>) -> Unit) {
        try {
            val a = auth() ?: return done(Result.failure(IllegalStateException("no auth")))
            val task = if (existing) a.signInWithEmailAndPassword(email, password) else a.createUserWithEmailAndPassword(email, password)
            task.addOnCompleteListener { t ->
                val u = a.currentUser
                if (t.isSuccessful && u != null) done(Result.success(SignedInUser(u.uid, u.email.orEmpty())))
                else done(Result.failure(t.exception ?: IllegalStateException("failed")))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun signOut() { try { auth()?.signOut() } catch (e: Throwable) { } }

    override fun upsert(user: SignedInUser, lessonId: String, fields: Map<String, Any>, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val ref = d.collection(SubmissionPayload.COLLECTION).document(SubmissionPayload.docId(user.uid, lessonId))
            ref.get().addOnCompleteListener { g ->
                try {
                    val data = HashMap<String, Any>(fields)
                    if (g.isSuccessful) {
                        if (g.result?.exists() != true) data["createdAt"] = FieldValue.serverTimestamp()
                    } else {
                        // A read the rules deny must not block the write. Try the merge anyway and keep
                        // createdAt, since in that case the document is almost certainly new.
                        data["createdAt"] = FieldValue.serverTimestamp()
                    }
                    ref.set(data, SetOptions.merge()).addOnCompleteListener { t ->
                        if (t.isSuccessful) done(Result.success(Unit)) else done(Result.failure(t.exception ?: IllegalStateException("failed")))
                    }
                } catch (e: Throwable) { done(Result.failure(e)) }
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun fetch(user: SignedInUser, lessonId: String, done: (Result<RemoteSubmission?>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection(SubmissionPayload.COLLECTION).document(SubmissionPayload.docId(user.uid, lessonId)).get()
                .addOnCompleteListener { t ->
                    try {
                        if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                        val doc = t.result
                        if (doc == null || !doc.exists()) done(Result.success(null))
                        else done(Result.success(RemoteSubmission(doc.getString("essay"), doc.getString("feedback")?.takeIf { it.isNotBlank() })))
                    } catch (e: Throwable) { done(Result.failure(e)) }
                }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }
}
