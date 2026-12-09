package com.maat.legal.calls

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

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
    val peerName: String
) : CallVoice.Callback {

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

    private var voice: CallVoice? = null
    private var watch: com.google.firebase.firestore.ListenerRegistration? = null
    private var lastDoc: CallDoc? = null
    private var mutedState = false
    private var speakerState = false
    private var stopped = false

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
        if (stopped || voice != null) return
        val engine: VoiceEngine = try {
            voiceFactory?.invoke() ?: WebRtcVoice(app)
        } catch (e: Throwable) {
            fail("voice_init")
            return
        }
        val built = CallVoice(callId, uid, outgoing, engine, AudioRouter(app), this)
        voice = built
        built.start(relay)
        lastDoc?.let { built.onDoc(it) }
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

    /** المكالمة قبلت: مؤقت انتظار الصوت بيبدأ من هنا. / The call was accepted: the audio watchdog starts here. */
    fun markAccepted() {
        if (acceptedAt == 0L) acceptedAt = SystemClock.elapsedRealtime()
        accepted = true
        handler.removeCallbacks(ringTimeout)
        armWatchdog()
    }

    /** كتم المايك أو فكّه، وبيرجع الحالة الجديدة. / Mutes or unmutes; returns the new state. */
    fun setMuted(value: Boolean): Boolean {
        mutedState = value
        try {
            voice?.setMuted(value)
        } catch (e: Throwable) {
        }
        return mutedState
    }

    /** السماعة الخارجية، وبيرجع الحالة الجديدة. / The loudspeaker; returns the new state. */
    fun setSpeaker(on: Boolean): Boolean {
        val applied = try {
            voice?.setSpeaker(on) ?: false
        } catch (e: Throwable) {
            false
        }
        speakerState = applied
        return applied
    }

    /** آخر حالة وصلت من المستند. / The last document state that arrived. */
    fun onDoc(doc: CallDoc) {
        if (stopped) return
        lastDoc = doc
        try {
            voice?.onDoc(doc)
        } catch (e: Throwable) {
        }
        when (doc.status) {
            CallDoc.ACCEPTED -> {
                if (!accepted) {
                    ringer.stop()
                    accepted = true
                    if (acceptedAt == 0L) acceptedAt = SystemClock.elapsedRealtime()
                    handler.removeCallbacks(ringTimeout)
                    armWatchdog()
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
    fun stop(writeEnd: Boolean) {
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
        }
        watch = null
        try {
            voice?.stop()
        } catch (e: Throwable) {
        }
        voice = null
        if (writeEnd && uid.isNotBlank()) {
            val doc = lastDoc
            val live = doc == null || doc.status == CallDoc.RINGING || doc.status == CallDoc.ACCEPTED
            if (live) {
                CallDocs.end(callId, uid) { }
            }
        }
        CallService.endRequest = null
        CallService.stop(app)
        // المكالمة خلصت أو اتقفلت: مفيش حاجة معلّقة تتحسب بعد كده.
        // The call is over or ended: nothing is left pending to settle later.
        CallLog.forget(app)
        if (CallRuntime.current === this) CallRuntime.current = null
    }

    // ---- من المحرك / from the engine ----

    override fun connected() {
        if (stopped) return
        handler.removeCallbacks(watchdog)
        connected = true
        if (acceptedAt == 0L) acceptedAt = SystemClock.elapsedRealtime()
        ringer.stop()
        listener?.onVoiceConnected()
    }

    override fun weak() {
        if (!stopped) listener?.onVoiceWeak()
    }

    override fun failed(code: String) = fail(code)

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

    private fun armRingTimeout() {
        handler.removeCallbacks(ringTimeout)
        if (!accepted) handler.postDelayed(ringTimeout, RING_TIMEOUT_MS)
    }

    private fun startWatching() {
        try {
            watch?.remove()
        } catch (e: Throwable) {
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
         * أقصى وقت بين قبول المكالمة ووصول الصوت. / The longest wait between accepting and the audio arriving.
         */
        private const val AUDIO_TIMEOUT_MS = 12_000L

        /**
         * أقصى وقت للرنين. الـWorker بيسيب المكالمة الجاية ٩٠ ثانية قبل ما تعتبر خلصت، وخمسة زيادة
         * عشان الـWorker يكون هو اللي أنهى المكالمة لو كان شغال.
         *
         * The longest ring. The Worker leaves an incoming call ninety seconds before it counts as
         * over; five more so the Worker is the one that ends it when it is running.
         */
        private const val RING_TIMEOUT_MS = 95_000L

        /** بتبدأ مكالمة جديدة. / Begins a new call. */
        fun begin(context: Context, callId: String, outgoing: Boolean, peerName: String): CallRuntime {
            current?.stop(true)
            val created = CallRuntime(context.applicationContext, callId, outgoing, peerName)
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
            if (System.currentTimeMillis() - last.at < STALE_AFTER_MS) return
            val uid = signedUid()
            if (uid.isBlank()) return
            CallDocs.read(last.callId) { doc ->
                if (doc != null && (doc.status == CallDoc.RINGING || doc.status == CallDoc.ACCEPTED)
                    && (doc.callerUid == uid || doc.calleeUid == uid)
                ) {
                    CallDocs.end(last.callId, uid) { }
                }
                CallLog.forget(context)
            }
        }

        /** أقل عمر لمكالمة تتحسب سايبة. / The youngest age for a call to count as left behind. */
        private const val STALE_AFTER_MS = 2L * 60L * 1000L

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
        }
    }
}
