package com.maat.legal.ui

import android.content.Context
import android.content.Intent
import com.maat.legal.R
import com.maat.legal.calls.CallApi
import com.maat.legal.calls.CallLog
import com.maat.legal.calls.CallNotifications
import com.maat.legal.calls.TurnConfig

/**
 * بدء مكالمة من أي شاشة: شاشة المتصل، وصياغة الخطأ، وزرار المكالمة المعلّقة.
 * الكلام واحد في شاشة الزمايل وشاشة المحادثة، عشان اللي بيسمع ما يسمعش سببين مختلفين لنفس العطل.
 *
 * Starting a call from any screen: the caller's screen, the wording of a failure, and the button for
 * a call that is still running. The words are the same in the classmates screen and in a
 * conversation, so one fault is never heard as two different things.
 */
internal object CallStart {

    /** أكواد أعطال الشبكة الحقيقية بس؛ غيرها بيتقال بكوده من غير كلمة «مفيش إنترنت». */
    /** The codes of real network faults only; anything else is said with its code, never as "no internet". */
    private val NETWORK_CODES = setOf("net_dns", "net_timeout", "net_connect")

    /**
     * شاشة المتصل: معرّف المكالمة، واسم اللي بيرن عليه، وخادم الترحيل لو رجع مع المكالمة، ومعرّفه هو
     * كمان عشان الـleg الأول يتفتح عليه على طول من غير ما يستنى المستند.
     *
     * The caller's screen: the call id, the callee's name, the relay server when the call came back
     * with one, and the callee's id too so the first leg opens on it at once without waiting for the
     * document.
     */
    fun screen(
        context: Context,
        callId: String,
        calleeName: String,
        turn: TurnConfig?,
        calleeUid: String = ""
    ): Intent {
        val open = Intent(context, CallActivity::class.java)
            .putExtra(CallActivity.EXTRA_AS_CALLER, true)
            .putExtra(CallNotifications.EXTRA_CALL_ID, callId)
            .putExtra(CallActivity.EXTRA_CALLEE_NAME, calleeName)
            .putExtra(CallActivity.EXTRA_CALLEE_UID, calleeUid)
        if (turn != null) open.putExtra(CallActivity.EXTRA_TURN, TurnConfig.toJson(turn))
        return open
    }

    /**
     * اللي المستخدم بيسمعه لما المكالمة ماتبدأش: رسالة الـWorker العربية زي ما هي، ولو مفيش رسالة
     * (الشبكة وقعت مثلًا) بنقول السبب بكود قصير.
     *
     * What the user hears when the call does not start: the Worker's own Arabic line, and when there
     * is no line at all (the network dropped, for instance) the reason in a short code.
     */
    fun message(context: Context, error: Throwable): String {
        val failure = CallApi.classify(error)
        if (failure.messageAr.isNotBlank()) return failure.messageAr
        return when {
            failure.code == "no_endpoint" -> context.getString(R.string.call_no_endpoint)
            failure.code == "no_token" -> context.getString(R.string.call_need_account)
            failure.code in NETWORK_CODES -> context.getString(R.string.call_start_offline, failure.code)
            else -> context.getString(R.string.call_start_failed, failure.code)
        }
    }

    /**
     * المكالمة اللي ماتبدأتش بسبب مكالمة تانية شغالة: الـWorker بيرد بكود conflict، وساعتها بس
     * الزرار اللي بيفتح المكالمة المعلّقة بيبان — وبيبان لو الجهاز عارف آخر مكالمة عملها.
     *
     * The call that did not start because another call is running: the Worker answers with the code
     * conflict, and only then does the button that opens the stuck call appear — and only when this
     * device knows the last call it made.
     */
    fun isStuck(context: Context, error: Throwable): Boolean {
        val failure = CallApi.classify(error)
        return failure.code == "conflict" && CallLog.last(context) != null
    }
}
