package com.maat.legal.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.google.firebase.auth.FirebaseAuth
import com.maat.legal.R
import com.maat.legal.calls.AudioRouter
import com.maat.legal.calls.CallApi
import com.maat.legal.calls.CallDoc
import com.maat.legal.calls.CallDocs
import com.maat.legal.calls.CallFailure
import com.maat.legal.calls.CallInvite
import com.maat.legal.calls.CallNotifications
import com.maat.legal.calls.CallPush
import com.maat.legal.calls.CallRinger
import com.maat.legal.calls.CallService
import com.maat.legal.calls.CallState
import com.maat.legal.calls.CallTime
import com.maat.legal.calls.CallTransitions
import com.maat.legal.calls.CallVoice
import com.maat.legal.calls.MicGuard
import com.maat.legal.calls.TurnConfig
import com.maat.legal.calls.VoiceEngine
import com.maat.legal.calls.WebRtcVoice
import com.maat.legal.ui.compose.CallActions
import com.maat.legal.ui.compose.CallScreen
import com.maat.legal.ui.compose.CallUiState
import com.maat.legal.util.AppExecutors
import com.maat.legal.util.MicPermission

/**
 * شاشة المكالمة الجاية: مين بيتصل، وزرارين «رد» و«رفض»، وبعدين حالة المكالمة. بتفتح من الإشعار
 * (شاشة كاملة على شاشة القفل)، أو من زرار الرد/الرفض في الإشعار نفسه.
 *
 * الشاشة كلها بتتقري بقارئ الشاشة: العنوان، والاسم والدور، وحالة المكالمة بتتعلن لوحدها لما تتغير،
 * وكل زرار ليه وصف بيقول هو بيعمل إيه.
 *
 * The incoming call screen: who is calling, Answer and Decline, and then the call's state. It opens
 * from the notification (full screen on the lock screen) or from the notification's own buttons.
 *
 * The whole screen is read by the screen reader: the title, the name and the role, the state
 * announced on its own when it changes, and every button carrying a description of what it does.
 *
 * والشاشة بتكتب الرفض في مستند المكالمة، وبتسمع المستند طول ما هي مفتوحة: المتصل بيعرف إن الطرف
 * التاني رفض من غير ما يعمل حاجة، والمستقبل بيعرف إن المتصل قفل، والاتنين الشاشة بتقفل عندهم.
 *
 * The screen writes a decline into the call document and listens to it while it is open: the caller
 * learns the other side declined without doing anything, the callee learns the caller hung up, and
 * the screen closes for both.
 */
class CallActivity : BaseActivity() {

    internal lateinit var uiState: CallUiState
    internal lateinit var actions: CallActions

    /** المكالمة اللي الشاشة فتحت عشانها، أو null لو الـIntent مش ناقص. / The call this screen is about. */
    internal var invite: CallInvite? = null

    /** الشاشة دي للمتصل مش للمستقبل: بترن على حد، ومفيش زرار رد. / This screen is the caller's side. */
    internal var outgoing: Boolean = false

    /** الاختبار بيحط المعرّف هنا بدل حساب فايربيز. / Tests put the id here instead of a Firebase account. */
    @Volatile
    internal var uidOverride: String? = null

    /** السماع على المستند، بيتشال لما الشاشة تقفل. / The document listener, removed when the screen goes. */
    private var watch: com.google.firebase.firestore.ListenerRegistration? = null

    /**
     * الاختبار بيحط بديل هنا بدل الشبكة والتوكن، فالرد بيمشي في نفس الطريق من غيرهم.
     * Tests put a stand-in here instead of the network and the token, so answering takes the same path.
     */
    @Volatile
    internal var answerOverride: ((String) -> Result<Unit>)? = null

    /** صوت المكالمة، بيتبدي لما المكالمة تبقى جاهزة وبيتقفل أول ما تخلص. / The call's voice, from ready to over. */
    private var voice: CallVoice? = null

    /** آخر حالة وصلت من المستند، عشان الصوت اللي بيتبدي متأخر يلاقيها. / The last document state, for a voice that starts late. */
    private var lastDoc: CallDoc? = null

    /** اللي هيتعمل لما المستخدم يرد على نافذة المايك. / What happens once the microphone window is answered. */
    private var afterMic: (() -> Unit)? = null

    private val mainHandler = Handler(Looper.getMainLooper())

    /** المكالمة بدأت بس الصوت ماتوصّلش في الوقت: بتفشل بكود قصير. / Started but no audio in time: fails with a short code. */
    private val watchdog = Runnable { audioFailed("audio_timeout") }

    /** أصوات الرنين، والمتابعة إن النظام سكّت المايك. / The ringing sounds, and watching for a silenced mic. */
    private val ringer by lazy { CallRinger(this) }
    private var guard: MicGuard? = null

    /** بداية المكالمة بالساعة، والعدّاد اللي بيحدّث المدة كل ثانية. / When the call started, and the second counter. */
    private var acceptedAt = 0L
    private val ticker = Runnable { tick() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // شاشة القفل: الشاشة بتصحى وتفتح فوق القفل، لأن المكالمة محتاجة قرار دلوقتي.
        // Lock screen: the screen wakes and shows over the lock, because the call needs an answer now.
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        outgoing = intent?.getBooleanExtra(EXTRA_AS_CALLER, false) == true
        val screenTitle = getString(
            if (outgoing) R.string.call_outgoing_title else R.string.call_incoming_title
        )
        title = screenTitle
        uiState = CallUiState(
            title = screenTitle,
            callerLine = "",
            acceptLabel = getString(R.string.call_accept),
            acceptHint = getString(R.string.call_accept_hint),
            declineLabel = getString(R.string.call_decline),
            declineHint = getString(R.string.call_decline_hint),
            closeLabel = getString(R.string.call_close),
            closeHint = getString(R.string.call_close_hint),
            endLabel = getString(R.string.call_end),
            endHint = getString(R.string.call_end_hint),
            outgoing = outgoing,
            muteLabel = getString(R.string.call_mute),
            muteHint = getString(R.string.call_mute_hint),
            unmuteLabel = getString(R.string.call_unmute),
            unmuteHint = getString(R.string.call_unmute_hint),
            speakerOnLabel = getString(R.string.call_speaker_on),
            speakerOnHint = getString(R.string.call_speaker_on_hint),
            speakerOffLabel = getString(R.string.call_speaker_off),
            speakerOffHint = getString(R.string.call_speaker_off_hint)
        )
        actions = Actions()
        setScreenContent { CallScreen(uiState, actions) }
        CallNotifications.cancel(this)

        invite = if (outgoing) outgoingInvite(intent) else inviteFrom(intent)
        val call = invite
        if (call == null) {
            uiState.state = CallState.FAILED
            uiState.status = getString(R.string.call_status_failed)
        } else {
            // المتصل بيقرا اسم اللي بيرن عليه، والمستقبل بيقرا اسم اللي بيتصل بيه ودوره.
            // The caller reads the name of the person being rung, the callee reads who is calling.
            uiState.callerLine = if (outgoing) {
                getString(R.string.call_dialing, call.callerName.ifBlank { getString(R.string.call_someone) })
            } else {
                CallPush.line(this, call)
            }
            // المتصل شاشته سطر واحد: «جاري الاتصال بفلان» وزرار إنهاء. المستقبل بيسمع الحالة كمان.
            // The caller's screen is one line: "Calling X" and an end button. The callee hears the state too.
            uiState.status = if (outgoing) "" else getString(R.string.call_status_ringing)
            // الرنة: المتصل بيسمع نغمة انتظار، والمستقبل بيسمع رنة الموبايل.
            // The ring: the caller hears a ringback, the callee hears the phone's ringtone.
            if (outgoing) ringer.ringback() else ringer.ring()
        }
        startWatching()
        // المتصل بيجهّز الصوت من أول ما الشاشة تفتح، والمستقبل بيجهّزه لما يرد.
        // The caller prepares the voice as soon as the screen opens, the callee when it answers.
        if (outgoing && call != null) {
            val relay = TurnConfig.parse(intent?.getStringExtra(EXTRA_TURN))
            ensureMic { startVoice(relay) }
        }
        handleAction(intent?.action)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val previous = invite
        setIntent(intent)
        val arriving = if (intent.getBooleanExtra(EXTRA_AS_CALLER, false)) {
            outgoingInvite(intent)
        } else {
            inviteFrom(intent)
        }
        // مكالمة تانية على نفس الشاشة: صوت الأولى بيقف والشاشة بتتبني من الأول، عشان حالة مكالمة
        // قديمة (زي «المكالمة بدأت») ما تفضلش معروضة على مكالمة لسه بترن.
        // A different call on the same screen: the first call's voice stops and the screen is rebuilt,
        // so an old call's state (such as "the call started") is never shown on a call still ringing.
        if (arriving != null && previous != null && previous.callId != arriving.callId) {
            stopVoice()
            recreate()
            return
        }
        if (previous == null) {
            invite = arriving
            arriving?.let { uiState.callerLine = CallPush.line(this, it) }
            startWatching()
        }
        handleAction(intent.action)
    }

    override fun onDestroy() {
        stopVoice()
        try {
            watch?.remove()
        } catch (e: Throwable) {
        }
        watch = null
        CallNotifications.cancel(this)
        super.onDestroy()
    }

    /** زرار الإشعار وصل: نفس اللي الزرار بيعمله على الشاشة. / A notification button arrived. */
    private fun handleAction(action: String?) {
        when (action) {
            CallNotifications.ACTION_ACCEPT -> accept()
            CallNotifications.ACTION_DECLINE -> decline()
        }
    }

    /** رد على المكالمة: توكن، وبعدين `/call/answer`، وكله بره الخيط الرئيسي. / Answer it. */
    internal fun accept() {
        val call = invite ?: return
        if (!CallTransitions.canAccept(uiState.state)) return
        // المايك الأول: من غير إذن مفيش رد، ومن غير ما نخلّي الطرف التاني يفتكر إننا ردينا.
        // The microphone first: without the permission there is no answer, and the other side is not
        // led to think we answered.
        if (!MicPermission.granted(this)) {
            ensureMic { accept() }
            return
        }
        uiState.state = CallState.ANSWERING
        uiState.status = getString(R.string.call_status_answering)
        uiState.note = ""
        ringer.stop()

        val standIn = answerOverride
        if (standIn != null) {
            AppExecutors.networkIO.execute { finishAnswer(standIn(call.callId)) }
            return
        }
        if (!CallApi.isConfigured()) {
            finishAnswer(Result.failure(CallFailure("no_endpoint", getString(R.string.call_no_endpoint))))
            return
        }
        val user = currentUser()
        if (user == null) {
            finishAnswer(Result.failure(CallFailure("no_token", getString(R.string.call_need_account))))
            return
        }
        user.getIdToken(false).addOnCompleteListener { task ->
            val token = try {
                task.result?.token
            } catch (e: Throwable) {
                null
            }
            if (token.isNullOrBlank()) {
                finishAnswer(Result.failure(CallFailure("no_token", getString(R.string.call_need_account))))
            } else {
                AppExecutors.networkIO.execute {
                    val answered = CallApi.answerWithTurn(token, call.callId)
                    finishAnswer(answered.map { }, answered.getOrNull())
                }
            }
        }
    }

    /**
     * رفض المكالمة وهي بترن: بيتكتب في مستند المكالمة، فالمتصل بيسيب الرنين ويقفل شاشته ويسمع إن اللي
     * كان بيرن عليه رفض. وبعد ما المكالمة تبدأ مفيش رفض خالص، اللي فاضل هو [close] اللي بيقفل المكالمة.
     *
     * Declines the call while it rings: it is written into the call document, so the caller stops
     * ringing, closes the screen and hears that the other side declined. Once the call has started
     * there is no decline at all, what is left is [close], which ends the call.
     */
    internal fun decline() {
        if (!CallTransitions.canDecline(uiState.state)) {
            // مش بترن: بعد القبول الفعل المتاح هو قفل المكالمة، وأي حالة تانية مالهاش فعل هنا.
            // Not ringing: after acceptance the action left is ending the call, and any other state has
            // no action here.
            if (uiState.state == CallState.ACCEPTED) close() else finish()
            return
        }
        val call = invite
        uiState.state = CallState.DECLINED
        uiState.status = getString(R.string.call_status_declined)
        uiState.note = ""
        ringer.stop()
        CallNotifications.cancel(this)
        if (call != null) {
            CallDocs.decline(call.callId, currentUid()) { result ->
                if (result.isFailure) {
                    AppExecutors.main {
                        if (!isFinishing && !isDestroyed) {
                            // الرفض مابوصلش: بنقولها للمستخدم بدل ما نسيب المتصل يرن وهو فاكر إنه اتقفل.
                            // The decline did not arrive: said plainly instead of leaving the caller
                            // ringing while this side thinks it is over.
                            uiState.note = getString(R.string.call_decline_failed)
                        }
                    }
                }
            }
        }
    }

    /** الرجوع للخيط الرئيسي بالنتيجة، والتنضيف مرة واحدة هنا. / Back to the main thread with the result. */
    private fun finishAnswer(result: Result<Unit>, relay: TurnConfig? = null) {
        AppExecutors.main {
            if (isFinishing || isDestroyed) return@main
            result.fold(
                onSuccess = {
                    ringer.stop()
                    uiState.state = CallState.ACCEPTED
                    // بعد الرد السطر بيقول مع مين المكالمة، بدل حالة عامة زي «المكالمة بدأت».
                    // After answering the line says who the call is with, instead of a general state.
                    uiState.callerLine = ""
                    uiState.status = getString(R.string.call_status_accepted, peerName())
                    // الرد نجح: الصوت بيتوصّل دلوقتي، والشاشة بتقول لما يوصل أو يفشل.
                    // The answer worked: the audio is connecting now, and the screen says when it is up or failed.
                    uiState.note = getString(R.string.call_audio_connecting)
                    acceptedAt = SystemClock.elapsedRealtime()
                    armWatchdog()
                    startVoice(relay)
                },
                onFailure = { error ->
                    uiState.state = CallState.FAILED
                    uiState.status = if (error is CallFailure && error.messageAr.isNotBlank()) {
                        error.messageAr
                    } else {
                        getString(R.string.call_answer_failed)
                    }
                    uiState.note = ""
                }
            )
        }
    }

    private fun currentUser(): com.google.firebase.auth.FirebaseUser? = try {
        FirebaseAuth.getInstance().currentUser
    } catch (e: Throwable) {
        null
    }

    /** معرّف الحساب الحالي، أو فراغ لو مفيش حساب. / The current account id, or empty when there is none. */
    internal fun currentUid(): String = uidOverride ?: try {
        FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    } catch (e: Throwable) {
        ""
    }

    /** بيسمع مستند المكالمة طول ما الشاشة مفتوحة. / Listens to the call document while the screen is open. */
    private fun startWatching() {
        val call = invite ?: return
        try {
            watch?.remove()
        } catch (e: Throwable) {
        }
        watch = CallDocs.watch(call.callId) { doc ->
            if (doc != null) AppExecutors.main { applyDoc(doc) }
        }
    }

    /**
     * اللي بيوصل من المستند: رفض من الطرف التاني، أو قبول، أو قفل. الشاشة بتتغير على الخيط الرئيسي،
     * واللي عمل الفعل بنفسه مابيتقالهوش تاني.
     *
     * What arrives from the document: the other side's decline, an acceptance, or an end. The screen
     * changes on the main thread, and whoever did the action is not told about it again.
     */
    internal fun applyDoc(doc: CallDoc) {
        if (isFinishing || isDestroyed) return
        lastDoc = doc
        voice?.onDoc(doc)
        val mine = currentUid()
        val iAmCaller = mine.isNotEmpty() && doc.callerUid == mine
        when (doc.status) {
            CallDoc.DECLINED -> {
                if (iAmCaller && uiState.state != CallState.DECLINED) {
                    uiState.state = CallState.DECLINED
                    val who = doc.calleeName.ifBlank { getString(R.string.call_someone) }
                    uiState.status = getString(R.string.call_declined_by, who)
                    uiState.note = ""
                    stopVoice()
                    CallNotifications.cancel(this)
                }
            }
            CallDoc.ENDED -> {
                if (uiState.state != CallState.ENDED && uiState.state != CallState.DECLINED) {
                    uiState.state = CallState.ENDED
                    uiState.status = getString(R.string.call_status_ended)
                    uiState.note = ""
                    stopVoice()
                    CallNotifications.cancel(this)
                }
            }
            CallDoc.ACCEPTED -> {
                if (uiState.state == CallState.RINGING) {
                    ringer.stop()
                    uiState.state = CallState.ACCEPTED
                    // اسم الطرف التاني في السطر، عشان الشاشة تقول مع مين المكالمة.
                    // The other side's name in the line, so the screen says who the call is with.
                    uiState.callerLine = ""
                    uiState.status = getString(R.string.call_status_accepted, peerName())
                    uiState.note = getString(R.string.call_audio_connecting)
                    if (acceptedAt == 0L) acceptedAt = SystemClock.elapsedRealtime()
                    armWatchdog()
                }
            }
        }
    }

    /** مكالمة صادرة: معرّفها واسم اللي بيرن عليه. / An outgoing call: its id and the name being rung. */
    private fun outgoingInvite(intent: Intent?): CallInvite? {
        val source = intent ?: return null
        val callId = source.getStringExtra(CallNotifications.EXTRA_CALL_ID).orEmpty().trim()
        if (callId.isEmpty()) return null
        return CallInvite(
            callId = callId,
            fromUid = "",
            callerName = source.getStringExtra(EXTRA_CALLEE_NAME).orEmpty().trim(),
            callerRole = ""
        )
    }

    /** المكالمة من الـIntent، أو null لو مش كاملة. / The call from the intent, or null when incomplete. */
    private fun inviteFrom(intent: Intent?): CallInvite? {
        val source = intent ?: return null
        val callId = source.getStringExtra(CallNotifications.EXTRA_CALL_ID).orEmpty().trim()
        val fromUid = source.getStringExtra(CallNotifications.EXTRA_FROM_UID).orEmpty().trim()
        if (callId.isEmpty() || fromUid.isEmpty()) return null
        return CallInvite(
            callId = callId,
            fromUid = fromUid,
            callerName = source.getStringExtra(CallNotifications.EXTRA_CALLER_NAME).orEmpty().trim(),
            callerRole = source.getStringExtra(CallNotifications.EXTRA_CALLER_ROLE).orEmpty().trim()
        )
    }

    /**
     * القفل: المتصل اللي بيقفل وهو بترن بيقفل المكالمة على السيرفر كمان، وإلا المستقبل يفضل يرن
     * لحد ما وقت المكالمة يخلص وهو مش عارف إن المتصل غيّر رأيه. ومكالمة بدأت بيتقفل فيها المكالمة
     * نفسها للطرفين، فشاشة الطرف التاني بتقفل كمان. ولو القفل مابوصلش الشاشة بتفضل مفتوحة وتقولها.
     *
     * Close: a caller who closes while it rings ends the call on the server too, or the callee keeps
     * ringing until the call's time runs out without knowing the caller changed their mind. A call that
     * started is ended for both sides, so the other screen closes too. When the end does not arrive the
     * screen stays open and says so.
     */
    internal fun close() {
        val call = invite
        if (uiState.state == CallState.ACCEPTED && call != null) {
            CallDocs.end(call.callId, currentUid()) { result ->
                AppExecutors.main {
                    if (isFinishing || isDestroyed) return@main
                    if (result.isFailure) {
                        // القفل مابوصلش: بنقفلش الشاشة والطرف التاني لسه فاكر إن المكالمة شغالة.
                        // The end did not arrive: the screen does not close while the other side still
                        // thinks the call is on.
                        uiState.note = getString(R.string.call_end_failed)
                    } else {
                        stopVoice()
                        finish()
                    }
                }
            }
            return
        }
        if (outgoing && uiState.state == CallState.RINGING) {
            val ringing = invite
            if (ringing != null) CallDocs.end(ringing.callId, currentUid()) { }
        }
        stopVoice()
        finish()
    }

    // ---- الصوت / Voice ----

    /**
     * إذن المايك: لو ممنوح بنكمل على طول، ولو لأ بنسأل وبنكمل لما المستخدم يرد. الرفض بيتقال بصوت
     * عالي في [micDenied]، مش بيفشل في صمت.
     *
     * The microphone permission: when granted we go on at once, otherwise we ask and go on when the
     * person answers. A refusal is said out loud in [micDenied], never a silent failure.
     */
    private fun ensureMic(then: () -> Unit) {
        if (MicPermission.granted(this)) {
            then()
            return
        }
        afterMic = then
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_MIC) return
        val next = afterMic
        afterMic = null
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            next?.invoke()
        } else {
            micDenied()
        }
    }

    /**
     * المايك اتمنع: المستقبل بيفضل بيرن ومعاه سبب واضح (ممكن يرفض أو يسمح ويرد)، والمتصل مكالمته
     * بتتقفل على السيرفر كمان فالطرف التاني مايفضلش يرن. ولو المنع نهائي بنعرض فتح الإعدادات.
     *
     * The microphone was refused: the callee keeps ringing with a clear reason (it can decline, or
     * allow and answer), and the caller's call is ended on the server too so the other side stops
     * ringing. A permanent refusal offers the app settings.
     */
    internal fun micDenied() {
        if (outgoing) {
            uiState.state = CallState.FAILED
            uiState.status = getString(R.string.call_mic_denied_caller)
            uiState.note = ""
            invite?.let { CallDocs.end(it.callId, currentUid()) { } }
        } else {
            uiState.note = getString(R.string.call_mic_denied)
        }
        if (MicPermission.permanentlyDenied(this)) MicPermission.askForSettings(this)
    }

    /** يبدّي الصوت بخادم الترحيل. بيتنده مرة واحدة لكل مكالمة. / Starts the voice with the relay. Once per call. */
    private fun startVoice(relay: TurnConfig?) {
        val call = invite ?: return
        if (voice != null || CallTransitions.isFinished(uiState.state)) return
        val engine: VoiceEngine = try {
            voiceFactory?.invoke() ?: WebRtcVoice(this)
        } catch (e: Throwable) {
            audioFailed("voice_init")
            return
        }
        val started = CallVoice(call.callId, currentUid(), outgoing, engine, AudioRouter(this), voiceCallback)
        voice = started
        // الشاشة تفضل صاحية والمكالمة شغالة: من غير خدمة في الخلفية الصوت بيتوقف لو الشاشة قفلت.
        // بتتظبط على العرض نفسه (مش على نافذة الشاشة) من جوه CallScreen.
        // The screen stays awake during the call: with no background service the audio would stop if it turned off.
        // It is set on the view itself (not on the window) from inside CallScreen.
        uiState.keepAwake = true
        if (uiState.state == CallState.ACCEPTED) uiState.note = getString(R.string.call_audio_connecting)
        started.start(relay)
        lastDoc?.let { started.onDoc(it) }
        // الخدمة بتخلّي المكالمة تكمل والشاشة مقفولة، والمتابعة بتقول لو أندرويد سكّت المايك.
        // The service keeps the call up with the screen off, and the guard says if Android silenced the mic.
        CallService.endRequest = { runOnUiThread { close() } }
        CallService.start(this, peerName())
        guard?.stop()
        guard = MicGuard(this) { silenced -> onMicSilenced(silenced) }
        guard?.start()
    }

    /** بيوقف الصوت ويرجّع وضع الصوت الطبيعي والشاشة. آمن يتنده أكتر من مرة. */
    /** Stops the voice and restores the normal audio mode and the screen. Safe to call twice. */
    private fun stopVoice() {
        mainHandler.removeCallbacks(watchdog)
        mainHandler.removeCallbacks(ticker)
        ringer.stop()
        guard?.stop()
        guard = null
        voice?.stop()
        voice = null
        uiState.keepAwake = false
        uiState.duration = ""
        acceptedAt = 0L
        // مفيش مكالمة: مفيش خدمة ولا إشعار، وزرار الإشعار مابيقفلش حاجة خلصت.
        // No call: no service and no notification, and the notification button ends nothing that is over.
        CallService.endRequest = null
        CallService.stop(this)
    }

    private fun armWatchdog() {
        mainHandler.removeCallbacks(watchdog)
        mainHandler.postDelayed(watchdog, AUDIO_TIMEOUT_MS)
    }

    /** الصوت فشل: المكالمة بتتقفل للطرفين وبنقول السبب بكود قصير. / The audio failed: the call ends for both, with a short code. */
    private fun audioFailed(code: String) {
        if (isFinishing || isDestroyed) return
        if (CallTransitions.isFinished(uiState.state)) return
        stopVoice()
        uiState.state = CallState.FAILED
        uiState.status = getString(R.string.call_audio_failed, code)
        uiState.note = ""
        invite?.let { CallDocs.end(it.callId, currentUid()) { } }
    }

    private val voiceCallback = object : CallVoice.Callback {
        override fun connected() {
            mainHandler.removeCallbacks(watchdog)
            ringer.stop()
            if (acceptedAt == 0L) acceptedAt = SystemClock.elapsedRealtime()
            startTicker()
            say(getString(R.string.call_audio_connected))
        }

        override fun weak() {
            say(getString(R.string.call_audio_weak))
        }

        override fun failed(code: String) = audioFailed(code)
    }

    /**
     * ملاحظة تحت الحالة، وبتتقال لقارئ الشاشة على طول من غير ما العنصر يتعلّم كمنطقة حيّة.
     * A note under the state, said to the screen reader at once without marking the element a live region.
     */
    private fun say(text: String) {
        uiState.note = text
        try {
            window.decorView.announceForAccessibility(text)
        } catch (e: Throwable) {
        }
    }

    /** كتم المايك أو فكّه، وبيتقال بصوت عالي. / Mutes or unmutes, and says so out loud. */
    internal fun toggleMute() {
        val v = voice ?: return
        v.setMuted(!v.micMuted)
        uiState.muted = v.micMuted
        say(getString(if (v.micMuted) R.string.call_note_muted else R.string.call_note_unmuted))
    }

    /** السماعة الخارجية أو سماعة الأذن، وبيتقال بصوت عالي. / Loudspeaker or earpiece, said out loud. */
    internal fun toggleSpeaker() {
        val v = voice ?: return
        uiState.speakerOn = v.setSpeaker(!v.speakerOn)
        say(getString(if (uiState.speakerOn) R.string.call_note_speaker_on else R.string.call_note_speaker_off))
    }

    /**
     * اسم الطرف التاني في المكالمة، أو «حد» لما الاسم مايكونش وصل. في الاتجاهين الاسم ده هو اسم
     * اللي في المكالمة مع المستخدم.
     *
     * The other side's name, or "someone" when no name arrived. In both directions this is the name of
     * the person on the other end of the call.
     */
    private fun peerName(): String =
        invite?.callerName?.takeIf { it.isNotBlank() } ?: getString(R.string.call_someone)

    /**
     * أندرويد سكّت المايك أو رجّعه. المكالمة بتفضل شغالة والطرف التاني مش سامع حاجة، فالحالة دي
     * بتتقال على طول بدل ما حد يفضل يتكلم لوحده.
     *
     * Android silenced the microphone, or gave it back. The call stays up while the other side hears
     * nothing, so this is said at once instead of leaving somebody talking on their own.
     */
    private fun onMicSilenced(silenced: Boolean) {
        if (isFinishing || isDestroyed) return
        if (uiState.state != CallState.ACCEPTED) return
        if (silenced) {
            say(getString(R.string.call_mic_silenced))
        } else if (uiState.note == getString(R.string.call_mic_silenced)) {
            uiState.note = ""
        }
    }

    /** بيبدأ عدّاد المدة: القيمة على طول، وبعدها كل ثانية. / Starts the length counter: now, then every second. */
    private fun startTicker() {
        mainHandler.removeCallbacks(ticker)
        tick()
    }

    /**
     * ثانية من عدّاد المدة. بيوقف لوحده أول ما المكالمة تخلص، فمفيش مؤقت بيفضل شغال بعدها.
     * One second of the length counter. It stops itself the moment the call is over, so no timer keeps
     * running afterwards.
     */
    private fun tick() {
        if (uiState.state != CallState.ACCEPTED) return
        val seconds = if (acceptedAt > 0L) (SystemClock.elapsedRealtime() - acceptedAt) / 1000L else 0L
        uiState.duration = getString(R.string.call_duration, CallTime.format(seconds))
        mainHandler.postDelayed(ticker, 1000L)
    }

    private inner class Actions : CallActions {
        override fun onAccept() = accept()
        override fun onDecline() = decline()
        override fun onClose() = close()
        override fun onToggleMute() = toggleMute()
        override fun onToggleSpeaker() = toggleSpeaker()
    }

    companion object {
        /** الشاشة دي للمتصل: بترن على حد، ومفيش زرار رد. / This screen is the caller's side. */
        const val EXTRA_AS_CALLER = "asCaller"

        /** اسم اللي المتصل بيرن عليه. / The name the caller is ringing. */
        const val EXTRA_CALLEE_NAME = "calleeName"

        /** خادم الترحيل اللي `/call/start` رجّعه، للمتصل. / The relay server `/call/start` returned, for the caller. */
        const val EXTRA_TURN = "turn"

        internal const val REQ_MIC = 7201

        /**
         * أقصى وقت بين بدء المكالمة ووصول الصوت. كان أربعين ثانية، والانتظار الطويل ده معناه إن
         * المكالمة اللي صوتها مش هيوصل بتفضل شغالة والطرفين مستنيين. اتناشر ثانية كفاية على أي شبكة.
         *
         * The longest wait between the call starting and the audio arriving. It was forty seconds, and
         * that long a wait means a call whose audio will never arrive stays up with both sides waiting.
         * Twelve seconds is enough on any network.
         */
        private const val AUDIO_TIMEOUT_MS = 12_000L

        /** الاختبار بيحط محرك بديل هنا بدل WebRTC. / Tests put a stand-in engine here instead of WebRTC. */
        @Volatile
        internal var voiceFactory: (() -> VoiceEngine)? = null
    }
}
