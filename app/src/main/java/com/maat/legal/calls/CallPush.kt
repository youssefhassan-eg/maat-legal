package com.maat.legal.calls

import android.content.Context
import com.maat.legal.R

/**
 * رسالة FCM من نوع `call` → إشعار مكالمة جاية. الملف ده هو اللي `UpdateMessagingService` بينده
 * عليه في أول `onMessageReceived`، فالتحديثات القديمة مابتتأثرش.
 *
 * A `call` FCM message → an incoming call notification. `UpdateMessagingService` calls this first in
 * `onMessageReceived`, so the older update messages are untouched.
 */
object CallPush {

    /**
     * يعالج الرسالة، ويرجع true لو كانت مكالمة واتعمل لها إشعار. أي رسالة تانية بترجع false
     * وبتكمل على المسار القديم.
     *
     * Handles the message and returns true when it was a call and a notification went out. Anything
     * else returns false and continues on the old path.
     */
    fun handle(context: Context, data: Map<String, String>): Boolean {
        val invite = CallInvite.fromData(data) ?: return false
        CallNotifications.showIncoming(context, invite, line(context, invite))
        return true
    }

    /** اللي بيتقري في الإشعار: «من فلان · معلم». / What the notification reads: "from X · teacher". */
    fun line(context: Context, invite: CallInvite): String {
        val name = invite.callerName.ifBlank { context.getString(R.string.call_someone) }
        return context.getString(R.string.call_from, name + " · " + roleLabel(context, invite.callerRole))
    }

    /** اسم الدور بالعربي أو الإنجليزي حسب لغة التطبيق. / The role name in the app's language. */
    fun roleLabel(context: Context, role: String): String = when (role) {
        CallInvite.ROLE_TEACHER -> context.getString(R.string.call_role_teacher)
        CallInvite.ROLE_GRADUATE -> context.getString(R.string.call_role_graduate)
        else -> context.getString(R.string.call_role_student)
    }
}
