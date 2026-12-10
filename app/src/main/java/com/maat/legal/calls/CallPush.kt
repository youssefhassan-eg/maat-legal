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
        val invite = CallInvite.fromData(data) ?: run {
            // إشعار نوعه `call` وما اتفهمش: بيتسجل بمعرّف المكالمة، وإلا بيضيع في صمت ومحدش يعرف
            // إنه وصل ولا ليه. الرسالة اللي مش مكالمة مابتتسجلش هنا خالص.
            // A push of type `call` that was not understood is recorded with its call id, otherwise it
            // disappears silently and nobody knows it arrived. A message that is not a call is not
            // recorded here at all.
            if (data["type"].orEmpty().trim() == "call") CallDiagnostics.pushUnreadable(context, data)
            return false
        }
        CallNotifications.showIncoming(context, invite, line(context, invite))
        // الرنة بتبدأ من هنا، مش من الشاشة: الإشعار ممكن يوصل والتليفون مقفول، والرنة لازم تسمع
        // قبل ما حد يفتح حاجة.
        // The ring starts here, not from the screen: the notification can arrive with the phone locked,
        // and the ring has to be heard before anybody opens anything.
        IncomingRing.start(context)
        return true
    }

    /**
     * اللي بيتقري في الإشعار: «من فلان · معلم»، وللمكالمة الجماعية «مكالمة جماعية من فلان · معلم،
     * ومعاكم فلانة».
     *
     * What the notification reads: "from X · teacher", and for a group call "a group call from X ·
     * teacher, with Y".
     */
    fun line(context: Context, invite: CallInvite): String {
        val name = invite.callerName.ifBlank { context.getString(R.string.call_someone) }
        val who = name + " · " + roleLabel(context, invite.callerRole)
        // اللي بيتضاف بيعرف من السطر ده إنها جماعية، ومين اللي جوه معاه.
        // Whoever is added learns from this line that it is a group call, and who is already inside.
        if (invite.group) {
            val with = invite.withName.ifBlank { context.getString(R.string.call_someone) }
            return context.getString(R.string.call_group_from, who, with)
        }
        return context.getString(R.string.call_from, who)
    }

    /** اسم الدور بالعربي أو الإنجليزي حسب لغة التطبيق. / The role name in the app's language. */
    fun roleLabel(context: Context, role: String): String = when (role) {
        CallInvite.ROLE_TEACHER -> context.getString(R.string.call_role_teacher)
        CallInvite.ROLE_GRADUATE -> context.getString(R.string.call_role_graduate)
        else -> context.getString(R.string.call_role_student)
    }
}
