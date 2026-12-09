package com.maat.legal.calls

import com.maat.legal.util.AppExecutors

/**
 * صوت المكالمة من أولها لآخرها: بيربط محرك الصوت بمستند المكالمة. المتصل بيكتب عرضه ومرشحيه،
 * والمستقبل بيكتب رده ومرشحيه، وكل طرف بيقرا من المستند اللي التاني كتبه ويدّيه للمحرك. وهو
 * اللي بيمسك وضع الصوت ([AudioRouter]) وبيرجّعه أول ما المكالمة تخلص أو تفشل.
 *
 * Call voice from start to end: it ties the voice engine to the call document. The caller writes its
 * offer and its candidates, the callee its answer and its candidates, and each side reads what the
 * other wrote and hands it to the engine. It also holds the audio mode ([AudioRouter]) and puts it
 * back the moment the call ends or fails.
 *
 * مفيش حاجة هنا بتتسجل على القرص ولا بتشتغل بعد [stop]. كل النداءات على الخيط الرئيسي.
 * Nothing here is recorded to disk and nothing runs after [stop]. Every call is on the main thread.
 */
class CallVoice(
    private val callId: String,
    private val uid: String,
    private val asCaller: Boolean,
    private val engine: VoiceEngine,
    private val router: AudioRouter,
    private val callback: Callback
) : VoiceEngine.Listener {

    /** اللي الشاشة بتسمعه من الصوت. / What the screen hears from the voice. */
    interface Callback {
        fun connected()
        fun weak()
        fun failed(code: String)
    }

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

    var micMuted: Boolean = false
        private set

    /** السماعة الخارجية شغالة؟ / Is the loudspeaker on? */
    val speakerOn: Boolean get() = router.speakerOn

    /** يبدأ الصوت بخادم الترحيل. بيتنده مرة واحدة. / Starts the voice with the relay server. Once only. */
    fun start(turn: TurnConfig?) {
        if (started || stopped) return
        started = true
        router.begin()
        engine.start(turn, asCaller, this)
    }

    /** المستند اتغيّر: اللي وصل من الطرف التاني بيتسلّم للمحرك. / The document changed: the other side's part goes to the engine. */
    fun onDoc(doc: CallDoc) {
        if (stopped || !started) return
        val sdp = if (asCaller) doc.answer else doc.offer
        if (!remoteSdpApplied && sdp.isNotBlank()) {
            remoteSdpApplied = true
            if (asCaller) engine.onRemoteAnswer(sdp) else engine.onRemoteOffer(sdp)
        }
        val theirs = if (asCaller) doc.calleeCandidates else doc.callerCandidates
        while (remoteSeen < theirs.size) {
            val candidate = SignalCandidate.decode(theirs[remoteSeen])
            remoteSeen++
            if (candidate != null) engine.addRemoteCandidate(candidate)
        }
    }

    /** كتم المايك أو فكّه. / Mutes or unmutes the microphone. */
    fun setMuted(value: Boolean) {
        micMuted = value
        if (!stopped) engine.setMuted(value)
    }

    /** السماعة الخارجية. بيرجّع الحالة الجديدة. / The loudspeaker; returns the new state. */
    fun setSpeaker(on: Boolean): Boolean = router.setSpeaker(on)

    /** يقفل الصوت ويرجّع وضع الصوت الطبيعي. آمن يتنده أكتر من مرة. / Closes the voice and restores the audio mode. Safe twice. */
    fun stop() {
        if (stopped) return
        stopped = true
        try {
            engine.stop()
        } catch (e: Throwable) {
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
        CallDocs.sendOffer(callId, uid, sdp) { result -> afterBase(result, "offer_failed") }
    }

    override fun onLocalAnswer(sdp: String) {
        if (stopped) return
        if (sdp.length > SignalCandidate.MAX_SDP) {
            fail("sdp_big")
            return
        }
        CallDocs.sendAnswer(callId, uid, sdp) { result -> afterBase(result, "answer_failed") }
    }

    override fun onLocalCandidate(candidate: SignalCandidate) {
        if (stopped) return
        // الحد: القواعد بتقبل ١٢٨، والتطبيق بيقف عند ١٠٠. / The cap: the rules take 128, the app stops at 100.
        if (sentCount + queued.size >= SignalCandidate.MAX_SENT) return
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
        if (!gateOpen || inFlight || queued.isEmpty() || stopped) return
        val batch = ArrayList(queued)
        queued.clear()
        inFlight = true
        CallDocs.sendCandidates(callId, uid, asCaller, batch) { result ->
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
