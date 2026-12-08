package com.maat.legal.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.google.firebase.auth.FirebaseAuth
import com.maat.legal.R
import com.maat.legal.calls.CallAction
import com.maat.legal.calls.CallApi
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
 */
class CallActivity : BaseActivity() {

    internal lateinit var uiState: CallUiState
    internal lateinit var actions: CallActions

    /** المكالمة اللي الشاشة فتحت عشانها، أو null لو الـIntent مش ناقص. / The call this screen is about. */
    internal var invite: CallInvite? = null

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
        title = getString(R.string.call_incoming_title)
        uiState = CallUiState(
            title = getString(R.string.call_incoming_title),
            callerLine = "",
            acceptLabel = getString(R.string.call_accept),
            acceptHint = getString(R.string.call_accept_hint),
            declineLabel = getString(R.string.call_decline),
            declineHint = getString(R.string.call_decline_hint),
            closeLabel = getString(R.string.call_close),
            closeHint = getString(R.string.call_close_hint)
        )
        actions = Actions()
        setScreenContent { CallScreen(uiState, actions) }
        CallNotifications.cancel(this)

        invite = inviteFrom(intent)
        val call = invite
        if (call == null) {
            uiState.state = CallState.FAILED
            uiState.status = getString(R.string.call_status_failed)
        } else {
            uiState.callerLine = CallPush.line(this, call)
            uiState.status = getString(R.string.call_status_ringing)
        }
        handleAction(intent?.action)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (invite == null) {
            invite = inviteFrom(intent)
            invite?.let { uiState.callerLine = CallPush.line(this, it) }
        }
        handleAction(intent.action)
    }

    override fun onDestroy() {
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

    /** رفض أو قفل. / Decline or close. */
    internal fun decline() {
        if (!CallTransitions.canDecline(uiState.state)) {
            finish()
            return
        }
        val next = CallTransitions.next(uiState.state, CallAction.DECLINE) ?: CallState.DECLINED
        uiState.state = next
        // الرفض قبل الرد حاجة، وقفل مكالمة بدأت حاجة تانية: القارئ بيسمع اللي حصل فعلًا.
        // Declining before answering is one thing, closing a call that started is another: the
        // reader hears what actually happened.
        uiState.status = getString(
            if (next == CallState.ENDED) R.string.call_status_ended else R.string.call_status_declined
        )
        uiState.note = ""
        CallNotifications.cancel(this)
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

    private inner class Actions : CallActions {
        override fun onAccept() = accept()
        override fun onDecline() = decline()
        override fun onClose() = finish()
    }
}
