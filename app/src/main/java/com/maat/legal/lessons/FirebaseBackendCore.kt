package com.maat.legal.lessons

import com.google.firebase.auth.FirebaseAuth
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FirebaseFirestore

/**
 * الأساس اللي كل تنفيذات الباك إند بتستخدمه: جلسة فايربيس، وقاعدة البيانات، وتسجيل الفشل، ومستمع واحد على مجموعة.
 *
 * The foundation every backend implementation uses: the Firebase session, the database,
 * failure logging, and one listener on a collection.
 */

// أسماء مجموعات فايرستور اللي أكتر من تنفيذ بيستخدمها، في مكان واحد.
// The Firestore collection names more than one implementation uses, in one place.
internal const val SETTINGS_DOC = "main"

/** مجموعة الرسائل: كل رسالة فيها طرفيها، فالطالب والمعلم بيشوفوا نفس المحادثة. */
internal const val MESSAGES = "messages"

/** مجموعة الأكواد: مستند لكل كود، ومعرّفه هو الكود نفسه. */
internal const val CODES = "codes"

/** فهرس الأكواد: مستند لكل كود فيه الإيميل بس، ومقروء قبل الدخول. */
internal const val CODES_INDEX = "codeIndex"

internal fun auth(): FirebaseAuth? = try { FirebaseAuth.getInstance() } catch (e:Throwable) { null }

internal fun db(): FirebaseFirestore? = try { FirebaseFirestore.getInstance() } catch (e:Throwable) { null }

/**
 * المستخدم اللي داخل دلوقتي، أو null لو مفيش حد. الجلسة بتستخدمها في واجهتها، والمحاضرات بتستخدمها
 * عشان تعرف مين بينشر، فالنسخة واحدة في المكانين.
 *
 * The user signed in now, or null when nobody is. The session uses it behind its own member and the
 * lectures use it to know who is publishing, so the one copy serves both.
 */
internal fun signedInUser(): SignedInUser? = try {
    val u = auth()?.currentUser
    if (u == null) null else SignedInUser(u.uid, u.email.orEmpty(), u.displayName.orEmpty())
} catch (e: Throwable) { null }

internal fun logFailure(area: String, e: Throwable) {
    try {
        com.maat.legal.util.ErrorLog.record(com.google.firebase.FirebaseApp.getInstance().applicationContext, area, e)
    } catch (inner: IllegalStateException) {
        // FirebaseApp is not initialised, so there is nowhere to write the line.
    }
}

internal fun fail(t: com.google.android.gms.tasks.Task<*>) = Result.failure<Unit> (t.exception ?: IllegalStateException("failed"))

/** مستند الطالب زي ما الشاشة والأدمن بيقراه. / A student's document as the screen and the admin read it. */
internal fun userRowOf(doc: com.google.firebase.firestore.DocumentSnapshot): UserRow =
    UserRow(doc.id, doc.getString("email").orEmpty(), doc.getString("name").orEmpty(),
        doc.getBoolean("suspended") == true, doc.getTimestamp("lastSeen")?.toDate()?.time,
        doc.getString("governorate").orEmpty(), doc.getString("university").orEmpty(),
        doc.getString("faculty").orEmpty(),
        doc.getBoolean("verified") ?: true, doc.getString("codeType").orEmpty(),
        doc.getString("code").orEmpty())

/**
 * مستمع واحد على مجموعة، وبيرجّع دالة تفصله. [statusFilter] بيقصر المستمع على حالة واحدة.
 * One listener on a collection, returning its detach function. [statusFilter] narrows it to one status.
 */
internal fun <T> watch(collection: String, statusFilter: String?, onData: (Result<List<T>>) -> Unit,
                      map: (com.google.firebase.firestore.DocumentSnapshot) -> T): () -> Unit {
    try {
        val d = db() ?: run { onData(Result.failure(IllegalStateException("no db"))); return { } }
        val ref = if (statusFilter == null) d.collection(collection)
                  else d.collection(collection).whereEqualTo("status", statusFilter)
        val reg = ref.addSnapshotListener { snap, err ->
            if (err != null) { onData(Result.failure(err)); return@addSnapshotListener }
            onData(Result.success(snap?.documents?.map { map(it) }.orEmpty()))
        }
        return { try { reg.remove() } catch (e: Throwable) {
            // شيل مستمع: اللي اتشال قبل كده مالوش نداء تاني.
            // Removing a listener: one already removed has nothing left to remove.
        } }
    } catch (e: Throwable) { onData(Result.failure(e)); return { } }
}
