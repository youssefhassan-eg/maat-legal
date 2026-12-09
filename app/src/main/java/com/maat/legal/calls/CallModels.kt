package com.maat.legal.calls

/**
 * حالات المكالمة الجاية والأفعال اللي بتتاح فيها. الملف ده مافيهوش أي حاجة من أندرويد، فالانتقالات
 * بتتجرّب لوحدها من غير شاشة ولا جهاز.
 *
 * The states of an incoming call and the actions each one allows. Nothing here touches Android, so
 * the transitions are tested on their own without a screen or a device.
 */
enum class CallState {
    /** بترن ومحدش رد لسه. / Ringing, nobody has answered yet. */
    RINGING,

    /** الرد اتبعت للسيرفر وبنسيب التوكن. / The answer went to the server and we are waiting. */
    ANSWERING,

    /** السيرفر قبل الرد. / The server accepted the answer. */
    ACCEPTED,

    /** اترفضت. / Declined. */
    DECLINED,

    /** قفلت. / Ended. */
    ENDED,

    /** مقدرتش تبدأ. / Could not start. */
    FAILED
}

/** الأفعال اللي المستخدم بيعملها، أو اللي بتحصل من غير إيده. / What the person does, or what happens on its own. */
enum class CallAction {
    ACCEPT,
    DECLINE,
    TIMEOUT,
    FAILED
}

object CallTransitions {

    /** الرد متاح وهو بترن بس. / Accept is open only while it rings. */
    fun canAccept(state: CallState): Boolean = state == CallState.RINGING

    /**
     * الرفض متاح وهو بترن بس. بعد القبول مفيش رفض: المكالمة بدأت، واللي فاضل هو قفلها.
     * Decline is open only while it rings. After acceptance there is no decline: the call has started,
     * and what is left is ending it.
     */
    fun canDecline(state: CallState): Boolean = state == CallState.RINGING

    /**
     * الحالة اللي بعد الفعل، أو null لو الفعل مش مسموح في الحالة دي. null معناه «متعملش حاجة»،
     * مش «اعمل حاجة تانية».
     *
     * The state after the action, or null when the action is not allowed in this state. null means
     * "do nothing", not "do something else".
     */
    fun next(state: CallState, action: CallAction): CallState? = when (state) {
        CallState.RINGING -> when (action) {
            CallAction.ACCEPT -> CallState.ANSWERING
            CallAction.DECLINE -> CallState.DECLINED
            CallAction.TIMEOUT -> CallState.ENDED
            CallAction.FAILED -> CallState.FAILED
        }
        CallState.ANSWERING -> when (action) {
            CallAction.DECLINE -> CallState.DECLINED
            CallAction.TIMEOUT -> CallState.FAILED
            CallAction.FAILED -> CallState.FAILED
            CallAction.ACCEPT -> null
        }
        CallState.ACCEPTED -> when (action) {
            CallAction.DECLINE -> CallState.ENDED
            CallAction.TIMEOUT -> CallState.ENDED
            CallAction.FAILED -> CallState.FAILED
            CallAction.ACCEPT -> null
        }
        CallState.DECLINED, CallState.ENDED, CallState.FAILED -> null
    }

    /** المكالمة خلصت؟ / Is the call over? */
    fun isFinished(state: CallState): Boolean =
        state == CallState.DECLINED || state == CallState.ENDED || state == CallState.FAILED
}

/**
 * المكالمة الجاية زي ما وصلت من السيرفر: رقمها، ومين بيتصل، واسمه، ودوره.
 * The incoming call as it arrived from the server: its id, who is calling, their name and role.
 */
data class CallInvite(
    val callId: String,
    val fromUid: String,
    val callerName: String,
    val callerRole: String
) {
    companion object {
        /** الدور زي ما التطبيق بيقوله: teacher أو student أو graduate. / The role as the app says it. */
        const val ROLE_TEACHER = "teacher"
        const val ROLE_STUDENT = "student"
        const val ROLE_GRADUATE = "graduate"

        /**
         * رسالة FCM لبيانات المكالمة → [CallInvite]، أو null لو الرسالة مش مكالمة أو ناقصة.
         * A call data message → [CallInvite], or null when the message is not a call or is incomplete.
         */
        fun fromData(data: Map<String, String>): CallInvite? {
            if (data["type"] != "call") return null
            val callId = data["callId"].orEmpty().trim()
            val fromUid = data["fromUid"].orEmpty().trim()
            if (callId.isEmpty() || fromUid.isEmpty()) return null
            if (callId.length > 128 || callId.contains("/")) return null
            val role = data["callerRole"].orEmpty().trim()
            return CallInvite(
                callId = callId,
                fromUid = fromUid,
                callerName = data["callerName"].orEmpty().trim(),
                callerRole = when (role) {
                    ROLE_TEACHER, ROLE_STUDENT, ROLE_GRADUATE -> role
                    else -> ROLE_STUDENT
                }
            )
        }
    }
}
