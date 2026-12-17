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
import com.maat.legal.calls.CallApi
import com.maat.legal.calls.CallDoc
import com.maat.legal.calls.CallDocs
import com.maat.legal.calls.CallFailure
import com.maat.legal.calls.CallInvite
import com.maat.legal.calls.CallLog
import com.maat.legal.calls.CallNotifications
import com.maat.legal.calls.CallPush
import com.maat.legal.calls.CallRuntime
import com.maat.legal.calls.CallSounds
import com.maat.legal.calls.CallState
import com.maat.legal.calls.CallTime
import com.maat.legal.calls.CallTransitions
import com.maat.legal.calls.TurnConfig
import com.maat.legal.ui.compose.CallActions
import com.maat.legal.ui.compose.CallScreen
import com.maat.legal.ui.compose.CallUiState
import com.maat.legal.util.AppExecutors
import com.maat.legal.util.MicPermission

/**
 * شاشة المكالمة: مين بيتصل، وزرارين «رد» و«رفض»، وبعدين حالة المكالمة. بتفتح من الإشعار (شاشة
 * كاملة على شاشة القفل)، أو من زرار الرد/الرفض في الإشعار نفسه، أو من إشعار المكالمة الشغالة
 * وزرار «افتح المكالمة الحالية».
 *
 * الشاشة دي مابتوقفش المكالمة: المكالمة في [CallRuntime]، والشاشة بتتعلق بيها وبتتشال منها. لما
 * التطبيق يروح للخلفية أو الشاشة تتقفل، الشاشة بتتشال بس، والصوت بيكمل. ولما الشاشة تقفل والمكالمة
 * خلصت، الشاشة بتقفل المكالمة في المستند كمان، فالطرف التاني مايفضلش معلّق.
 *
 * الشاشة كلها بتتقري بقارئ الشاشة: العنوان، والاسم والدور، وحالة المكالمة بتتعلن لوحدها لما تتغير،
 * وكل زرار ليه وصف بيقول هو بيعمل إيه.
 *
 * The call screen: who is calling, Answer and Decline, and then the call's state. It opens from the
 * notification (full screen on the lock screen), from the notification's own buttons, or from the
 * live call's notification and the "open the current call" button.
 *
 * This screen does not own the call: the call lives in [CallRuntime], and the screen attaches to it
 * and detaches from it. When the app goes to the background or the screen closes, only the screen
 * detaches and the audio carries on. When the screen closes and the call is over, it also ends the
 * call in the document, so the other side is not left stuck.
 *
 * The whole screen is read by the screen reader: the title, the name and the role, the state
 * announced on its own when it changes, and every button carrying a description of what it does.
 */
class CallActivity : BaseActivity(), CallRuntime.Listener {

    internal lateinit var uiState: CallUiState
    internal lateinit var actions: CallActions

    /** المكالمة اللي الشاشة فتحت عشانها، أو null لو الـIntent ناقص. / The call this screen is about. */
    internal var invite: CallInvite? = null

    /** معرّف المكالمة اللي الشاشة بتعرضها، في كل الأوضاع. / The call id this screen shows, in every mode. */
    internal var callId: String = ""

    /** الشاشة دي للمتصل مش للمستقبل: بترن على حد، ومفيش زرار رد. / This screen is the caller's side. */
    internal var outgoing: Boolean = false

    /** الاختبار بيحط المعرّف هنا بدل حساب فايربيز. / Tests put the id here instead of a Firebase account. */
    @Volatile
    internal var uidOverride: String? = null

    /**
     * الاختبار بيحط بديل هنا بدل الشبكة والتوكن، فالرد بيمشي في نفس الطريق من غيرهم.
     * Tests put a stand-in here instead of the network and the token, so answering takes the same path.
     */
    @Volatile
    internal var answerOverride: ((String) -> Result<Unit>)? = null

    /** المكالمة الشغالة اللي الشاشة دي معلّقة بيها، أو null لو مفيش. / The live call this screen is attached to. */
    private var runtime: CallRuntime? = null

    /** اللي هيتعمل لما المستخدم يرد على نافذة المايك. / What happens once the microphone window is answered. */
    private var afterMic: (() -> Unit)? = null

    /** محاولات كتابة الرفض اللي فشلت لحد دلوقتي. / How many decline writes have failed so far. */
    private var declineTries = 0

    /**
     * الشاشة اختفت من غير ما المكالمة تتقفل: الرجوع. المكالمة بتكمل في [CallRuntime]، والرجوع ليها
     * من إشعار المكالمة الشغالة.
     *
     * The screen went away without ending the call: the back action. The call carries on in
     * [CallRuntime], and the way back to it is the live call's notification.
     */
    private var hidden = false

    private val mainHandler = Handler(Looper.getMainLooper())

    /** بداية المكالمة بالساعة، والعدّاد اللي بيحدّث المدة كل ثانية. / When the call started, and the second counter. */
    private var acceptedAt = 0L
    private val ticker = Runnable { tick() }

    /**
     * شاشة المكالمة مابترجعش للرئيسية وهي في مكالمة: الرجوع للرئيسية بيقفل الشاشة، وقفل الشاشة في
     * نص مكالمة معناه إن المكالمة تموت من غير ما حد يقفلها. بعد ما المكالمة تخلص الشاشة بتتصرف زي
     * أي شاشة تانية.
     *
     * The call screen does not reset to home during a call: going home closes the screen, and closing
     * the screen mid-call means the call dies with nobody ending it. Once the call is over the screen
     * behaves like any other screen.
     */
    override val resetsToHome: Boolean
        get() = CallTransitions.isFinished(uiState.state)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // شاشة القفل: الشاشة بتصحى وتفتح فوق القفل، لأن المكالمة محتاجة قرار دلوقتي.
        // Lock screen: the screen wakes and shows over the lock, because the call needs an answer now.
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        outgoing = intent?.getBooleanExtra(EXTRA_AS_CALLER, false) == true
        // المكالمة الجماعية ليها عنوانها من أول لحظة، حتى قبل ما الشاشة تقرا المستند.
        // A group call carries its own title from the first moment, before the screen reads the document.
        val groupComing = !outgoing && intent?.getBooleanExtra(CallNotifications.EXTRA_GROUP, false) == true
        val screenTitle = getString(
            when {
                outgoing -> R.string.call_outgoing_title
                groupComing -> R.string.call_incoming_group_title
                else -> R.string.call_incoming_title
            }
        )
        title = screenTitle
        uiState = CallUiState(
            screenTitle = screenTitle,
            callerLine = "",
            acceptLabel = getString(R.string.call_accept),
            acceptHint = getString(R.string.call_accept_hint),
            declineLabel = getString(R.string.call_decline),
            declineHint = getString(R.string.call_decline_hint),
            closeLabel = getString(R.string.call_close),
            closeHint = getString(R.string.call_close_hint),
            endLabel = getString(R.string.call_end),
            endHint = getString(R.string.call_end_hint),
            outgoingSide = outgoing,
            muteLabel = getString(R.string.call_mute),
            muteHint = getString(R.string.call_mute_hint),
            unmuteLabel = getString(R.string.call_unmute),
            unmuteHint = getString(R.string.call_unmute_hint),
            speakerOnLabel = getString(R.string.call_speaker_on),
            speakerOffLabel = getString(R.string.call_speaker_off),
            speakerOffHint = getString(R.string.call_speaker_off_hint),
            rejoinLabel = getString(R.string.call_rejoin),
            rejoinHint = getString(R.string.call_rejoin_hint),
            addLabel = getString(R.string.call_add_person),
            addHint = getString(R.string.call_add_person_hint)
        )
        actions = Actions()
        setScreenContent { CallScreen(uiState, actions) }
        CallNotifications.cancel(this)
        // الرجوع بيخبّي الشاشة بس ومابيقفلش المكالمة: الإنهاء من زرار «اقفل المكالمة» أو من زرار
        // الإشعار، والرجوع للمكالمة من إشعار المكالمة الشغالة.
        // Back hides the screen only and does not end the call: ending is the "end the call" button or
        // the notification's button, and the way back to the call is the live call's notification.
        onBackPressedDispatcher.addCallback(
            this,
            object : androidx.activity.OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    hideScreen()
                }
            }
        )

        invite = if (outgoing) outgoingInvite(intent) else inviteFrom(intent)
        callId = invite?.callId
            ?: intent?.getStringExtra(CallNotifications.EXTRA_CALL_ID).orEmpty().trim()
        val call = invite
        if (call == null) {
            // ممكن الـIntent يكون معاه معرّف مكالمة وبس (إشعار المكالمة الشغالة، أو زرار «افتح
            // المكالمة الحالية»): بنفتح المكالمة من المستند بدل ما نقول إنها بايظة.
            // The intent may carry nothing but a call id (the live call's notification, or the "open
            // the current call" button): the call is opened from the document instead of being
            // reported as broken.
            if (callId.isNotEmpty()) {
                openExisting(callId)
            } else {
                uiState.state = CallState.FAILED
                uiState.status = getString(R.string.call_status_failed)
            }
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
            openRuntime(call)
            // المتصل بيجهّز الصوت من أول ما الشاشة تفتح، والمستقبل بيجهّزه لما يرد.
            // The caller prepares the voice as soon as the screen opens, the callee when it answers.
            if (outgoing) {
                val relay = TurnConfig.parse(intent?.getStringExtra(EXTRA_TURN))
                ensureMic { startVoice(relay) }
            }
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
        val arrivingId = arriving?.callId
            ?: intent.getStringExtra(CallNotifications.EXTRA_CALL_ID).orEmpty().trim()
        // مكالمة تانية على نفس الشاشة: المكالمة الأولى بتتقفل في المستند والشاشة بتتبني من الأول، عشان
        // حالة مكالمة قديمة (زي «المكالمة بدأت») ما تفضلش معروضة على مكالمة لسه بترن.
        // A different call on the same screen: the first call is ended in the document and the screen
        // is rebuilt, so an old call's state (such as "the call started") is never shown on a call
        // still ringing.
        if (arrivingId.isNotEmpty() && callId.isNotEmpty() && arrivingId != callId) {
            stopVoice(true)
            recreate()
            return
        }
        // نفس المكالمة: الشاشة بتتعلّق بيها من جديد بدل ما تبدأ واحدة تانية.
        // The same call: the screen attaches to it again instead of starting another one.
        if (arriving != null && invite == null) {
            invite = arriving
            uiState.callerLine = if (outgoing) {
                getString(R.string.call_dialing, arriving.callerName.ifBlank { getString(R.string.call_someone) })
            } else {
                CallPush.line(this, arriving)
            }
            openRuntime(arriving)
        } else if (previous == null && arrivingId.isNotEmpty() && runtime == null) {
            openExisting(arrivingId)
        }
        handleAction(intent.action)
    }

    override fun onDestroy() {
        // الشاشة بتتقفل: المؤقّت والسطر المعروض بيتشالوا معاها. المكالمة نفسها بتكمل في
        // CallRuntime، والشاشة اللي بترجع بتحسب المدة من acceptedAt بتاع المكالمة، فمفيش حاجة بتضيع
        // ومفيش مؤقّت بيفضل يصحّي المعالج كل ثانية بعد ما الشاشة اختفت.
        // The screen is closing: the counter and the note go with it. The call itself carries on in
        // CallRuntime, and a screen that comes back computes the length from the call's acceptedAt,
        // so nothing is lost and no timer keeps waking the processor after the screen is gone.
        mainHandler.removeCallbacks(ticker)
        mainHandler.removeCallbacks(clearNote)
        // الشاشة بتقفل والمكالمة بتفضل شغالة: الشاشة بس اللي بتتشال. لو الشاشة هي اللي بتخلص
        // (المستخدم قفلها أو شال التطبيق من قائمة التطبيقات) المكالمة بتتقفل في المستند كمان، فالطرف
        // التاني مايفضلش في مكالمة معلّقة.
        // The screen closes and the call carries on: only the screen detaches. When the screen itself is
        // finishing (the person closed it or removed the app from the recents list) the call is also
        // ended in the document, so the other side is not left inside a call that is over.
        if (isFinishing && !hidden) {
            stopVoice(true)
        } else {
            runtime?.detach(this)
        }
        CallNotifications.cancel(this)
        super.onDestroy()
    }

    /**
     * الشاشة بتختفي والمكالمة بتكمل. مكالمة جاية لسه بترن مالهاش «مكالمة» تتخبّى، فالرجوع عليها
     * بيرفضها زي زرار الرفض بالظبط. ولو المكالمة خلصت أصلًا الشاشة بتقفل عادي.
     *
     * The screen hides and the call carries on. An incoming call that is still ringing has no started
     * call to hide, so back on it declines it exactly like the decline button. When the call is
     * already over the screen just closes.
     */
    private fun hideScreen() {
        if (uiState.state == CallState.RINGING && !outgoing) {
            decline()
            return
        }
        if (CallTransitions.isFinished(uiState.state)) {
            finish()
            return
        }
        hidden = true
        finish()
    }

    /** زرار الإشعار وصل: نفس اللي الزرار بيعمله على الشاشة. / A notification button arrived. */
    private fun handleAction(action: String?) {
        when (action) {
            CallNotifications.ACTION_ACCEPT -> accept()
            CallNotifications.ACTION_DECLINE -> decline()
        }
    }

    // ---- المكالمة / The call ----

    /**
     * بتوصل الشاشة بالمكالمة الشغالة. لو مفيش مكالمة بنفس المعرّف بتتبدأ واحدة جديدة، ولو فيه واحدة
     * شغالة (الشاشة اتقفلت وفتحت تاني) الشاشة بتتعلّق بيها زي ما هي.
     *
     * Attaches the screen to the live call. With no call of that id a new one begins, and with one
     * already running (the screen closed and opened again) the screen attaches to it as it is.
     */
    private fun openRuntime(call: CallInvite) {
        val existing = CallRuntime.current
        val live = if (existing != null && existing.callId == call.callId) {
            existing
        } else {
            // معرّف الطرف التاني بيتعرف من الإشعار أو من رد البدء، والـleg الأول بيتفتح عليه.
            // The other side's id comes from the notification or the start reply, and the first leg opens on it.
            CallRuntime.begin(this, call.callId, outgoing, peerName(), call.fromUid)
        }
        live.uid = currentUid()
        live.attach(this)
        runtime = live
        // المكالمة ممكن تكون قبلت والشاشة كانت مقفولة: الشاشة بتعرض الحالة اللي وصلت لها.
        // The call may have been accepted while the screen was closed: the screen shows the state it reached.
        if (live.accepted) {
            uiState.state = CallState.ACCEPTED
            uiState.callerLine = ""
            uiState.status = getString(R.string.call_status_accepted, peerName())
            acceptedAt = live.acceptedAt
        }
        refreshGroup()
        if (!CallTransitions.isFinished(uiState.state)) live.ring()
        if (live.connected) {
            uiState.note = getString(R.string.call_audio_connected)
            startTicker()
        }
    }

    /**
     * بتفتح مكالمة موجودة من معرّفها: مكالمة شغالة في التطبيق ده، أو مكالمة سابها التطبيق في المستند.
     * لو خلصت الشاشة بتقول كده وتقفل، ولو لسه شغالة الشاشة بتعرضها بزرار إنهائها.
     *
     * Opens a call that already exists, by its id: a call running in this app, or a call the app left
     * behind in the document. When it is over the screen says so and closes; while it is live the
     * screen shows it with the button that ends it.
     */
    private fun openExisting(id: String) {
        val live = CallRuntime.current
        if (live != null && live.callId == id) {
            outgoing = live.outgoing
            val known = CallInvite(
                callId = id,
                fromUid = "",
                callerName = live.peerName,
                callerRole = ""
            )
            invite = known
            uiState.outgoing = outgoing
            uiState.title = getString(
                if (outgoing) R.string.call_outgoing_title else R.string.call_incoming_title
            )
            title = uiState.title
            uiState.callerLine = live.peerName
            openRuntime(known)
            return
        }
        CallDocs.read(id) { doc ->
            AppExecutors.main { openStuck(doc) }
        }
    }

    /** الشاشة على مكالمة من المستند: حالتها، ومين الطرف التاني، وزرار يقفلها. */
    /** The screen on a call from the document: its state, who the other side is, and the button that ends it. */
    private fun openStuck(doc: CallDoc?) {
        if (isFinishing || isDestroyed) return
        val mine = currentUid()
        if (doc == null) {
            // المستند مش موجود أو مش مقروء: مفيش مكالمة تتفتح، والشاشة بتقفل.
            // The document is not there or could not be read: there is no call to open, and the
            // screen closes.
            uiState.state = CallState.ENDED
            uiState.status = getString(R.string.call_status_ended)
            uiState.note = ""
            CallLog.forget(this)
            return
        }
        val iAmCaller = mine.isNotEmpty() && doc.callerUid == mine
        val otherName = (if (iAmCaller) doc.calleeName else doc.callerName)
            .ifBlank { getString(R.string.call_someone) }
        outgoing = iAmCaller
        invite = CallInvite(
            callId = callId,
            fromUid = if (iAmCaller) doc.calleeUid else doc.callerUid,
            callerName = otherName,
            callerRole = ""
        )
        uiState.outgoing = iAmCaller
        uiState.title = getString(
            if (iAmCaller) R.string.call_outgoing_title else R.string.call_incoming_title
        )
        title = uiState.title
        uiState.callerLine = otherName
        uiState.note = ""
        // مفيش صوت في التطبيق ده للمكالمة دي: كتم المايك والسماعة مالهمش معنى على الشاشة دي،
        // وزرار واحد بس هو اللي بيفيد، «اقفل المكالمة».
        // There is no audio for this call in this app: mute and the speaker mean nothing on this
        // screen, and the one useful button is "end the call".
        uiState.liveControls = false
        when (doc.status) {
            CallDoc.RINGING -> {
                uiState.state = CallState.RINGING
                uiState.status = if (iAmCaller) "" else getString(R.string.call_status_ringing)
            }
            CallDoc.ACCEPTED -> {
                uiState.state = CallState.ACCEPTED
                uiState.status = getString(R.string.call_status_accepted, otherName)
            }
            CallDoc.DECLINED -> {
                uiState.state = CallState.DECLINED
                uiState.status = getString(R.string.call_declined_by, otherName)
            }
            else -> {
                uiState.state = CallState.ENDED
                uiState.status = getString(R.string.call_status_ended)
            }
        }
        if (CallTransitions.isFinished(uiState.state)) CallLog.forget(this)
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
        runtime?.stopRinging()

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
        uiState.state = CallState.DECLINED
        uiState.status = getString(R.string.call_status_declined)
        uiState.note = ""
        runtime?.stopRinging()
        CallNotifications.cancel(this)
        if (callId.isNotBlank()) {
            declineTries = 0
            writeDecline()
        }
        // الرفض خلّص المكالمة من الناحية دي: مفيش صوت ولا خدمة ولا مكالمة معلّقة بعدها،
        // ومفيش كتابة تانية للعضو لأن الرفض نفسه مكتوب فوق.
        // The decline finished the call on this side: no voice, no service, nothing left pending,
        // and no second member write because the decline itself is written above.
        stopVoice(false, markLeft = false)
    }

    /**
     * الرفض بيتكتب، ولو مابوصلش بيتعاد زيه زي قفل المكالمة بالظبط: الرفض الضايع بيسيب المتصل يرن لحد
     * ما وقت الرنين يخلص (٩٥ ثانية) وهو فاكر إن حد هيرد، ومحاولة واحدة مش كفاية على شبكة وحشة.
     * والرسالة بتتقال بعد آخر محاولة بس، عشان مايتقالش «مابوصلش» وهو لسه بيحاول.
     *
     * The decline is written, and when it does not land it is retried exactly like ending a call: a
     * lost decline leaves the caller ringing until the ring time runs out (95 seconds) thinking
     * somebody will answer, and one attempt is not enough on a bad network. The message is said only
     * after the last attempt, so it never says "did not arrive" while it is still trying.
     */
    private fun writeDecline() {
        CallDocs.decline(callId, currentUid()) { result ->
            if (result.isSuccess) return@decline
            AppExecutors.main {
                if (isFinishing || isDestroyed) return@main
                if (declineTries < DECLINE_TRIES) {
                    declineTries++
                    mainHandler.postDelayed(
                        { if (!isFinishing && !isDestroyed) writeDecline() },
                        DECLINE_RETRY_MS * declineTries
                    )
                    return@main
                }
                // الرفض مابوصلش بعد كل المحاولات: بتتقال بصوت عالي، مش بتتعرض بس، بدل ما نسيب المتصل
                // يرن وهو فاكر إنه اتقفل.
                // The decline did not arrive after every attempt: said out loud, not only shown,
                // instead of leaving the caller ringing while this side thinks it is over.
                say(getString(R.string.call_decline_failed))
            }
        }
    }

    /** الرجوع للخيط الرئيسي بالنتيجة، والتنضيف مرة واحدة هنا. / Back to the main thread with the result. */
    private fun finishAnswer(result: Result<Unit>, relay: TurnConfig? = null) {
        AppExecutors.main {
            if (isFinishing || isDestroyed) return@main
            result.fold(
                onSuccess = {
                    val live = runtime
                    live?.uid = currentUid()
                    // السيرفر قبل الرد: مؤقت انتظار الصوت بيبدأ من هنا، والاتصال بيتفتح.
                    // The server accepted the answer: the audio watchdog starts here, and the
                    // connection opens.
                    live?.markAccepted()
                    uiState.state = CallState.ACCEPTED
                    // بعد الرد السطر بيقول مع مين المكالمة، بدل حالة عامة زي «المكالمة بدأت».
                    // After answering the line says who the call is with, instead of a general state.
                    uiState.callerLine = ""
                    uiState.status = getString(R.string.call_status_accepted, peerName())
                    // الرد نجح: الصوت بيتوصّل دلوقتي، والشاشة بتقول لما يوصل أو يفشل.
                    // The answer worked: the audio is connecting now, and the screen says when it is
                    // up or failed.
                    uiState.note = getString(R.string.call_audio_connecting)
                    acceptedAt = live?.acceptedAt ?: SystemClock.elapsedRealtime()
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
                    // الرد مابوصلش: مفيش مكالمة تكمل، فالشاشة بتسيب المكالمة من غير صوت ولا خدمة.
                    // The answer did not arrive: there is no call to carry on, so the screen lets the
                    // call go with no audio and no service.
                    stopVoice(false)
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

    /** مكالمة صادرة: معرّفها واسم اللي بيرن عليه. / An outgoing call: its id and the name being rung. */
    private fun outgoingInvite(intent: Intent?): CallInvite? {
        val source = intent ?: return null
        val id = source.getStringExtra(CallNotifications.EXTRA_CALL_ID).orEmpty().trim()
        if (id.isEmpty()) return null
        return CallInvite(
            callId = id,
            fromUid = source.getStringExtra(EXTRA_CALLEE_UID).orEmpty().trim(),
            callerName = source.getStringExtra(EXTRA_CALLEE_NAME).orEmpty().trim(),
            callerRole = ""
        )
    }

    /** المكالمة من الـIntent، أو null لو مش كاملة. / The call from the intent, or null when incomplete. */
    private fun inviteFrom(intent: Intent?): CallInvite? {
        val source = intent ?: return null
        val id = source.getStringExtra(CallNotifications.EXTRA_CALL_ID).orEmpty().trim()
        val fromUid = source.getStringExtra(CallNotifications.EXTRA_FROM_UID).orEmpty().trim()
        if (id.isEmpty() || fromUid.isEmpty()) return null
        return CallInvite(
            callId = id,
            fromUid = fromUid,
            callerName = source.getStringExtra(CallNotifications.EXTRA_CALLER_NAME).orEmpty().trim(),
            callerRole = source.getStringExtra(CallNotifications.EXTRA_CALLER_ROLE).orEmpty().trim(),
            group = source.getBooleanExtra(CallNotifications.EXTRA_GROUP, false),
            count = source.getIntExtra(CallNotifications.EXTRA_COUNT, 0),
            withName = source.getStringExtra(CallNotifications.EXTRA_WITH_NAME).orEmpty().trim()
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
        if (uiState.state == CallState.ACCEPTED && callId.isNotBlank()) {
            CallDocs.end(callId, currentUid()) { result ->
                AppExecutors.main {
                    if (isFinishing || isDestroyed) return@main
                    if (result.isFailure) {
                        // القفل مابوصلش: بتتقال بصوت عالي، والشاشة مابتتقفلش والطرف التاني لسه فاكر
                        // إن المكالمة شغالة. والمكالمة بتتحفظ معلّمة إن قفلها ناقص، فلو التطبيق اتقفل
                        // بالعافية قبل ما الطالب يعيد المحاولة، أول فتحة بعدها بتقفلها.
                        // The end did not arrive: said out loud, and the screen does not close while the
                        // other side still thinks the call is on. The call is also kept marked as an end
                        // that did not land, so if the app is killed before the student retries, the
                        // next start closes it.
                        keepCallForEnding()
                        say(getString(R.string.call_end_failed))
                    } else {
                        // القفل مكتوب فوق، فالشاشة مابتكتبش العضو تاني.
                        // The close is written above, so the screen does not write the member again.
                        stopVoice(false, markLeft = false)
                        finish()
                    }
                }
            }
            return
        }
        if (outgoing && uiState.state == CallState.RINGING && callId.isNotBlank()) {
            // المتصل اللي بيقفل وهو بترن: القفل مكتوب هنا مرة واحدة، والشاشة مابتكتبهوش تاني.
            // A caller closing while it rings: the end is written here once, and the screen does not
            // write it again.
            CallDocs.end(callId, currentUid()) { result ->
                AppExecutors.main {
                    if (isFinishing || isDestroyed) return@main
                    if (result.isFailure) {
                        // القفل مابوصلش: الشاشة مابتتقفلش وبتقولها، والطرف التاني لسه بيرن. والمكالمة
                        // بتتحفظ معلّمة إن قفلها ناقص، فأول فتحة بعدها تقفلها لو التطبيق اتقفل بالعافية.
                        // The end did not arrive: the screen does not close and says so, and the other
                        // side is still ringing. The call is kept marked as an end that did not land, so
                        // the next start closes it if the app was killed first.
                        keepCallForEnding()
                        say(getString(R.string.call_end_failed))
                    } else {
                        // القفل مكتوب: الشاشة بتتقفل زي ما كانت، ومافيش كتابة عضو تانية.
                        // The end is written: the screen closes as before, and no member is written again.
                        stopVoice(false, markLeft = false)
                        finish()
                    }
                }
            }
            return
        }
        stopVoice(false, markLeft = false)
        finish()
    }

    /**
     * المكالمة بتتحفظ تاني معلّمة إن قفلها مابوصلش. أول فتحة للتطبيق بعدها بتقفلها، والزرار اللي
     * بيفتح المكالمة المعلّقة بيبان للطالب لو حاول يتصل وطلع مشغول.
     *
     * The call is remembered again, marked as an end that did not land. The next app start closes it,
     * and the button that opens the stuck call shows up if the student tries to call and is told the
     * line is busy.
     */
    private fun keepCallForEnding() {
        if (callId.isBlank()) return
        try {
            CallLog.remember(this, callId, outgoing, peerName())
            CallLog.keepPendingEnd(this)
        } catch (e: Throwable) {
            // تسجيل آخر مكالمة للاستكمال؛ لو فشل، المكالمة نفسها بتقفل عادي.
            // Remembering the call for a resume; if it fails, the call itself still ends.
        }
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
            if (callId.isNotBlank()) {
                CallDocs.end(callId, currentUid()) { result ->
                    // نفس الحكاية: قفل مابوصلش، فالمكالمة بتتحفظ لحد أول فتحة.
                    // The same: an end that did not arrive, so the call stays remembered until the
                    // next start.
                    if (result.isFailure) keepCallForEnding()
                }
            }
            stopVoice(false)
        } else {
            uiState.note = getString(R.string.call_mic_denied)
        }
        if (MicPermission.permanentlyDenied(this)) MicPermission.askForSettings(this)
    }

    /** يبدّي الصوت بخادم الترحيل. بيتنده مرة واحدة لكل مكالمة. / Starts the voice with the relay. Once per call. */
    private fun startVoice(relay: TurnConfig?) {
        if (CallTransitions.isFinished(uiState.state)) return
        val live = runtime ?: return
        live.uid = currentUid()
        live.start(relay)
        // الشاشة تفضل صاحية والمكالمة شغالة: بتتظبط على العرض نفسه (مش على نافذة الشاشة) من جوه CallScreen.
        // The screen stays awake during the call: it is set on the view itself (not on the window) from
        // inside CallScreen.
        uiState.keepAwake = true
        if (uiState.state == CallState.ACCEPTED) uiState.note = getString(R.string.call_audio_connecting)
    }

    /**
     * بتفكّ الشاشة من المكالمة، وبتقفلها لو [writeEnd]. الشاشة مابتوقفش المكالمة من نفسها غير لما
     * تخلص: المكالمة الشغالة بتكمل في [CallRuntime] والشاشة بتتشال منها بس.
     *
     * Detaches the screen from the call, and ends the call when [writeEnd]. The screen never stops a
     * live call by itself: the call carries on in [CallRuntime] and the screen only detaches.
     */
    private fun stopVoice(writeEnd: Boolean, markLeft: Boolean = true) {
        uiState.canRejoin = false
        uiState.inCallLine = ""
        mainHandler.removeCallbacks(clearNote)
        mainHandler.removeCallbacks(ticker)
        uiState.keepAwake = false
        uiState.duration = ""
        acceptedAt = 0L
        val live = runtime
        runtime = null
        live?.detach(this)
        live?.stop(writeEnd, markLeft)
    }

    /**
     * ملاحظة تحت الحالة، وبتتقال لقارئ الشاشة على طول من غير ما العنصر يتعلّم كمنطقة حيّة.
     * A note under the state, said to the screen reader at once without marking the element a live region.
     */
    /**
     * إعلان الشاشة زي ما هو، بس قابل للتبديل من التستات: إعلان الـdecor view الحقيقي بيسيب
     * Compose مش قادر يهدى في Robolectric، فالتست بيسجّل الإعلان بدل ما يبعته.
     *
     * The screen's announcement as it is, only swappable from tests: the real decor-view
     * announcement leaves Compose unable to go idle under Robolectric, so a test records it.
     */
    private fun say(text: String) {
        mainHandler.removeCallbacks(clearNote)
        uiState.note = text
        val hook = announceHook
        if (hook != null) {
            hook(text)
        } else {
            try {
                window.decorView.announceForAccessibility(text)
            } catch (e: Throwable) {
                // الإعلان للقارئ الصوتي بيفشل لو الشاشة اتقفلت؛ الحالة على الشاشة زي ما هي.
                // The announcement fails when the screen is gone; the on-screen state is unchanged.
            }
        }
    }

    /**
     * ملاحظة بتتقال مرة وتختفي: سطور «فلان دخل» و«فلان خرج». الإعلان بيفضل زي ما هو، والسطر
     * المعروض بيمشي لوحده بعد شوية عشان مايفضلش على الشاشة على طول.
     *
     * A note said once and then gone: the "X came in" and "X left" lines. The announcement is
     * unchanged, and the line on screen clears itself after a moment so it does not sit there.
     */
    private fun sayBriefly(text: String) {
        say(text)
        mainHandler.removeCallbacks(clearNote)
        mainHandler.postDelayed(clearNote, NOTE_VISIBLE_MS)
    }

    /** بيمسح السطر المعروض لما وقته يخلص. / Clears the line on screen when its time is up. */
    private val clearNote = Runnable { uiState.note = "" }

    /** كتم المايك أو فكّه، وبيتقال بصوت عالي. / Mutes or unmutes, and says so out loud. */
    internal fun toggleMute() {
        val live = runtime ?: return
        uiState.muted = live.setMuted(!uiState.muted)
        say(getString(if (uiState.muted) R.string.call_note_muted else R.string.call_note_unmuted))
    }

    /**
     * السماعة الخارجية أو سماعة الأذن، من غير إعلان: الزرار بيقول الاسم الجديد بنفسه، والإعلان كان
     * بيتقال مع كل ضغطة فبقى زيادة.
     *
     * The loudspeaker or the earpiece, with no announcement: the button says its new name by itself, and
     * the announcement came with every press, so it was one line too many.
     */
    internal fun toggleSpeaker() {
        val live = runtime ?: return
        uiState.speakerOn = live.setSpeaker(!uiState.speakerOn)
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
     * حالة المكالمة الجماعية: العنوان بيبقى «مكالمة جماعية» لما يبقوا تلاتة، والحالة بتقول مين في
     * المكالمة بأسمائهم. أول ما ترجع اتنين كل ده بيرجع زي ما كان.
     *
     * The group call's state: the title becomes "a group call" once they are three and the state names
     * who is in the call. The moment it is two again all of that goes back.
     */
    private fun refreshGroup() {
        val live = runtime
        val group = live?.isGroup == true
        // اللي بيتضاف بيفضل عنوانه «مكالمة جماعية جاية» لحد ما المستند يقول عدد الناس، عشان العنوان
        // ما يترجعش لورا في أول لحظة.
        // Whoever is added keeps the "incoming group call" title until the document says how many are
        // in it, so the title never steps backwards on the first moment.
        val wanted = getString(
            when {
                group -> R.string.call_group_title
                uiState.outgoing -> R.string.call_outgoing_title
                invite?.group == true -> R.string.call_incoming_group_title
                else -> R.string.call_incoming_title
            }
        )
        if (uiState.title != wanted) {
            uiState.title = wanted
            title = wanted
        }
        // الأسماء سطر لوحده تحت الحالة، مش جوه الحالة: بيتعرض وما بيتقالش لوحده، عشان الحدث
        // الواحد (دخول أو خروج) يتقال مرة واحدة بس من سطر «فلان دخل/خرج».
        // The names are a line of their own under the state, not inside it: shown and never announced
        // by itself, so one event (a join or a leave) is said once, from the "X came in / left" line.
        if (uiState.state == CallState.ACCEPTED) {
            val names = live?.othersInside.orEmpty()
            uiState.inCallLine = if (group && names.isNotEmpty()) {
                getString(R.string.call_in_call, names.reduce { first, next -> first + " و" + next })
            } else {
                ""
            }
            uiState.status = getString(R.string.call_status_accepted, peerName())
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

    /** الصوت فشل: المكالمة بتتقفل للطرفين وبنقول السبب بكود قصير. / The audio failed: the call ends for both, with a short code. */
    private fun audioFailed(code: String) {
        if (isFinishing || isDestroyed) return
        if (CallTransitions.isFinished(uiState.state)) return
        stopVoice(true)
        uiState.state = CallState.FAILED
        uiState.status = getString(R.string.call_audio_failed, code)
        uiState.note = ""
    }

    // ---- من المكالمة / from the call ----

    override fun onCallAccepted() {
        if (CallTransitions.isFinished(uiState.state)) return
        if (uiState.state != CallState.ACCEPTED) {
            uiState.state = CallState.ACCEPTED
            // اسم الطرف التاني في السطر، عشان الشاشة تقول مع مين المكالمة.
            // The other side's name in the line, so the screen says who the call is with.
            uiState.callerLine = ""
            uiState.status = getString(R.string.call_status_accepted, peerName())
            if (uiState.note.isBlank()) uiState.note = getString(R.string.call_audio_connecting)
        }
        acceptedAt = runtime?.acceptedAt ?: acceptedAt
        refreshGroup()
    }

    override fun onVoiceConnected() {
        // الـleg ممكن توصل متأخرة بعد ما المكالمة خلصت (فشل صوت أو قفل): مفيش «اتوصلت» على مكالمة
        // خلصت، والعدّاد ما يرجعش يشتغل عليها. كل كولباك تاني في الشاشة بيحمي نفسه كده.
        // The leg can arrive late after the call is over (an audio failure or a close): no "connected"
        // on a call that is over, and the counter does not start again on it. Every other callback in
        // this screen guards itself the same way.
        if (isFinishing || isDestroyed) return
        if (CallTransitions.isFinished(uiState.state)) return
        acceptedAt = runtime?.acceptedAt ?: acceptedAt
        startTicker()
        say(getString(R.string.call_audio_connected))
    }

    override fun onVoiceWeak() {
        if (isFinishing || isDestroyed) return
        if (CallTransitions.isFinished(uiState.state)) return
        say(getString(R.string.call_audio_weak))
    }

    override fun onVoiceFailed(code: String) = audioFailed(code)

    /**
     * واحد تاني دخل المكالمة: بيتقال باسمه، لكن من تاني واحد وطالع.
     *
     * أول واحد بيدخل هو الطرف التاني اللي المكالمة اتبنت عليه، و«الصوت وصل» بيقول كده أصلاً، فمفيش
     * نغمة ولا سطر عشان مايبقاش فيه تنبيهين على نفس الحاجة. من تاني واحد وطالع — يعني في المكالمة
     * الجماعية — النغمة والسطر بيشتغلوا مع بعض.
     *
     * Somebody else came into the call: said by name, but from the second one onwards. The first one in
     * is the other side the call was built on and "the audio is up" already says so, so there is no tone
     * and no line, instead of two notices for the same thing. From the second one onwards, which means
     * a group call, the tone and the line both play.
     */
    override fun onPeerJoined(name: String) {
        if (isFinishing || isDestroyed) return
        if (uiState.state != CallState.ACCEPTED) return
        val inside = runtime?.othersInside.orEmpty().size
        if (inside >= 2) {
            CallSounds.playJoin(this)
            sayBriefly(getString(R.string.call_joined, name.ifBlank { getString(R.string.call_someone) }))
        }
        refreshGroup()
    }

    /**
     * واحد تاني خرج: بيتقال باسمه، ولو ما فضلش حد تاني بيتقال إن المكالمة قفلت.
     * Somebody else left: said by name, and when nobody is left it says the call ended.
     */
    override fun onPeerLeft(name: String, alone: Boolean) {
        if (isFinishing || isDestroyed) return
        if (uiState.state != CallState.ACCEPTED) return
        val who = name.ifBlank { getString(R.string.call_someone) }
        CallSounds.playLeave(this)
        sayBriefly(getString(if (alone) R.string.call_left_alone else R.string.call_left, who))
        refreshGroup()
    }

    /**
     * leg واحد وقع والمكالمة لسه شغالة: بيتقال اللي حصل، وزرار الرجوع بيبان من [onCanRejoin].
     * One leg dropped and the call is still running: the drop is said, and the way back shows from
     * [onCanRejoin].
     */
    override fun onPeerFailed(name: String) {
        if (isFinishing || isDestroyed) return
        if (uiState.state != CallState.ACCEPTED) return
        say(getString(R.string.call_leg_failed, name.ifBlank { getString(R.string.call_someone) }))
    }

    override fun onCanRejoin(can: Boolean) {
        if (isFinishing || isDestroyed) return
        uiState.canRejoin = can
    }

    /**
     * شاشة «إضافة شخص»: بترجع `RESULT_OK` لما الطلب ينجح، وساعتها بس بنقول إنه اتبعت.
     * The "add a person" screen: it returns RESULT_OK once the request works, and only then do we say
     * it went.
     */
    private val addLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            say(getString(R.string.call_add_sent))
        }
    }

    /** فتح قايمة الإضافة: المكالمة دي، ومن غير اللي فيها. / Opens the add list: this call, minus who is in it. */
    internal fun addPerson() {
        if (uiState.state != CallState.ACCEPTED || callId.isBlank()) return
        val live = runtime ?: return
        addLauncher.launch(CallAddActivity.intent(this, callId, live.participantUids))
    }

    /** الرجوع للمكالمة: نفس المستند، من غير مكالمة جديدة. / Back to the call: same document, no new call. */
    internal fun rejoin() {
        val live = runtime ?: return
        if (uiState.state != CallState.ACCEPTED) return
        live.rejoin()
        uiState.canRejoin = live.canRejoin
    }

    override fun onCallDeclined(by: String) {
        if (uiState.state == CallState.DECLINED) return
        uiState.state = CallState.DECLINED
        uiState.status = getString(R.string.call_declined_by, by.ifBlank { getString(R.string.call_someone) })
        uiState.note = ""
        // الطرف التاني رفض: المستند خلص خلاص، فمفيش كتابة عضو من هنا.
        // The other side declined: the document is already finished, so no member write from here.
        stopVoice(false, markLeft = false)
        CallNotifications.cancel(this)
    }

    override fun onCallEnded() {
        if (uiState.state == CallState.ENDED || uiState.state == CallState.DECLINED) return
        uiState.state = CallState.ENDED
        uiState.status = getString(R.string.call_status_ended)
        uiState.note = ""
        // الطرف التاني قفل: المستند خلص خلاص، فمفيش كتابة عضو من هنا.
        // The other side ended it: the document is already finished, so no member write from here.
        stopVoice(false, markLeft = false)
        CallNotifications.cancel(this)
    }

    /**
     * أندرويد سكّت المايك أو رجّعه. المكالمة بتفضل شغالة والطرف التاني مش سامع حاجة، فالحالة دي
     * بتتقال على طول بدل ما حد يفضل يتكلم لوحده.
     *
     * Android silenced the microphone, or gave it back. The call stays up while the other side hears
     * nothing, so this is said at once instead of leaving somebody talking on their own.
     */
    override fun onMicSilenced(silenced: Boolean) {
        if (isFinishing || isDestroyed) return
        if (uiState.state != CallState.ACCEPTED) return
        if (silenced) {
            say(getString(R.string.call_mic_silenced))
        } else if (uiState.note == getString(R.string.call_mic_silenced)) {
            uiState.note = ""
        }
    }

    private inner class Actions : CallActions {
        override fun onAccept() = accept()
        override fun onDecline() = decline()
        override fun onClose() = close()
        override fun onToggleMute() = toggleMute()
        override fun onToggleSpeaker() = toggleSpeaker()
        override fun onRejoin() = rejoin()
        override fun onAddPerson() = addPerson()
    }

    companion object {
        /** الشاشة دي للمتصل: بترن على حد، ومفيش زرار رد. / This screen is the caller's side. */
        const val EXTRA_AS_CALLER = "asCaller"

        /** اسم اللي المتصل بيرن عليه. / The name the caller is ringing. */
        const val EXTRA_CALLEE_NAME = "calleeName"

        /** معرّف اللي المتصل بيرن عليه، عشان الـleg الأول يتفتح على طول. / The callee's id, so the first leg opens at once. */
        const val EXTRA_CALLEE_UID = "calleeUid"

        /** خادم الترحيل اللي `/call/start` رجّعه، للمتصل. / The relay server `/call/start` returned, for the caller. */
        const val EXTRA_TURN = "turn"

        internal const val REQ_MIC = 7201

        /** محاولات الرفض والوقت بينهم، زي محاولات قفل المكالمة. / Decline attempts and the gap between them, the same as ending a call. */
        private const val DECLINE_TRIES = 3
        private const val DECLINE_RETRY_MS = 4_000L

        /** قد إيه سطر «فلان دخل/خرج» بيفضل معروض قبل ما يختفي. / How long the join/leave line stays on screen. */
        private const val NOTE_VISIBLE_MS = 4_000L

        /**
         * الإعلان بيتسجّل بدل ما يتبعت في التستات. إعلان الـdecor view الحقيقي بيسيب Compose مش
         * قادر يهدى في Robolectric، والتست بيحط هنا بديل وبيشيله بعد ما يخلص.
         *
         * The announcement is recorded instead of sent in tests. The real decor-view announcement
         * leaves Compose unable to go idle under Robolectric, so a test puts a stand-in here and
         * clears it afterwards.
         */
        @JvmStatic
        internal var announceHook: ((String) -> Unit)? = null
    }
}
