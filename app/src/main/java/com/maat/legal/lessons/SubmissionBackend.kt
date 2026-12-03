package com.maat.legal.lessons

import android.content.Context
import android.net.ConnectivityManager

/**
 * One document per student per lesson in the Firestore collection "submissions", id = uid_lessonId.
 * The first write also carries createdAt. Exam and essay writes merge into the same document.
 */
object SubmissionPayload {
    const val COLLECTION = "submissions"

    fun docId(uid: String, lessonId: String) = "${uid}_$lessonId"

    /** Fields every write carries. userId is exactly the signed-in uid. */
    private fun base(userId: String, lessonId: String, email: String): MutableMap<String, Any> =
        linkedMapOf("userId" to userId, "lessonId" to lessonId, "email" to email)

    fun exam(userId: String, lessonId: String, email: String, answers: List<AnswerRecord>): Map<String, Any> =
        base(userId, lessonId, email).apply {
            put("answers", answers.map { it.toMap() })
            put("score", answers.count { it.correct })
            put("total", answers.size)
        }

    fun essay(userId: String, lessonId: String, email: String, essay: String): Map<String, Any> =
        base(userId, lessonId, email).apply { put("essay", essay) }
}

/** A short code for a failed call, so the screen can say what actually went wrong instead of a generic message. */
fun failureCode(t: Throwable): String = when (t) {
    is com.google.firebase.firestore.FirebaseFirestoreException -> t.code.name
    is com.google.firebase.auth.FirebaseAuthException -> t.errorCode
    is com.google.firebase.FirebaseNetworkException -> "NETWORK"
    else -> t.message?.takeIf { it.isNotBlank() && it.length < 40 } ?: t.javaClass.simpleName
}

data class SignedInUser(val uid: String, val email: String)

/** What the student's document holds that the screen shows back. */
data class RemoteSubmission(val essay: String?, val feedback: String?)

/** Everything the lesson screen needs from the cloud. All calls are asynchronous and never throw. */
interface SubmissionBackend {
    fun currentUser(): SignedInUser?
    fun signIn(email: String, password: String, done: (Result<SignedInUser>) -> Unit)
    fun signUp(email: String, password: String, done: (Result<SignedInUser>) -> Unit)
    fun signOut()
    /** Merges [fields] into the student's document; adds createdAt only when the document does not exist yet. */
    fun upsert(user: SignedInUser, lessonId: String, fields: Map<String, Any>, done: (Result<Unit>) -> Unit)
    /** The student's document for the lesson, or null when none. */
    fun fetch(user: SignedInUser, lessonId: String, done: (Result<RemoteSubmission?>) -> Unit)
}

object SubmissionService {
    @Volatile var backend: SubmissionBackend = FirebaseSubmissionBackend()

    /** Tests replace this; production leaves it null. */
    @Volatile var onlineOverride: Boolean? = null

    fun isOnline(context: Context): Boolean = onlineOverride ?: try {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork
        val caps = if (net == null) null else cm.getNetworkCapabilities(net)
        caps != null && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (e: Throwable) { false }
}
