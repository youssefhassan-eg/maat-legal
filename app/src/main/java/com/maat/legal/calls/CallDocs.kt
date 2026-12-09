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
    val endedBy: String,
    /** عرض المتصل ورد المستقبل: نص SDP، وفاضي لحد ما الطرف يبعت. / The offer and the answer: SDP text, empty until sent. */
    val offer: String = "",
    val answer: String = "",
    /** مرشحين كل طرف بالترتيب اللي اتكتبوا بيه. / Each side's candidates, in the order they were written. */
    val callerCandidates: List<String> = emptyList(),
    val calleeCandidates: List<String> = emptyList()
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
            endedBy = text(data["endedBy"]),
            offer = raw(data["offer"]),
            answer = raw(data["answer"]),
            callerCandidates = list(data["callerCandidates"]),
            calleeCandidates = list(data["calleeCandidates"])
        )

        private fun text(value: Any?): String = (value as? String).orEmpty().trim()

        /** نص SDP من غير قص: المسافات والأسطر فيه معنى. / SDP text untouched: its line breaks matter. */
        private fun raw(value: Any?): String = (value as? String).orEmpty()

        /** قايمة نصوص، وأي عنصر مش نص بيتنسى. / A list of strings; anything that is not one is skipped. */
        private fun list(value: Any?): List<String> =
            (value as? List<*>).orEmpty().filterIsInstance<String>()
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

    /** الاختبار بيقرا المستند مرة واحدة من هنا بدل فايرستور. / Tests answer the one-shot read from here. */
    @Volatile
    var readOverride: ((String, (CallDoc?) -> Unit) -> Unit)? = null

    /** الحقول اللي الرفض بيكتبها، وبالظبط اللي القواعد بتسمح بيه: تلاتة وبس. */
    /** The fields a decline writes, exactly what the rules allow: three and nothing else. */
    fun declineFields(uid: String): Map<String, Any> = mapOf(
        "status" to CallDoc.DECLINED,
        "endedBy" to uid,
        "endedAt" to FieldValue.serverTimestamp()
    )

    /** الحقول اللي القفل بيكتبها: نفس التلاتة اللي القواعد بتسمح بيها، والحالة ended. */
    /** The fields a hang-up writes: the same three the rules allow, with the status ended. */
    fun endFields(uid: String): Map<String, Any> = mapOf(
        "status" to CallDoc.ENDED,
        "endedBy" to uid,
        "endedAt" to FieldValue.serverTimestamp()
    )

    /** حقول عرض المتصل: العرض ووقت الكتابة، وبس. / The caller's offer fields: the offer and the write time. */
    fun offerFields(sdp: String): Map<String, Any> = mapOf(
        "offer" to sdp,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    /** حقول رد المستقبل: الرد ووقت الكتابة، وبس. / The callee's answer fields: the answer and the write time. */
    fun answerFields(sdp: String): Map<String, Any> = mapOf(
        "answer" to sdp,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    /**
     * حقول المرشحين: الحقل بتاع الطرف ده بس، بإضافة من غير مسح (arrayUnion)، وهو اللي القواعد
     * بتطلبه: المرشحين بيزيدوا ومابيتشالوش. [asCaller] بيحدد أنهي حقل.
     *
     * The candidate fields: this side's own field only, added to and never replaced (arrayUnion),
     * which is what the rules ask: candidates grow and are never removed. [asCaller] picks the field.
     */
    fun candidateFields(asCaller: Boolean, encoded: List<String>): Map<String, Any> = mapOf(
        (if (asCaller) "callerCandidates" else "calleeCandidates") to
            FieldValue.arrayUnion(*encoded.toTypedArray()),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    /** بيكتب عرض المتصل. / Writes the caller's offer. */
    fun sendOffer(callId: String, uid: String, sdp: String, done: (Result<Unit>) -> Unit = {}) =
        write(callId, uid, offerFields(sdp), "offer_failed", done)

    /** بيكتب رد المستقبل. / Writes the callee's answer. */
    fun sendAnswer(callId: String, uid: String, sdp: String, done: (Result<Unit>) -> Unit = {}) =
        write(callId, uid, answerFields(sdp), "answer_failed", done)

    /** بيضيف مرشحين لطرف واحد. / Adds candidates for one side. */
    fun sendCandidates(
        callId: String,
        uid: String,
        asCaller: Boolean,
        encoded: List<String>,
        done: (Result<Unit>) -> Unit = {}
    ) = write(callId, uid, candidateFields(asCaller, encoded), "candidates_failed", done)

    /**
     * بيرفض المكالمة: بيكتب declined و endedBy و endedAt. بيرجع فشل لو فايرستور مش متاح أو المستند
     * اتغيّر قبله، والشاشة بتقول للمستخدم إن الرفض مابوصلش.
     *
     * Declines the call: writes declined, endedBy and endedAt. Returns a failure when Firestore is
     * unavailable or the document changed first, and the screen tells the user the decline did not
     * arrive.
     */
    fun decline(callId: String, uid: String, done: (Result<Unit>) -> Unit = {}) =
        write(callId, uid, declineFields(uid), "decline_failed", done)

    /**
     * بيقفل المكالمة: بيكتب ended و endedBy و endedAt. ده اللي بيخلّي المتصل اللي غيّر رأيه يوقف
     * رنين المستقبل بدل ما يسيبه يرن لحد ما وقت المكالمة يخلص.
     *
     * Ends the call: writes ended, endedBy and endedAt. This is what stops the callee's phone ringing
     * when the caller changes their mind, instead of ringing until the call's time runs out.
     */
    fun end(callId: String, uid: String, done: (Result<Unit>) -> Unit = {}) =
        write(callId, uid, endFields(uid), "end_failed", done)

    /** الكتابة نفسها: تلات حقول بس، والبديل في الاختبار بياخد نفس الطريق. */
    /** The write itself: three fields only, and the test stand-in takes the same path. */
    private fun write(
        callId: String,
        uid: String,
        fields: Map<String, Any>,
        failureCode: String,
        done: (Result<Unit>) -> Unit
    ) {
        if (callId.isBlank() || uid.isBlank()) {
            done(Result.failure(CallFailure("bad_request", "")))
            return
        }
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
                        else Result.failure(CallFailure(failureCode, ""))
                    )
                }
        } catch (e: Throwable) {
            done(Result.failure(CallFailure(failureCode, "")))
        }
    }

    /**
     * بيقرا المستند مرة واحدة: شاشة المكالمة اللي بتتفتح على مكالمة موجودة (من الإشعار أو من زرار
     * «افتح المكالمة الحالية») لازم تعرف حالتها قبل ما تعرض أي حاجة، والقراءة دي بتقبلها القواعد
     * لأن اللي بيقرا طرف في المكالمة.
     *
     * Reads the document once: a call screen opened on a call that already exists (from the
     * notification or from the "open the current call" button) has to know its state before showing
     * anything, and the rules accept this read because the reader is a party to the call.
     */
    fun read(callId: String, done: (CallDoc?) -> Unit) {
        if (callId.isBlank()) {
            done(null)
            return
        }
        val standIn = readOverride
        if (standIn != null) {
            standIn(callId, done)
            return
        }
        try {
            db().collection("calls").document(callId).get()
                .addOnCompleteListener { task ->
                    val data = try {
                        task.result?.data
                    } catch (e: Throwable) {
                        null
                    }
                    done(if (data == null) null else CallDoc.from(data))
                }
        } catch (e: Throwable) {
            done(null)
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
