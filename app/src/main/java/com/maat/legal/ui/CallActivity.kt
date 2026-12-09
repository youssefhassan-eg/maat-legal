package com.maat.legal.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.google.firebase.auth.FirebaseAuth
import com.maat.legal.R
import com.maat.legal.calls.CallApi
import com.maat.legal.calls.CallDoc
import com.maat.legal.calls.CallDocs
import com.maat.legal.calls.CallFailure
import com.maat.legal.calls.CallInvite
import com.maat.legal.calls.CallNotifications
import com.maat.legal.calls.CallPush
import com.maat.legal.calls.CallState
import com.maat.legal.calls.CallTransitions
import com.maat.legal.ui.compose.CallActions
import com.maat.legal.ui.compose.CallScreen
import com.maat.legal.ui.compose.CallUiState
import com.maat.legal.util.AppExecutors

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
            outgoing = outgoing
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
            uiState.status = getString(R.string.call_status_ringing)
        }
        startWatching()
        handleAction(intent?.action)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (invite == null) {
            invite = inviteFrom(intent)
            invite?.let { uiState.callerLine = CallPush.line(this, it) }
            startWatching()
        }
        handleAction(intent.action)
    }

    override fun onDestroy() {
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
        uiState.state = CallState.ANSWERING
        uiState.status = getString(R.string.call_status_answering)
        uiState.note = ""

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
                AppExecutors.networkIO.execute { finishAnswer(CallApi.answer(token, call.callId)) }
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
    private fun finishAnswer(result: Result<Unit>) {
        AppExecutors.main {
            if (isFinishing || isDestroyed) return@main
            result.fold(
                onSuccess = {
                    uiState.state = CallState.ACCEPTED
                    uiState.status = getString(R.string.call_status_accepted)
                    // الصوت لسه مش في البناء ده: الشاشة بتقولها بصراحة بدل ما تدّعي إن فيه مكالمة.
                    // Audio is not in this build: the screen says so instead of pretending there is a call.
                    uiState.note = getString(R.string.call_audio_not_ready)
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
        val mine = currentUid()
        val iAmCaller = mine.isNotEmpty() && doc.callerUid == mine
        when (doc.status) {
            CallDoc.DECLINED -> {
                if (iAmCaller && uiState.state != CallState.DECLINED) {
                    uiState.state = CallState.DECLINED
                    val who = doc.calleeName.ifBlank { getString(R.string.call_someone) }
                    uiState.status = getString(R.string.call_declined_by, who)
                    uiState.note = ""
                    CallNotifications.cancel(this)
                }
            }
            CallDoc.ENDED -> {
                if (uiState.state != CallState.ENDED && uiState.state != CallState.DECLINED) {
                    uiState.state = CallState.ENDED
                    uiState.status = getString(R.string.call_status_ended)
                    uiState.note = ""
                    CallNotifications.cancel(this)
                }
            }
            CallDoc.ACCEPTED -> {
                if (uiState.state == CallState.RINGING) {
                    uiState.state = CallState.ACCEPTED
                    uiState.status = getString(R.string.call_status_accepted)
                    uiState.note = getString(R.string.call_audio_not_ready)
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
        finish()
    }

    private inner class Actions : CallActions {
        override fun onAccept() = accept()
        override fun onDecline() = decline()
        override fun onClose() = close()
    }

    companion object {
        /** الشاشة دي للمتصل: بترن على حد، ومفيش زرار رد. / This screen is the caller's side. */
        const val EXTRA_AS_CALLER = "asCaller"

        /** اسم اللي المتصل بيرن عليه. / The name the caller is ringing. */
        const val EXTRA_CALLEE_NAME = "calleeName"
    }
}
