package com.maat.legal.calls

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions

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
    val calleeCandidates: List<String> = emptyList(),
    /** كل أعضاء المكالمة، وحقل كل واحد فيهم. / Every member of the call, and each one's field. */
    val participants: List<String> = emptyList(),
    val members: Map<String, CallMember> = emptyMap()
) {
    /** فلان عضو في المكالمة؟ المستند القديم مافيهوش participants، فبنقبل طرفيه. */
    /** Is this person a member? An old document has no participants, so its two sides count. */
    fun isMember(uid: String): Boolean =
        uid.isNotBlank() && (participants.contains(uid) || uid == callerUid || uid == calleeUid)

    /** الأعضاء اللي جوه دلوقتي، وبالترتيب اللي في المستند. / The members inside now, in document order. */
    fun joinedUids(): List<String> = participants.filter { members[it]?.state == CallMember.JOINED }

    /** اسم عضو، ومن المستند القديم من طرفيه. / A member's name, and from the old document's two sides. */
    fun nameOf(uid: String): String = members[uid]?.name.orEmpty().ifBlank {
        when (uid) {
            callerUid -> callerName
            calleeUid -> calleeName
            else -> ""
        }
    }

    /** حالة عضو: من غير حقل معناها بيترن عليه لسه. / A member's state: no field yet means still ringing. */
    fun stateOf(uid: String): String = members[uid]?.state ?: CallMember.RINGING

    /** عدد اللي جوه، والمستند القديم اللي مافيهوش أعضاء بيتحسب واحد. */
    /** How many are inside; an old document with no member fields counts as one. */
    fun insideCount(): Int = if (members.isEmpty()) 1 else joinedUids().size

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
            status = textOf(data["status"]),
            callerUid = textOf(data["callerUid"]),
            calleeUid = textOf(data["calleeUid"]),
            callerName = textOf(data["callerName"]),
            calleeName = textOf(data["calleeName"]),
            endedBy = textOf(data["endedBy"]),
            offer = rawOf(data["offer"]),
            answer = rawOf(data["answer"]),
            callerCandidates = stringsOf(data["callerCandidates"]),
            calleeCandidates = stringsOf(data["calleeCandidates"]),
            participants = stringsOf(data["participants"]),
            members = membersOf(data)
        )
    }
}

/**
 * الleg: مستند لكل زوج جوه المكالمة. العرض والرد بتاعين الزوج ده بس، والمرشحين كلهم في قايمة واحدة
 * مكتوب قبل كل واحد معرّف اللي كتبه، عشان الواحد مايرجّعش مرشحينه لنفسه.
 *
 * A leg: one document per pair inside the call. The offer and the answer belong to that pair alone,
 * and the candidates sit in one list with each writer's id in front of their own, so nobody feeds
 * their own candidates back into their own connection.
 */
data class LegDoc(
    val uids: List<String> = emptyList(),
    val offer: String = "",
    val answer: String = "",
    val candidates: List<String> = emptyList()
) {
    /** مرشحين الطرف التاني بس، بالترتيب. / The other side's candidates only, in order. */
    fun candidatesFrom(uid: String): List<String> {
        // اللي بيقرا لازم يكون طرف في الleg، وبياخد بس اللي كتبهم الطرف التاني. اللي مش من
        // المكالمة ما يقراش حاجة، وصاحب المرشح ما يقراش بتاعه.
        // Only a side of this leg reads, and it reads only what the other side wrote: somebody
        // outside the call reads nothing, and nobody reads their own candidates.
        if (uids.none { it == uid }) return emptyList()
        val peers = uids.filter { it != uid }
        return candidates
            .filter { entry -> peers.any { entry.startsWith(it + SEPARATOR) } }
            .map { it.substringAfter(SEPARATOR) }
    }

    companion object {
        /** الفاصل بين معرّف اللي كتب المرشح وبين المرشح. / Between the writer's id and the candidate. */
        const val SEPARATOR = "|"

        /** قراءة الleg من الخريطة اللي فايرستور بيرجعها. / Reads a leg from the map Firestore returns. */
        fun from(data: Map<String, Any?>): LegDoc = LegDoc(
            uids = stringsOf(data["uids"]),
            offer = rawOf(data["offer"]),
            answer = rawOf(data["answer"]),
            candidates = stringsOf(data["candidates"])
        )
    }
}

/** نص من غير قص، وأي حاجة مش نص بتتقري فراغ. / Text trimmed; anything that is not text reads empty. */
private fun textOf(value: Any?): String = (value as? String).orEmpty().trim()

/** نص SDP من غير قص: المسافات والأسطر فيه معنى. / SDP text untouched: its line breaks matter. */
private fun rawOf(value: Any?): String = (value as? String).orEmpty()

/** قايمة نصوص، وأي عنصر مش نص بيتنسى. / A list of strings; anything that is not one is skipped. */
private fun stringsOf(value: Any?): List<String> =
    (value as? List<*>).orEmpty().filterIsInstance<String>()

/** حقل كل عضو من الحقول اللي بتبدأ بـ`m_`. / Each member's field, from the keys starting with `m_`. */
private fun membersOf(data: Map<String, Any?>): Map<String, CallMember> {
    val members = LinkedHashMap<String, CallMember>()
    for ((key, value) in data) {
        if (!key.startsWith(CallMember.PREFIX)) continue
        val uid = key.substring(CallMember.PREFIX.length)
        if (uid.isEmpty()) continue
        val field = value as? Map<*, *> ?: continue
        members[uid] = CallMember(
            uid = uid,
            state = textOf(field["state"]),
            name = textOf(field["name"]),
            role = textOf(field["role"]),
            lastSeen = millisOf(field["lastSeen"])
        )
    }
    return members
}

/** وقت النبضة: رقم، أو ختم وقت من فايرستور، وأي حاجة تانية صفر. / A heartbeat time: a number, a Firestore timestamp, or zero. */
private fun millisOf(value: Any?): Long = when (value) {
    is Number -> value.toLong()
    is com.google.firebase.Timestamp -> value.toDate().time
    else -> 0L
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

    /** الاختبار بيسمع الleg من هنا بدل فايرستور. / Tests feed a leg from here. */
    @Volatile
    var legWatchOverride: ((String, String, (LegDoc?) -> Unit) -> Unit)? = null

    /**
     * حقل العضو: حالته وآخر نبضة، وبس. الاسم والدور بيكتبهم الـWorker، والقواعد بتمنع التطبيق إنه
     * يغيّرهم. والكتابة بتتم بمسار الحقل نفسه (`m_x.state`) مش بخريطة جوه `m_x`: الكتابة بخريطة
     * بتستبدل حقل العضو كله، فالاسم والدور بيتمسحوا والقواعد بترفض الكتابة، والنبضة ما بتوصلش
     * أبدًا، فالطرف التاني بيعتبر اللي معاه خرج بعد ٩٠ ثانية والصوت بيقطع في نص المكالمة.
     *
     * A member field: the state and the last heartbeat, nothing else. The Worker writes the name and
     * the role and the rules stop the app changing them. The write goes to the field's own path
     * (`m_x.state`) rather than a map inside `m_x`: a map write replaces the whole member field, so the
     * name and the role are wiped, the rules refuse the write, the heartbeat never lands, and the other
     * side counts this side as gone after ninety seconds and the audio dies in the middle of the call.
     */
    fun memberFields(uid: String, state: String): Map<String, Any> = mapOf(
        CallMember.field(uid) + ".state" to state,
        CallMember.field(uid) + ".lastSeen" to FieldValue.serverTimestamp()
    )

    /**
     * الحقول اللي الرفض بيكتبها: الحالة، ومين رفض، ووقت الرفض، وحقل الرفض نفسه بيقول إنه خرج —
     * القواعد بترفض قفل أو رفض من غير الخروج ده، عشان المكالمة ماتتقفلش من غير ما حد يخرج منها.
     *
     * The fields a decline writes: the status, who declined, when, and the decliner's own field saying
     * they left. The rules refuse a decline or an end without that exit, so a call is never closed
     * while the one closing it is still inside it.
     */
    fun declineFields(uid: String): Map<String, Any> =
        mapOf(
            "status" to CallDoc.DECLINED,
            "endedBy" to uid,
            "endedAt" to FieldValue.serverTimestamp()
        ) + memberFields(uid, CallMember.LEFT)

    /** الحقول اللي القفل بيكتبها: نفس حقول الرفض، والحالة ended. / The hang-up fields: the same, with the status ended. */
    fun endFields(uid: String): Map<String, Any> =
        mapOf(
            "status" to CallDoc.ENDED,
            "endedBy" to uid,
            "endedAt" to FieldValue.serverTimestamp()
        ) + memberFields(uid, CallMember.LEFT)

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

    /** معرّف الleg: المعرّفين مرتبين، عشان الاتنين يحسبوا نفس الاسم. */
    /** The leg's id: both ids sorted, so the two sides compute the same name. */
    fun legId(a: String, b: String): String = listOf(a, b).sorted().joinToString("_")

    /** مسار الleg زي ما بيتكتب في السجل والاختبار. / The leg's path as written in the log and the tests. */
    fun legPath(callId: String, pairId: String): String = callId + "/legs/" + pairId

    /** حقول عرض الleg: المعرّفين والعرض. الرد ما بيتكتبش هنا عشان ما يتمسحش لو العرض اتكتب تاني. */
    /** The leg offer's fields: the two ids and the offer. The answer is not written here, so a re-offer never clears it. */
    fun legOfferFields(uids: List<String>, sdp: String): Map<String, Any> = mapOf(
        "uids" to uids,
        "offer" to sdp,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    /** حقول رد الleg: المعرّفين والرد. / The leg answer's fields: the two ids and the answer. */
    fun legAnswerFields(uids: List<String>, sdp: String): Map<String, Any> = mapOf(
        "uids" to uids,
        "answer" to sdp,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    /** حقول مرشحين الleg: قايمة واحدة، وكل مرشح قبله معرّف اللي كتبه. */
    /** The leg's candidate fields: one list, each candidate carrying its writer's id. */
    fun legCandidateFields(uids: List<String>, uid: String, encoded: List<String>): Map<String, Any> = mapOf(
        "uids" to uids,
        "candidates" to FieldValue.arrayUnion(*encoded.map { uid + LegDoc.SEPARATOR + it }.toTypedArray()),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    /** بيكتب عرض الleg. / Writes the leg's offer. */
    fun sendLegOffer(
        callId: String,
        pairId: String,
        uids: List<String>,
        sdp: String,
        done: (Result<Unit>) -> Unit = {}
    ) = writeLeg(callId, pairId, legOfferFields(uids, sdp), "offer_failed", done)

    /** بيكتب رد الleg. / Writes the leg's answer. */
    fun sendLegAnswer(
        callId: String,
        pairId: String,
        uids: List<String>,
        sdp: String,
        done: (Result<Unit>) -> Unit = {}
    ) = writeLeg(callId, pairId, legAnswerFields(uids, sdp), "answer_failed", done)

    /** بيضيف مرشحين الleg. / Adds the leg's candidates. */
    fun sendLegCandidates(
        callId: String,
        pairId: String,
        uids: List<String>,
        uid: String,
        encoded: List<String>,
        done: (Result<Unit>) -> Unit = {}
    ) = writeLeg(callId, pairId, legCandidateFields(uids, uid, encoded), "candidates_failed", done)

    /** بيعلّم العضو إنه جوه، أو خرج، أو نبضة. / Marks the member inside, out, or a heartbeat. */
    fun mark(callId: String, uid: String, state: String, done: (Result<Unit>) -> Unit = {}) =
        write(callId, uid, memberFields(uid, state), "member_failed", done)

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
     * كتابة الleg نفسها: `set` بالدمج، لأن أول واحد بيكتب في الleg بيعمله، والتاني بيحدّثه، والاتنين
     * ليهم نفس الحقول اللي القواعد بتقبلها.
     *
     * The leg write itself: `set` with merge, because whoever writes first creates the leg and the
     * other updates it, and both keep to the same fields the rules accept.
     */
    private fun writeLeg(
        callId: String,
        pairId: String,
        fields: Map<String, Any>,
        failureCode: String,
        done: (Result<Unit>) -> Unit
    ) {
        if (callId.isBlank() || pairId.isBlank()) {
            done(Result.failure(CallFailure("bad_request", "")))
            return
        }
        val standIn = writeOverride
        if (standIn != null) {
            standIn(legPath(callId, pairId), fields, done)
            return
        }
        try {
            db().collection("calls").document(callId).collection("legs").document(pairId)
                .set(fields, SetOptions.merge())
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

    /**
     * بيسمع الleg بتاع زوج واحد طول ما المكالمة شغالة، وبينده [onChange] بكل حالة جديدة، وبـnull لو
     * القراءة فشلت. كل زوج عنده مستمع واحد على مستنده هو، ومحدش بيسمع على زوج مش بتاعه.
     *
     * Listens to one pair's leg while the call runs, calling [onChange] with every new state and with
     * null when the read failed. Each pair has one listener on its own document, and nobody listens
     * on a pair that is not theirs.
     */
    fun watchLeg(callId: String, pairId: String, onChange: (LegDoc?) -> Unit): ListenerRegistration? {
        if (callId.isBlank() || pairId.isBlank()) return null
        val standIn = legWatchOverride
        if (standIn != null) {
            standIn(callId, pairId, onChange)
            return null
        }
        return try {
            db().collection("calls").document(callId).collection("legs").document(pairId)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        onChange(null)
                        return@addSnapshotListener
                    }
                    val data = snapshot?.data
                    onChange(if (data == null) null else LegDoc.from(data))
                }
        } catch (e: Throwable) {
            null
        }
    }

    private fun db(): FirebaseFirestore = FirebaseFirestore.getInstance()
}
