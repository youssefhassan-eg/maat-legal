package com.maat.legal.calls

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.maat.legal.util.ErrorLog

/**
 * المكالمة الشغالة نفسها، من غير أي شاشة: المحرك اللي فيه الـPeerConnection والمايك والسماعة، ووضع
 * الصوت، والرنة، وحارس المايك، والسماع على مستند المكالمة، ومؤقت انتظار الصوت.
 *
 * الشاشة بتتعلق بيها وبتتشال منها. لما الشاشة تتقفل أو التطبيق يروح للخلفية، الشاشة بتتشال والمكالمة
 * بتفضل شغالة بنفس المحرك. ولما المكالمة تموت من غير شاشة، هي اللي بتكتب ended في المستند، فالطرفين
 * مايفضلوش معلّقين في مكالمة خلصت.
 *
 * The live call itself, with no screen in it: the engine holding the PeerConnection, the microphone
 * and the speaker, the audio mode, the ringing, the microphone guard, the call document listener and
 * the audio watchdog.
 *
 * The screen attaches to it and detaches from it. When the screen closes or the app goes to the
 * background the screen detaches and the call carries on with the same engine. When the call dies
 * with no screen, this is what writes ended into the document, so neither side is left stuck inside
 * a call that is over.
 */
class CallRuntime private constructor(
    private val app: Context,
    val callId: String,
    val outgoing: Boolean,
    val peerName: String,
    /** معرّف الطرف التاني في مكالمة الاتنين. التالت بييجي من المستند. / The other side's id in a two-person call; the third comes from the document. */
    val peerUid: String
) {

    /** اللي الشاشة بتسمعه من المكالمة. الشاشة اختيارية: المكالمة شغالة من غيرها. */
    /** What the screen hears from the call. The screen is optional: the call runs without it. */
    interface Listener {
        fun onCallAccepted()
        fun onVoiceConnected()
        fun onVoiceWeak()
        fun onVoiceFailed(code: String)
        fun onCallDeclined(by: String)
        fun onCallEnded()
        fun onMicSilenced(silenced: Boolean)

        /** واحد تاني دخل المكالمة، باسمه. / Somebody else came into the call, by name. */
        fun onPeerJoined(name: String) {}

        /**
         * واحد تاني خرج منها، باسمه، و[alone] لما مايفضلش معايا حد تاني في المكالمة.
         * Somebody else left it, by name, and [alone] when nobody else is left with me in the call.
         */
        fun onPeerLeft(name: String, alone: Boolean) {}

        /** leg واحد وقع ولسه ممكن يرجع. / One leg dropped and can still come back. */
        fun onPeerFailed(name: String) {}

        /** زرار «ارجع للمكالمة» يتعرض أو يتشال. / The "back to the call" button shows or goes. */
        fun onCanRejoin(can: Boolean) {}
    }

    var listener: Listener? = null
        private set

    /** معرّف الحساب اللي بيكتب في المستند. بيتحدّث من الشاشة كل ما تعمل حاجة. */
    /** The account id that writes to the document. Refreshed by the screen on every action. */
    @Volatile
    var uid: String = ""

    /** المستند قال accepted، أو اللي رد عنده قال. / The document said accepted, or the answerer did. */
    var accepted: Boolean = false
        private set

    /** الصوت وصل فعلًا. / The audio actually arrived. */
    var connected: Boolean = false
        private set

    /** أول لحظة قبلت فيها المكالمة، لعدّاد المدة. / When the call was accepted, for the length counter. */
    var acceptedAt: Long = 0L
        private set

    /** مين رفض، لو المستند قال مرفوضة. / Who declined, when the document says declined. */
    var declinedBy: String = ""
        private set

    /** الlegs: واحد لكل واحد تاني في المكالمة، بمفتاح معرّفه. / The legs: one per other person, keyed by their id. */
    private val legs = LinkedHashMap<String, CallVoice>()
    private val legWatches = LinkedHashMap<String, com.google.firebase.firestore.ListenerRegistration?>()

    /** اللي الleg بتاعه وقع ولسه في المكالمة: دول اللي زرار «ارجع للمكالمة» بيشتغل عليهم. */
    /** Whoever's leg dropped while they are still in the call: the "back to the call" button is for them. */
    private val failedPeers = LinkedHashSet<String>()

    /** وضع الصوت واحد لكل الlegs: مايك واحد وسماعة واحدة. / One audio mode for all legs: one mic, one speaker. */
    private var router: AudioRouter? = null
    private var relay: TurnConfig? = null
    private var started = false
    private var watch: com.google.firebase.firestore.ListenerRegistration? = null
    private var lastDoc: CallDoc? = null
    private var mutedState = false
    private var speakerState = false
    private var stopped = false

    /** محاولات كتابة القفل اللي فشلت لحد دلوقتي. / How many end writes have failed so far. */
    private var endTries = 0

    /** قفل «آخر واحد» اتبعت مرة واحدة. / The "last one" end has been sent once. */
    private var endedAlone = false

    private val handler = Handler(Looper.getMainLooper())
    private val watchdog = Runnable { fail("audio_timeout") }

    /**
     * مكالمة لسه بترن بعد ما وقت الرنين خلص: اللي بيرن عليه مابيردش (شبكته وقعت، أو التطبيق عنده
     * اتقفل)، والمكالمة بتتقفل في المستند عشان الطرفين مايفضلوش مستنيين.
     *
     * A call still ringing after the ring time is over: the other side is not answering (its network
     * dropped, or its app was closed), and the call is ended in the document so neither side waits.
     */
    private val ringTimeout = Runnable { timeUp() }
    private val ringer = CallRinger(app)
    private var guard: MicGuard? = null

    /** بيتعلّق بالشاشة. آمن لو اتنده أكتر من مرة. / Attaches to the screen. Safe to call twice. */
    fun attach(screen: Listener) {
        listener = screen
    }

    /** الشاشة بتتشال والمكالمة بتكمل. / The screen detaches and the call carries on. */
    fun detach(screen: Listener) {
        if (listener === screen) listener = null
    }

    /**
     * بيبدأ الصوت والخدمة والسماع على المستند. بيتنده مرة واحدة لكل مكالمة، والنداء التاني بيرجع
     * على طول عشان ما يتبنيش اتصال تاني.
     *
     * Starts the voice, the service and the document listener. Once per call; a second call returns at
     * once so a second connection is never built.
     */
    fun start(relay: TurnConfig?) {
        if (stopped || started) return
        started = true
        this.relay = relay
        if (router == null) router = AudioRouter(app)
        // الleg الأول بيتفتح على طول لو معروف مين الطرف التاني، والباقي بيجي مع المستند.
        // The first leg opens at once when the other side is known, and the rest come with the document.
        val doc = lastDoc
        if (doc != null) {
            syncLegs(doc)
        } else if (peerUid.isNotBlank()) {
            openLeg(peerUid)
        }
        // مفيش leg لسه (مش عارفين الطرف التاني): الصوت بيستنى المستند، وأول ما يجي بيتفتح الleg.
        // No leg yet (the other side is unknown): the voice waits for the document, and the leg opens
        // the moment it arrives.
        handler.removeCallbacks(heartbeat)
        handler.postDelayed(heartbeat, HEARTBEAT_MS)
        // الخدمة هي اللي بتخلّي العملية عايشة بعد ما الشاشة تتقفل، والحارس بيقول لو أندرويد سكّت المايك.
        // The service is what keeps the process alive once the screen closes, and the guard says if
        // Android silenced the microphone.
        CallService.endRequest = {
            // القفل الأول، وبعدين الشاشة: القفل بيكتب ended، والنداء على الشاشة بعديه بيرجّعها
            // للحالة اللي خلصت من غير ما تقفل المكالمة تاني.
            // End first, then the screen: ending writes ended, and telling the screen afterwards puts
            // it in the finished state without ending the call a second time.
            val screen = listener
            stop(true)
            screen?.onCallEnded()
        }
        CallService.start(app, callId, peerName)
        guard?.stop()
        guard = MicGuard(app) { silenced -> listener?.onMicSilenced(silenced) }
        guard?.start()
    }

    /** المكالمة قبلت، وأي leg جديد بيتفتح. */
    /** The call was accepted, and any new leg opens. */
    fun markAccepted() {
        if (acceptedAt == 0L) acceptedAt = SystemClock.elapsedRealtime()
        accepted = true
        handler.removeCallbacks(ringTimeout)
        lastDoc?.let { syncLegs(it) }
        // مؤقت الصوت مابيبدأش هنا: القبول مش معناه إن التفاوض بدأ. الطرف التاني ممكن يكون على تليفون
        // بطيء وجهّز عرضه متأخر، والمؤقت كان بيقفل المكالمة قبل ما العرض يوصل أصلًا. بيبدأ لما الleg
        // تستلم وصف الطرف التاني، فبيقيس التفاوض نفسه مش سرعة التليفون التاني.
        //
        // The audio timer does not start here: accepting is not the negotiation starting. The other
        // side may be on a slow phone and get its offer out late, and the timer used to end the call
        // before the offer even arrived. It starts when a leg receives the other side's description,
        // so it measures the negotiation itself, not the other phone's speed.
    }

    /** كتم المايك أو فكّه، وبيرجع الحالة الجديدة. / Mutes or unmutes; returns the new state. */
    fun setMuted(value: Boolean): Boolean {
        mutedState = value
        // الكتم واحد للمايك، فبيتطبّق على كل الlegs. / Muting is the microphone's, so it reaches every leg.
        for (leg in legs.values.toList()) {
            try {
                leg.setMuted(value)
            } catch (e: Throwable) {
                // كتم leg واحد: عطل في leg مايوقفش كتم الباقيين.
                // Muting one leg: a failure on one leg does not stop muting the others.
            }
        }
        return mutedState
    }

    /** السماعة الخارجية، وبيرجع الحالة الجديدة. / The loudspeaker; returns the new state. */
    fun setSpeaker(on: Boolean): Boolean {
        val applied = try {
            legs.values.firstOrNull()?.setSpeaker(on) ?: false
        } catch (e: Throwable) {
            false
        }
        speakerState = applied
        return applied
    }

    /** الleg بتاعه وقع ولسه في المكالمة؟ / Did their leg drop while they are still in the call? */
    val canRejoin: Boolean get() = failedPeers.isNotEmpty()

    /** اللي وقعوا في المكالمة دي، للقراءة بس. للاختبار يشوف مين اتسجل. / Who dropped in this call, read-only, so a test can see who was recorded. */
    internal val failedPeerUids: List<String> get() = failedPeers.toList()

    /** اللي لسه في المكالمة معايا، بأسمائهم. / Who is still inside the call with me, by name. */
    val othersInside: List<String>
        get() {
            val doc = lastDoc ?: return emptyList()
            return doc.participants
                .filter { it != uid && doc.stateOf(it) != CallMember.LEFT }
                .map { doc.nameOf(it) }
        }

    /** المكالمة فيها تلاتة أو أكتر؟ / Are there three or more in this call? */
    val isGroup: Boolean get() = othersInside.size >= 2

    /** معرّفات كل اللي في المكالمة دلوقتي، عشان قايمة الإضافة تستثنيهم. */
    /** The ids of everyone in the call now, so the add list leaves them out. */
    val participantUids: List<String> get() = lastDoc?.participants.orEmpty()

    /**
     * بيرجع يفتح الlegs اللي وقعت، من غير ما يبدأ مكالمة جديدة: اللي فشل بيقفل ويحاول تاني بنفس
     * المستند، واللي نجح ما بيتلمسش.
     *
     * Reopens the legs that dropped, without starting a new call: a failed leg is closed and tried
     * again on the same document, and a working one is left alone.
     */
    fun rejoin() {
        if (stopped) return
        val peers = ArrayList(failedPeers)
        failedPeers.clear()
        for (peer in peers) {
            closeLeg(peer)
            openLeg(peer)
        }
        listener?.onCanRejoin(false)
    }

    /** آخر حالة وصلت من المستند. / The last document state that arrived. */
    fun onDoc(doc: CallDoc) {
        if (stopped) return
        val before = lastDoc
        lastDoc = doc
        syncLegs(doc)
        for (leg in legs.values.toList()) {
            try {
                leg.onDoc(doc)
            } catch (e: Throwable) {
                // تحديث leg واحد بالمستند: عطل في leg مايوقفش باقي المكالمة.
                // Handing the document to one leg: a failure there does not stop the rest of the call.
            }
        }
        // واحد دخل: بيتقال باسمه مرة واحدة، مش مع كل تحديث للمستند.
        // Somebody came in: it is said once, by name, not on every document update.
        for (member in doc.participants) {
            if (member == uid) continue
            val wasInside = before != null && before.stateOf(member) == CallMember.JOINED
            if (wasInside && doc.stateOf(member) == CallMember.LEFT) {
                // خرج: بيتقال باسمه مرة واحدة، ولو ما فضلش معايا حد بيتقال إن المكالمة قفلت.
                // Left: said once, by name, and when nobody is left with me it says the call ended.
                listener?.onPeerLeft(doc.nameOf(member), leftAlone(doc, member))
                continue
            }
            if (wasInside) continue
            if (doc.stateOf(member) == CallMember.JOINED) listener?.onPeerJoined(doc.nameOf(member))
        }
        // فضل واحد بس في المكالمة: هو اللي بيقفلها على الباقيين، عشان مايفضلش حد في مكالمة مالهاش تاني.
        // Only one is left in the call: they end it for the others, so nobody is left in a call with
        // no one else in it.
        // الشرط مقسوم على سطرين عشان Detekt: نفس المعنى بالحرف، أربع شروط في if واحدة كانت بتعدّي
        // حد التعقيد. القسمة مابتغيّرش السلوك.
        // The condition is split in two for Detekt: same meaning word for word, four conditions in one
        // if went over the complexity limit. The split changes nothing about behaviour.
        val lastOneInside = doc.status == CallDoc.ACCEPTED && uid.isNotBlank() && nobodyElseInside(doc)
        if (lastOneInside && !endedAlone) {
            // آخر واحد في المكالمة: القفل بيتبعت مرة واحدة، ولو مابوصلش بيتعاد ويتحفظ معلّم إن قفله
            // ناقص، زي أي قفل تاني في المكالمة. النداء الفاضي قبل كده كان بيضيّع الفشل، والمستند
            // يفضل مفتوح من غير حد جواه ويحجز صاحبه ساعتين.
            // The last one in the call: the end is sent once, and when it does not land it is retried
            // and kept marked as an end that did not arrive, like any other end in the call. The empty
            // callback before this lost the failure, and the document stayed open with nobody inside
            // and held its owner for two hours.
            endedAlone = true
            endCall()
        }
        when (doc.status) {
            CallDoc.ACCEPTED -> {
                if (!accepted) {
                    ringer.stop()
                    accepted = true
                    if (acceptedAt == 0L) acceptedAt = SystemClock.elapsedRealtime()
                    handler.removeCallbacks(ringTimeout)
                }
                listener?.onCallAccepted()
            }
            CallDoc.DECLINED -> {
                declinedBy = doc.calleeName
                ringer.stop()
                val screen = listener
                if (screen == null) {
                    // مفيش شاشة: الشاشة اتخبّت والمكالمة اتقفلت من الطرف التاني، فالمكالمة بتتوقف
                    // هنا بدل ما تفضل شغالة من غير حد يشوفها.
                    // No screen: the screen was hidden and the other side declined, so the call stops
                    // here instead of running with nobody watching it.
                    stop(false)
                } else if (outgoing) {
                    // اللي رفض شاشته بتقول إنه رفض أصلًا؛ اللي بيتقاله هو المتصل.
                    // Whoever declined already sees it on their screen; the one who is told is the caller.
                    screen.onCallDeclined(doc.calleeName)
                }
            }
            CallDoc.ENDED -> {
                ringer.stop()
                val screen = listener
                if (screen == null) {
                    // الشاشة اتخبّت والطرف التاني قفل: المكالمة بتتوقف من غير ما حد يقفلها تاني.
                    // The screen was hidden and the other side ended it: the call stops without
                    // anybody ending it again.
                    stop(false)
                } else {
                    screen.onCallEnded()
                }
            }
        }
    }

    /** رنة المتصل أو المستقبل. / The caller's or the callee's ring. */
    fun ring() {
        if (stopped) return
        if (outgoing) ringer.ringback() else ringer.ring()
    }

    /** بيسكت الرنة. / Stops the ring. */
    fun stopRinging() {
        ringer.stop()
    }

    /**
     * بيوقف كل حاجة. [writeEnd] بيقفل المكالمة في المستند كمان، وبيتنده لما المكالمة تموت من غير ما
     * حد يقفلها، عشان الطرف التاني مايفضلش في مكالمة معلّقة.
     *
     * Stops everything. [writeEnd] also ends the call in the document, and is used when the call dies
     * without anybody closing it, so the other side is not left inside a call that is over.
     */
    fun stop(writeEnd: Boolean, markLeft: Boolean = true) {
        if (stopped) return
        stopped = true
        handler.removeCallbacks(watchdog)
        handler.removeCallbacks(ringTimeout)
        ringer.stop()
        guard?.stop()
        guard = null
        try {
            watch?.remove()
        } catch (e: Throwable) {
            // شيل مستمع المستند: اللي اتشال قبل كده مالوش نداء تاني.
            // Removing the document listener: one already removed has nothing left to remove.
        }
        watch = null
        handler.removeCallbacks(heartbeat)
        for (peer in ArrayList(legs.keys)) closeLeg(peer)
        router = null
        failedPeers.clear()
        if (writeEnd && uid.isNotBlank()) {
            val doc = lastDoc
            val live = doc == null || doc.status == CallDoc.RINGING || doc.status == CallDoc.ACCEPTED
            if (live) {
                // القفل بيتكتب، والنسيان بيحصل لما الكتابة توصل بس.
                // The end is written, and the record is dropped only once the write lands.
                endCall()
            } else {
                CallLog.forget(app)
            }
        } else if (markLeft && uid.isNotBlank()) {
            // خرج من غير ما يقفل المكالمة على الباقيين: حقل العضو بيقول إنه خرج، والباقي بيكمل.
            // Left without ending the call for the others: the member field says so, and the rest carry on.
            val doc = lastDoc
            val live = doc == null || doc.status == CallDoc.RINGING || doc.status == CallDoc.ACCEPTED
            if (live) CallDocs.mark(callId, uid, CallMember.LEFT) { }
            CallLog.forget(app)
        } else {
            CallLog.forget(app)
        }
        CallService.endRequest = null
        CallService.stop(app)
        if (CallRuntime.current === this) CallRuntime.current = null
    }

    /**
     * بيكتب نهاية المكالمة، ولو الكتابة فشلت بيعيدها تلات مرات. بعد آخر محاولة المكالمة بتفضل محفوظة
     * على الجهاز ومعلّمة إن قفلها مابوصلش، فأول فتحة بعدها بتقفلها. من غير ده، مستند بيقفل من غير
     * ما يكتب ended بيسيب صاحبه محجوز في مكالمة لمدة ساعتين (expiresAt) ومايقدرش يتصل بحد.
     *
     * Writes the call's end, and retries a failed write three times. After the last try the call
     * stays remembered on the device, marked as an end that did not land, so the next start closes
     * it. Without this, a document closed without writing ended leaves its owner stuck in a call for
     * two hours (expiresAt) and unable to call anybody.
     */
    private fun endCall() {
        CallDocs.end(callId, uid) { result ->
            if (result.isSuccess) {
                CallLog.forget(app)
            } else {
                CallLog.keepPendingEnd(app)
                if (endTries < END_TRIES) {
                    endTries++
                    handler.postDelayed({ endCall() }, END_RETRY_MS * endTries)
                }
            }
        }
    }

    // ---- الlegs / the legs ----

    /**
     * بيفتح leg لواحد تاني في المكالمة: محركه هو، ومستنده هو، وسماعه هو. اللي معرّفه أصغر هو اللي
     * بيعمل العرض، عشان الاتنين ما يعملوش عرض في نفس الوقت.
     *
     * Opens a leg to somebody else in the call: their own engine, their own document, their own
     * listener. The smaller id makes the offer, so the two never offer at once.
     */
    private fun openLeg(peer: String) {
        // من غير معرّف حساب مفيش كتابة في الleg، بس الصوت بيتفتح عشان الشاشة ما تفضلش مستنية من غير
        // سبب. في التطبيق الحقيقي الحساب موجود دايمًا قبل أي مكالمة.
        // With no account id there is no writing into the leg, but the voice still opens so the screen
        // is not left waiting for no reason. In the real app the account is always there first.
        if (stopped || peer.isBlank() || peer == uid) return
        if (legs.containsKey(peer)) return
        val shared = router ?: AudioRouter(app).also { router = it }
        val engine: VoiceEngine = try {
            voiceFactory?.invoke() ?: WebRtcVoice(app)
        } catch (e: Throwable) {
            fail("voice_init")
            return
        }
        val doc = lastDoc
        val legacy = doc == null || doc.participants.size <= 2
        val built = CallVoice(
            callId = callId,
            peerUid = peer,
            uid = uid,
            asCaller = uid < peer,
            engine = engine,
            router = shared,
            callback = object : CallVoice.Callback {
                override fun connected() = onLegConnected(peer)
                override fun weak() = onLegWeak()
                override fun failed(code: String) = onLegFailed(peer, code)
                override fun negotiating() = onNegotiating()
            },
            legacy = legacy
        )
        legs[peer] = built
        legWatches[peer] = CallDocs.watchLeg(callId, built.pairId) { leg ->
            if (leg != null) com.maat.legal.util.AppExecutors.main { built.onLeg(leg) }
        }
        // محرك الصوت اللي مابيبدأش كان بيرمي من جوه start، والرمية دي بتطلع من startCall على الخيط
        // الرئيسي فالتطبيق بيقع أول ما المكالمة تبدأ. دلوقتي بيتعامل كإن الleg وقعت: الكلام بيتقال
        // وطريق الرجوع بيتعرض، والمكالمة بتفضل شغالة لو فيه حد تاني معايا.
        // A voice engine that cannot start used to throw from inside start, and that throw left
        // startCall on the main thread and crashed the app the moment the call began. It now counts as
        // a dropped leg: the words are said and the way back is offered, and the call stays up when
        // somebody else is still with me.
        try {
            built.start(relay)
        } catch (e: Throwable) {
            onLegFailed(peer, "voice_start")
            return
        }
        // الساق الجديدة بتبدأ مفتوحة: لو المايك كان مكتوم قبل ما الساق تقع، الكتم بيترجع عليها.
        // من غير كده الواجهة لسه بتقول مكتوم والمايك شغال، واللي بيتكلم فاكر إنه مسكوت.
        // A new leg starts unmuted: when the microphone was muted before the leg dropped, the mute is
        // applied to it again. Without that the screen still says muted while the microphone is live,
        // and whoever is talking thinks they are silenced.
        if (mutedState) {
            try {
                built.setMuted(true)
            } catch (e: Throwable) {
                // إرجاع الكتم على الساق الجديدة: لو فشل، الكتم بيتطبق مع أول تحديث.
                // Re-applying the mute to a new leg: if it fails, the mute lands on the next update.
            }
        }
        doc?.let { built.onDoc(it) }
    }

    /** بيقفل leg واحد: محركه وسماعه، من غير ما يمس الباقيين. / Closes one leg: its engine and listener, touching no other. */
    private fun closeLeg(peer: String) {
        val leg = legs.remove(peer) ?: return
        try {
            legWatches.remove(peer)?.remove()
        } catch (e: Throwable) {
            // شيل مستمع leg: اللي اتشال قبل كده مالوش نداء تاني.
            // Removing a leg's listener: one already removed has nothing left to remove.
        }
        try {
            leg.stop()
        } catch (e: Throwable) {
            // قفل leg واحد: عطل في leg مايوقفش باقي المكالمة.
            // Closing one leg: a failure there does not stop the rest of the call.
        }
    }

    /**
     * بيطابق الlegs مع المستند: كل واحد لسه في المكالمة له leg، وكل واحد خرج leg بتاعه بيتقفل.
     * اللي لسه بيترن عليه ليه leg كمان، عشان عرضه يبقى جاهز أول ما يرد.
     *
     * Matches the legs to the document: everyone still in the call has a leg, and everyone who left
     * has theirs closed. Somebody still being rung has a leg too, so their offer is ready the moment
     * they answer.
     */
    private fun syncLegs(doc: CallDoc) {
        if (stopped || uid.isBlank()) return
        val wanted = LinkedHashSet<String>()
        for (member in doc.participants) {
            if (member == uid) continue
            if (doc.stateOf(member) == CallMember.LEFT) continue
            wanted.add(member)
        }
        // مستند من نسخة قديمة من غير قايمة أعضاء: الطرف التاني اللي إحنا عارفينه هو المكالمة كلها،
        // والleg بتاعه ما يتقفلش عشان قايمة فاضية.
        // A document from an old build with no participant list: the other side we already know is the
        // whole call, and their leg is not closed over an empty list.
        if (wanted.isEmpty() && peerUid.isNotBlank() && doc.participants.isEmpty()) wanted.add(peerUid)
        for (peer in wanted) openLeg(peer)
        for (peer in ArrayList(legs.keys)) {
            if (!wanted.contains(peer)) closeLeg(peer)
        }
    }

    /** نبضة كل ٢٥ ثانية، واللي ما نبضش ٩٠ ثانية بيتعامل كإنه خرج. / A beat every 25 seconds; silent for 90 means gone. */
    private val heartbeat = object : Runnable {
        override fun run() {
            if (stopped) return
            // النبضة هي اللي بتقول للطرف التاني إني لسه موجود. لو ساقي الوحيدة وقعت مفيش صوت أصلًا،
            // ولو فضلت بنبض الطرف التاني بيحسبني موجود على طول ويفضل معلّق من غير صوت ومن غير سطر
            // ومن غير زرار. فبنبطّل النبض لحد ما الرجوع ينجح، والطرف التاني بعدها بيعدّي ٩٠ ثانية
            // ويقفل عنده ويقول إن اللي كان معاه خرج.
            //
            // The heartbeat is what tells the other side I am still here. When my only leg is down
            // there is no audio at all, and beating on would have the other side count me present the
            // whole time and sit there with no sound, no line and no button. So the beat stops until
            // the rejoin works, and the other side then counts ninety seconds and ends its side,
            // saying whoever was with them left.
            val noWorkingLeg = legs.isEmpty() && failedPeers.isNotEmpty()
            if (uid.isNotBlank() && !noWorkingLeg) CallDocs.mark(callId, uid, CallMember.JOINED) { }
            val doc = lastDoc
            if (doc != null) {
                val now = System.currentTimeMillis()
                for (member in doc.participants) {
                    if (member == uid) continue
                    if (doc.stateOf(member) != CallMember.JOINED) continue
                    val lastSeen = doc.members[member]?.lastSeen ?: 0L
                    // وقت النبضة بييجي من السيرفر، والجهاز اللي بيحسب هنا ساعته. الفرق بين الساعتين
                    // بسيط، والحد ٩٠ ثانية أوسع من أي فرق معقول.
                    // The heartbeat time comes from the server and this device uses its own clock. The
                    // gap between two clocks is small, and 90 seconds is wider than any sane gap.
                    if (lastSeen > 0L && now - lastSeen > DEAD_MS) {
                        closeLeg(member)
                        failedPeers.remove(member)
                        listener?.onPeerLeft(doc.nameOf(member), leftAlone(doc, member))
                    }
                }
            }
            handler.postDelayed(this, HEARTBEAT_MS)
        }
    }

    /**
     * مفيش حد تاني غيري في المكالمة؟ / Is there nobody but me left in the call?
     */
    private fun nobodyElseInside(doc: CallDoc): Boolean {
        var others = 0
        for (member in doc.participants) {
            if (member == uid) continue
            others++
            val state = doc.stateOf(member)
            if (state == CallMember.JOINED || state == CallMember.RINGING) return false
        }
        return others > 0
    }

    /**
     * اللي خرج ده كان آخر واحد معايا؟ / Was the one who left the last person here with me?
     */
    private fun leftAlone(doc: CallDoc, member: String): Boolean {
        var others = 0
        for (other in doc.participants) {
            if (other == uid || other == member) continue
            others++
            val state = doc.stateOf(other)
            if (state == CallMember.JOINED || state == CallMember.RINGING) return false
        }
        return others == 0
    }

    private fun onLegConnected(peer: String) {
        if (stopped) return
        handler.removeCallbacks(watchdog)
        failedPeers.remove(peer)
        listener?.onCanRejoin(failedPeers.isNotEmpty())
        if (!connected) {
            connected = true
            if (acceptedAt == 0L) acceptedAt = SystemClock.elapsedRealtime()
            ringer.stop()
        }
        listener?.onVoiceConnected()
    }

    private fun onLegWeak() {
        if (!stopped) listener?.onVoiceWeak()
    }

    /**
     * leg وقع: بيتقفل ويتشال، والطرف التاني لو لسه في المكالمة بيتقال اسمه ويتعرض زرار الرجوع. مش
     * بنحاول لوحدنا: مفيش إعادة اتصال تلقائية في النسخة دي.
     *
     * A leg dropped: it is closed and removed, and if the other side is still in the call their name is
     * said and the way back is offered. Nothing retries on its own: there is no auto-reconnect here.
     */
    private fun onLegFailed(peer: String, code: String) {
        if (stopped) return
        reportFailure(code)
        closeLeg(peer)
        val doc = lastDoc
        val stillThere = doc == null || (doc.isMember(peer) && doc.stateOf(peer) != CallMember.LEFT)
        // لسه فيه حاجة تمسك المكالمة: شاشة تشوف الزرار، أو leg تانية شغالة. ساعتها اللي وقع بيتقال
        // وطريق الرجوع بيتعرض، والمكالمة مابتتقفلش.
        // Something still holds the call: a screen to see the button, or another leg that works. Then
        // the drop is said and the way back is offered, and the call is not ended.
        val held = stillThere && (listener != null || legs.isNotEmpty())
        if (held) {
            failedPeers.add(peer)
            listener?.onPeerFailed(doc?.nameOf(peer).orEmpty())
            listener?.onCanRejoin(true)
            return
        }
        val screen = listener
        if (screen == null) {
            // مفيش شاشة والشاشة اتخبّت: المكالمة بتتقفل في المستند وبتتوقف، زي الأول بالحرف.
            // No screen because it was hidden: the call is ended in the document and stopped, exactly
            // as before.
            stop(true)
        } else {
            screen.onVoiceFailed(code)
        }
    }

    /**
     * leg استلمت وصف الطرف التاني: التفاوض بدأ، ومن هنا بس بيعدّ مؤقت الصوت.
     * A leg received the other side's description: the negotiation started, and only from here does
     * the audio timer count.
     */
    private fun onNegotiating() {
        if (stopped) return
        armWatchdog()
    }

    // ---- جوه / inside ----

    /**
     * الصوت مات. لو فيه شاشة بتتكلم، ولو مفيش، المكالمة بتتقفل في المستند وبتتوقف، عشان مايفضلش
     * حد في مكالمة ميتة.
     *
     * The audio died. With a screen the screen speaks; without one the call is ended in the document
     * and stopped, so nobody is left inside a dead call.
     */
    private fun fail(code: String) {
        if (stopped) return
        reportFailure(code)
        val screen = listener
        if (screen != null) {
            screen.onVoiceFailed(code)
        } else {
            stop(true)
        }
    }

    /**
     * وقت الرنين خلص والمكالمة لسه بترن: بتتقفل في المستند، والشاشة بتقول إنها قفلت.
     * The ring time is over and the call is still ringing: it is ended in the document, and the
     * screen says it ended.
     */
    private fun timeUp() {
        if (stopped || accepted) return
        val screen = listener
        stop(true)
        screen?.onCallEnded()
    }

    private fun armWatchdog() {
        handler.removeCallbacks(watchdog)
        handler.postDelayed(watchdog, AUDIO_TIMEOUT_MS)
    }

    /**
     * فشل المكالمة بيتكتب في سجل الأخطاء: رقم المكالمة، وكود السبب، والدور، والوقت اللي فات من القبول.
     * أربع قيم بس — مفيش صوت ولا كلام ولا اسم ولا إيميل، عشان السجل ما يحملش حاجة من المكالمة نفسها.
     *
     * A call failure goes into the error log: the call id, the reason code, the role and the time since
     * accepting. Four values only - no audio, no speech, no name, no email, so the log carries nothing
     * from the call itself.
     */
    private fun reportFailure(code: String) {
        val since = if (acceptedAt == 0L) 0L else SystemClock.elapsedRealtime() - acceptedAt
        val line = "call=" + callId + " code=" + code + " role=" +
            (if (outgoing) "caller" else "callee") + " ms=" + since
        val sink = failureSink
        if (sink != null) {
            sink(line)
            return
        }
        try {
            ErrorLog.upload(app, "call", line) { }
        } catch (e: Throwable) {
            // سجل الأخطاء نفسه مابيوقعش المكالمة. / The error log itself never brings the call down.
        }
    }

    private fun armRingTimeout() {
        handler.removeCallbacks(ringTimeout)
        if (!accepted) handler.postDelayed(ringTimeout, RING_TIMEOUT_MS)
    }

    private fun startWatching() {
        try {
            watch?.remove()
        } catch (e: Throwable) {
            // شيل مستمع المستند قبل متابعة جديدة: اللي اتشال قبل كده مالوش نداء تاني.
            // Removing the old document listener before watching again: nothing left to remove.
        }
        watch = CallDocs.watch(callId) { doc ->
            if (doc != null) {
                com.maat.legal.util.AppExecutors.main { onDoc(doc) }
            }
        }
    }

    companion object {
        /** المكالمة الشغالة، أو null. واحدة بس في المرة. / The live call, or null. One at a time. */
        @Volatile
        var current: CallRuntime? = null
            private set

        /** الاختبار بيحط محرك بديل هنا بدل WebRTC. / Tests put a stand-in engine here instead of WebRTC. */
        @Volatile
        var voiceFactory: (() -> VoiceEngine)? = null

        /**
         * تقرير فشل المكالمة بيروح هنا: في التطبيق لسجل الأخطاء، وفي التست بيتسجّل مكانه.
         * A call failure report goes here: to the error log in the app, and to a record in tests.
         */
        @Volatile
        var failureSink: ((String) -> Unit)? = null

        /**
         * أقصى وقت بين ما الleg تستلم وصف الطرف التاني وبين ما الصوت يوصل. مش من لحظة القبول: العرض
         * ممكن يتأخر على تليفون بطيء، والمكالمة كانت بتتقفل قبل ما يبدأ التفاوض أصلًا. تلاتين ثانية
         * بتسيب مساحة لتبادل العرض والرد والمرشحين على شبكة موبايل بطيئة، وبعدها في حاجة غلط فعلًا.
         *
         * The longest wait between a leg receiving the other side's description and the audio arriving.
         * Not from the moment of accepting: the offer can be late on a slow phone, and the call used to
         * be ended before the negotiation had even started. Thirty seconds leaves room for the offer,
         * the answer and the candidates to cross a slow mobile network, and after that something is
         * really wrong.
         */
        private const val AUDIO_TIMEOUT_MS = 30_000L

        /**
         * أقصى وقت للرنين. الـWorker بيسيب المكالمة الجاية ٩٠ ثانية قبل ما تعتبر خلصت، وخمسة زيادة
         * عشان الـWorker يكون هو اللي أنهى المكالمة لو كان شغال.
         *
         * The longest ring. The Worker leaves an incoming call ninety seconds before it counts as
         * over; five more so the Worker is the one that ends it when it is running.
         */
        private const val RING_TIMEOUT_MS = 95_000L

        /** بتبدأ مكالمة جديدة. / Begins a new call. */
        fun begin(
            context: Context,
            callId: String,
            outgoing: Boolean,
            peerName: String,
            peerUid: String = ""
        ): CallRuntime {
            current?.stop(true)
            val created = CallRuntime(context.applicationContext, callId, outgoing, peerName, peerUid.trim())
            current = created
            created.startWatching()
            created.armRingTimeout()
            // المكالمة بتتحفظ بره العملية: لو التطبيق اتقفل بالعافية، أول فتحة بعدها بتقفلها.
            // The call is remembered outside the process: if the app is killed outright, the next
            // start ends it.
            CallLog.remember(context, callId, outgoing, peerName)
            return created
        }

        /**
         * مكالمة سابها التطبيق لما اتقفل بالعافية: بتتقفل في المستند أول ما التطبيق يفتح، فالطرفين
         * مايفضلوش معلّقين في مكالمة خلصت. النداء ده مابيلمسش مكالمة شغالة في العملية دي، ولا مكالمة
         * لسه جديدة (أقل من دقيقتين)، عشان مكالمة جاية بترن ما تتقفلش وهي لسه بترن.
         *
         * A call the app left behind when it was killed outright: it is ended in the document the
         * first time the app opens, so neither side is left stuck inside a call that is over. This
         * touches neither a call running in this process nor a fresh one (under two minutes), so an
         * incoming call that is still ringing is never ended.
         */
        fun settleStale(context: Context) {
            if (current != null) return
            val last = CallLog.last(context) ?: return
            // المكالمة اللي قفلها مابوصلش بتتقفل على طول، ومش مستنية دقيقتين: هي أصلًا كانت مكالمة
            // شغالة وخلصت، والقفل اللي اتجرّب مابوصلش.
            // A call whose end did not land is closed at once, not after two minutes: it was a live
            // call that finished, and the end that was tried never arrived.
            if (!last.pendingEnd && System.currentTimeMillis() - last.at < STALE_AFTER_MS) return
            val uid = signedUid()
            if (uid.isBlank()) return
            CallDocs.read(last.callId) { doc ->
                val live = doc != null && (doc.status == CallDoc.RINGING || doc.status == CallDoc.ACCEPTED) &&
                    (doc.callerUid == uid || doc.calleeUid == uid)
                if (!live) {
                    CallLog.forget(context)
                } else {
                    CallLog.keepPendingEnd(context)
                    CallDocs.end(last.callId, uid) { result ->
                        if (result.isSuccess) CallLog.forget(context)
                    }
                }
            }
        }

        /** نبضة العضو كل ٢٥ ثانية. / A member's heartbeat every 25 seconds. */
        private const val HEARTBEAT_MS = 25_000L

        /** عضو ما نبضش المدة دي معناه خرج. / A member silent this long has left. */
        private const val DEAD_MS = 90_000L

        /** أقل عمر لمكالمة تتحسب سايبة. / The youngest age for a call to count as left behind. */
        private const val STALE_AFTER_MS = 2L * 60L * 1000L

        /** محاولات كتابة القفل قبل ما نسيبها لأول فتحة بعدها. / End-write tries before the next start takes over. */
        private const val END_TRIES = 3

        /** بين المحاولة واللي بعدها، وبيتضاعف مع كل محاولة. / Between one try and the next, growing each time. */
        private const val END_RETRY_MS = 4_000L

        /** الحساب اللي بيكتب في المستند، أو فراغ لو مفيش. / The account that writes, or blank. */
        private fun signedUid(): String = try {
            com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
        } catch (e: Throwable) {
            ""
        }

        /** للاختبارات: بتقفل أي مكالمة سايبة من تست قبلها. / For tests: closes any call left over from an earlier test. */
        fun reset() {
            current?.stop(false)
            current = null
            voiceFactory = null
            failureSink = null
        }
    }
}
