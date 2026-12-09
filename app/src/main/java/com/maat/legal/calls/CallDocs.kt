package com.maat.legal.calls

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

/**
 * مستند المكالمة زي ما هو في فايرستور: حالتها، وطرفيها، وأسماءهم، ومين قفلها.
 * The call document as it sits in Firestore: its state, its two sides, their names, and who ended it.
 */
data class CallDoc(
    val status: String,
    val callerUid: String,
    val calleeUid: String,
    val callerName: String,
    val calleeName: String,
    val endedBy: String
) {
    companion object {
        /** الحالات اللي الـWorker والتطبيق بيكتبوها. / The states the Worker and the app write. */
        const val RINGING = "ringing"
        const val ACCEPTED = "accepted"
        const val DECLINED = "declined"
        const val ENDED = "ended"
        const val FAILED = "failed"

        /** قراءة المستند من الخريطة اللي فايرستور بيرجعها، ومن غير أي انفجار لو حقل ناقص. */
        /** Reads the document from the map Firestore returns, without blowing up on a missing field. */
        fun from(data: Map<String, Any?>): CallDoc = CallDoc(
            status = text(data["status"]),
            callerUid = text(data["callerUid"]),
            calleeUid = text(data["calleeUid"]),
            callerName = text(data["callerName"]),
            calleeName = text(data["calleeName"]),
            endedBy = text(data["endedBy"])
        )

        private fun text(value: Any?): String = (value as? String).orEmpty().trim()
    }
}

/**
 * الكتابة والسماع على مستند المكالمة. الرفض هو الحاجة اللي التطبيق بيكتبها هنا: الحالة، ومين رفض،
 * ووقت الرفض، وثلاثتهم بس اللي القواعد بتقبلهم. والسماع هو اللي بيخلّي الرفض يوصل للمتصل من غير ما
 * يعمل حاجة، ويقفل شاشة المستقبل لو المتصل قفل المكالمة.
 *
 * Writing to and listening on the call document. A decline is what the app writes here: the status,
 * who declined, and when, and the rules accept those three alone. The listener is what makes a
 * decline reach the caller on its own, and closes the callee's screen when the caller ends the call.
 */
object CallDocs {

    /** الاختبار بيحط بديل هنا بدل فايرستور، فالكتابة بتتفحص من غير شبكة. */
    /** Tests put a stand-in here instead of Firestore, so a write is checked without a network. */
    @Volatile
    var writeOverride: ((String, Map<String, Any>, (Result<Unit>) -> Unit) -> Unit)? = null

    /** الاختبار بيقرا المستند من هنا بدل ما يسمع فايرستور. / Tests feed the document from here. */
    @Volatile
    var watchOverride: ((String, (CallDoc?) -> Unit) -> Unit)? = null

    /** الحقول اللي الرفض بيكتبها، وبالظبط اللي القواعد بتسمح بيه: تلاتة وبس. */
    /** The fields a decline writes, exactly what the rules allow: three and nothing else. */
    fun declineFields(uid: String): Map<String, Any> = mapOf(
        "status" to CallDoc.DECLINED,
        "endedBy" to uid,
        "endedAt" to FieldValue.serverTimestamp()
    )

    /**
     * بيرفض المكالمة: بيكتب declined و endedBy و endedAt. بيرجع فشل لو فايرستور مش متاح أو المستند
     * اتغيّر قبله، والشاشة بتقول للمستخدم إن الرفض مابوصلش.
     *
     * Declines the call: writes declined, endedBy and endedAt. Returns a failure when Firestore is
     * unavailable or the document changed first, and the screen tells the user the decline did not
     * arrive.
     */
    fun decline(callId: String, uid: String, done: (Result<Unit>) -> Unit = {}) {
        if (callId.isBlank() || uid.isBlank()) {
            done(Result.failure(CallFailure("bad_request", "")))
            return
        }
        val fields = declineFields(uid)
        val standIn = writeOverride
        if (standIn != null) {
            standIn(callId, fields, done)
            return
        }
        try {
            db().collection("calls").document(callId).update(fields)
                .addOnCompleteListener { task ->
                    done(
                        if (task.isSuccessful) Result.success(Unit)
                        else Result.failure(CallFailure("decline_failed", ""))
                    )
                }
        } catch (e: Throwable) {
            done(Result.failure(CallFailure("decline_failed", "")))
        }
    }

    /**
     * بيسمع المستند طول ما الشاشة مفتوحة، وبينده [onChange] بكل حالة جديدة، وبـnull لو القراءة فشلت
     * أو المستند مش موجود.
     *
     * Listens to the document while the screen is open, calling [onChange] with every new state, and
     * with null when the read failed or the document is gone.
     */
    fun watch(callId: String, onChange: (CallDoc?) -> Unit): ListenerRegistration? {
        if (callId.isBlank()) return null
        val standIn = watchOverride
        if (standIn != null) {
            standIn(callId, onChange)
            return null
        }
        return try {
            db().collection("calls").document(callId).addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onChange(null)
                    return@addSnapshotListener
                }
                val data = snapshot?.data
                onChange(if (data == null) null else CallDoc.from(data))
            }
        } catch (e: Throwable) {
            null
        }
    }

    private fun db(): FirebaseFirestore = FirebaseFirestore.getInstance()
}
