package com.maat.legal.calls

import com.maat.legal.util.AppExecutors

/**
 * صوت الleg الواحد: بيربط محرك الصوت بمستند الزوج اللي بينه وبين واحد تاني. اللي معرّفه أصغر هو
 * اللي بيعمل العرض، والتاني بيرد، وكل واحد بيقرا اللي التاني كتبه في نفس المستند ويدّيه للمحرك.
 * والكتم واحد، والسماعة واحدة، والاتنين على [AudioRouter] المشترك بين كل الlegs.
 *
 * The voice of one leg: it ties the voice engine to the document of the pair it shares with one other
 * person. The smaller id makes the offer and the other answers, and each side reads what the other
 * wrote in that same document and hands it to the engine. Muting is one and the loudspeaker is one,
 * both on the [AudioRouter] the legs share.
 *
 * مفيش حاجة هنا بتتسجل على القرص ولا بتشتغل بعد [stop]. كل النداءات على الخيط الرئيسي.
 * Nothing here is recorded to disk and nothing runs after [stop]. Every call is on the main thread.
 */
class CallVoice(
    private val callId: String,
    private val peerUid: String,
    private val uid: String,
    private val asCaller: Boolean,
    private val engine: VoiceEngine,
    private val router: AudioRouter,
    private val callback: Callback,
    /**
     * مكالمة الاتنين بس: الصوت بيتكتب في الleg وفي حقول المستند القديمة كمان، عشان النسخة اللي على
     * تليفون واحد يبقى كلامها مفهوم للنسخة اللي على التليفون التاني لو لسه قديمة. بيتشال في آخر مرحلة.
     *
     * A two-person call only: the signal goes into the leg and into the old document fields as well, so
     * one phone on the new build still talks to one on the old build. Removed in the last stage.
     */
    private val legacy: Boolean = false
) : VoiceEngine.Listener {

    /** اللي الشاشة بتسمعه من الصوت. / What the screen hears from the voice. */
    interface Callback {
        fun connected()
        fun weak()
        fun failed(code: String)

        /**
         * وصف الطرف التاني وصل للمحرك: التفاوض بدأ، ومؤقت الصوت بيعدّ من هنا.
         * The other side's description reached the engine: the negotiation started, and the audio
         * timer counts from here.
         */
        fun negotiating() {}
    }

    /** مستند الزوج: المعرّفين مرتبين. / The pair's document: both ids sorted. */
    val pairId: String = CallDocs.legId(uid, peerUid)

    /** المعرّفين زي ما بيتكتبوا في الleg. / The two ids as the leg carries them. */
    private val uids: List<String> = listOf(uid, peerUid).sorted()

    private var stopped = false
    private var started = false

    /** بوابة المرشحين: بتتفتح بعد ما العرض (أو الرد) يتكتب، عشان المستند يبقى فيه الأساس الأول. */
    /** The candidate gate: opens once the offer (or answer) is written, so the document has its base first. */
    private var gateOpen = false
    private val queued = ArrayList<String>()
    private var inFlight = false
    private var sentCount = 0
    private var retries = 0

    private var remoteSdpApplied = false
    private var remoteSeen = 0

    /** الleg وصّل حاجة: المستند القديم ما بقاش مصدر، عشان ما نضيفش نفس المرشحين مرتين. */
    /** The leg delivered something: the old document is no longer a source, so nothing is added twice. */
    private var legSeen = false

    var micMuted: Boolean = false
        private set

    /** مفيش حساب، فمفيش كتابة: الصوت بس. / No account, so no writing: the voice alone. */
    private val canWrite: Boolean get() = uid.isNotBlank()

    /** السماعة الخارجية شغالة؟ / Is the loudspeaker on? */
    val speakerOn: Boolean get() = router.speakerOn

    /** يبدأ الصوت بخادم الترحيل. بيتنده مرة واحدة. / Starts the voice with the relay server. Once only. */
    fun start(turn: TurnConfig?) {
        if (started || stopped) return
        started = true
        router.begin()
        engine.start(turn, asCaller, this)
    }

    /**
     * الleg اتغيّر: اللي الطرف التاني كتبه بيتسلّم للمحرك. العرض أو الرد مرة واحدة، والمرشحين بالترتيب.
     *
     * The leg changed: what the other side wrote goes to the engine. The offer or the answer once, and
     * the candidates in order.
     */
    fun onLeg(leg: LegDoc) {
        if (stopped || !started) return
        val sdp = if (asCaller) leg.answer else leg.offer
        val theirs = leg.candidatesFrom(uid)
        if (sdp.isNotBlank() || theirs.isNotEmpty()) legSeen = true
        applySdp(sdp)
        applyCandidates(theirs)
    }

    /**
     * المستند القديم بيتقري لمكالمة الاتنين بس، ولما الleg يكون فاضي: النسخة القديمة بتكتب في المستند
     * ومش عارفة حاجة عن الlegs، والنسخة الجديدة بتقبل الاتنين.
     *
     * The old document is read for a two-person call only, and only while the leg is empty: the old
     * build writes into the document and knows nothing of legs, and the new build accepts both.
     */
    fun onDoc(doc: CallDoc) {
        if (stopped || !started || !legacy || legSeen) return
        applySdp(if (asCaller) doc.answer else doc.offer)
        applyCandidates(if (asCaller) doc.calleeCandidates else doc.callerCandidates)
    }

    /** كتم المايك أو فكّه. / Mutes or unmutes the microphone. */
    fun setMuted(value: Boolean) {
        micMuted = value
        if (!stopped) engine.setMuted(value)
    }

    /** السماعة الخارجية. بيرجّع الحالة الجديدة. / The loudspeaker; returns the new state. */
    fun setSpeaker(on: Boolean): Boolean = router.setSpeaker(on)

    /** يقفل الصوت ويرجّع وضع الصوت الطبيعي لما آخر leg يخرج. آمن يتنده أكتر من مرة. */
    /** Closes the voice and restores the audio mode when the last leg leaves. Safe to call twice. */
    fun stop() {
        if (stopped) return
        stopped = true
        try {
            engine.stop()
        } catch (e: Throwable) {
            // قفل محرك الصوت: لو كان مقفول خلاص مفيش حاجة تتقفل، والمكالمة بتقفل من فوقه.
            // Closing the voice engine: already closed means nothing left to close, and the call closes anyway.
        }
        router.release()
    }

    // ---- اللي بيجي من المحرك / What comes from the engine ----

    override fun onLocalOffer(sdp: String) {
        if (stopped) return
        if (sdp.length > SignalCandidate.MAX_SDP) {
            fail("sdp_big")
            return
        }
        if (!canWrite) {
            gateOpen = true
            flush()
            return
        }
        if (legacy) CallDocs.sendOffer(callId, uid, sdp) { }
        CallDocs.sendLegOffer(callId, pairId, uids, sdp) { result -> afterBase(result, "offer_failed") }
    }

    override fun onLocalAnswer(sdp: String) {
        if (stopped) return
        if (sdp.length > SignalCandidate.MAX_SDP) {
            fail("sdp_big")
            return
        }
        if (!canWrite) {
            gateOpen = true
            flush()
            return
        }
        if (legacy) CallDocs.sendAnswer(callId, uid, sdp) { }
        CallDocs.sendLegAnswer(callId, pairId, uids, sdp) { result -> afterBase(result, "answer_failed") }
    }

    override fun onLocalCandidate(candidate: SignalCandidate) {
        if (stopped) return
        // الحد: الاتنين في قايمة واحدة، ف٦٠ للطرف بيسيبوا ١٢٠ تحت حد القواعد (١٢٨).
        // The cap: both sides share one list, so 60 a side leaves 120 under the rules' 128.
        if (sentCount + queued.size >= SignalCandidate.MAX_LEG_SENT) return
        queued.add(candidate.encode())
        flush()
    }

    override fun onConnected() {
        if (!stopped) callback.connected()
    }

    override fun onDisconnected() {
        if (!stopped) callback.weak()
    }

    override fun onFailed(code: String) = fail(code)

    /** العرض أو الرد اتكتب: البوابة بتتفتح والمرشحين اللي مستنيين بيتبعتوا. */
    /** The offer or answer is written: the gate opens and the waiting candidates go. */
    private fun afterBase(result: Result<Unit>, code: String) {
        AppExecutors.main {
            if (stopped) return@main
            if (result.isFailure) {
                fail(code)
            } else {
                gateOpen = true
                flush()
            }
        }
    }

    /** بيبعت المرشحين المستنيين في كتابة واحدة، وكتابة واحدة بس في نفس الوقت. */
    /** Sends the waiting candidates in one write, and only one write at a time. */
    private fun flush() {
        if (!gateOpen || inFlight || queued.isEmpty() || stopped || !canWrite) return
        val batch = ArrayList(queued)
        queued.clear()
        inFlight = true
        if (legacy) CallDocs.sendCandidates(callId, uid, asCaller, batch) { }
        CallDocs.sendLegCandidates(callId, pairId, uids, uid, batch) { result ->
            AppExecutors.main {
                inFlight = false
                if (stopped) return@main
                if (result.isSuccess) {
                    sentCount += batch.size
                    retries = 0
                    flush()
                } else if (retries < MAX_RETRIES) {
                    // الكتابة فشلت: المرشحين بيرجعوا لأول الطابور ونحاول تاني، مش بنضيّعهم.
                    // The write failed: the candidates go back to the front of the queue and are tried again.
                    retries++
                    queued.addAll(0, batch)
                    flush()
                } else {
                    fail("candidates_failed")
                }
            }
        }
    }

    /** الرد البعيد بيتسلّم للمحرك مرة واحدة، ومؤقت الصوت بيبدأ من اللحظة دي. */
    /** The remote description goes to the engine once, and the audio timer starts at this moment. */
    private fun applySdp(sdp: String) {
        if (remoteSdpApplied || sdp.isBlank()) return
        remoteSdpApplied = true
        if (asCaller) engine.onRemoteAnswer(sdp) else engine.onRemoteOffer(sdp)
        callback.negotiating()
    }

    /** مرشحين الطرف التاني: كل واحد مرة واحدة وبالترتيب. / The other side's candidates, each once and in order. */
    private fun applyCandidates(theirs: List<String>) {
        while (remoteSeen < theirs.size) {
            val candidate = SignalCandidate.decode(theirs[remoteSeen])
            remoteSeen++
            if (candidate != null) engine.addRemoteCandidate(candidate)
        }
    }

    private fun fail(code: String) {
        if (stopped) return
        stop()
        callback.failed(code)
    }

    companion object {
        /** عدد المحاولات لكتابة مرشحين فشلت قبل ما نقول إن الصوت فشل. / Retries of a failed candidate write. */
        const val MAX_RETRIES = 2
    }
}
