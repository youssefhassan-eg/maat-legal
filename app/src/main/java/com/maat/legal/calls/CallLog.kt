package com.maat.legal.calls

import android.content.Context

/**
 * آخر مكالمة اتعملت على الجهاز، محفوظة بره العملية. التطبيق اللي بيتقفل بالعافية بيسيب مكالمة مفتوحة
 * في المستند، وأول ما يفتح تاني لازم يبقى عارف معرّفها عشان يقفلها، بدل ما هو والطرف التاني يفضلوا
 * معلّقين في مكالمة خلصت.
 *
 * The last call this device made or answered, kept outside the process. An app killed outright
 * leaves a call open in the document, and the next start has to know its id to end it, instead of
 * leaving both sides stuck inside a call that is over.
 */
object CallLog {

    /** مكالمة محفوظة: معرّفها، واتجاهها، واسم الطرف التاني، ووقت حفظها. */
    /** A remembered call: its id, its direction, the other side's name, and when it was saved. */
    data class Entry(
        val callId: String,
        val outgoing: Boolean,
        val peerName: String,
        val at: Long,
        /**
         * القفل اتجرّب ومسابش: الكتابة فشلت، فالمكالمة محفوظة عشان أول فتحة بعدها تقفلها.
         * The end was tried and did not land: the write failed, so the call stays remembered for the
         * next start to end it.
         */
        val pendingEnd: Boolean = false
    )

    private const val FILE = "maat_last_call"
    private const val KEY_ID = "callId"
    private const val KEY_OUTGOING = "outgoing"
    private const val KEY_PEER = "peer"
    private const val KEY_AT = "at"
    private const val KEY_PENDING_END = "pending_end"

    /** الاختبار بيحط بديل هنا بدل التخزين. / Tests put a stand-in here instead of the store. */
    @Volatile
    var storeOverride: MutableMap<String, Entry>? = null

    /** بتفتكر المكالمة اللي بتبدأ دلوقتي. / Remembers the call that is starting now. */
    fun remember(context: Context, callId: String, outgoing: Boolean, peerName: String) {
        if (callId.isBlank()) return
        val entry = Entry(callId, outgoing, peerName, System.currentTimeMillis())
        val standIn = storeOverride
        if (standIn != null) {
            standIn["last"] = entry
            return
        }
        try {
            prefs(context).edit()
                .putString(KEY_ID, entry.callId)
                .putBoolean(KEY_OUTGOING, entry.outgoing)
                .putString(KEY_PEER, entry.peerName)
                .putLong(KEY_AT, entry.at)
                .putBoolean(KEY_PENDING_END, entry.pendingEnd)
                .apply()
        } catch (e: Throwable) {
            // حفظ آخر مكالمة في التفضيلات: لو فشل، مفيش استكمال بعد إعادة التشغيل، والمكالمة نفسها شغالة.
            // Saving the last call to preferences: a failure only loses the resume, the call itself goes on.
        }
    }

    /** بتنسى المكالمة: خلصت أو اتقفلت. / Forgets the call: it is over or was ended. */
    fun forget(context: Context) {
        val standIn = storeOverride
        if (standIn != null) {
            standIn.remove("last")
            return
        }
        try {
            prefs(context).edit()
                .remove(KEY_ID)
                .remove(KEY_OUTGOING)
                .remove(KEY_PEER)
                .remove(KEY_AT)
                .remove(KEY_PENDING_END)
                .apply()
        } catch (e: Throwable) {
            // مسح آخر مكالمة من التفضيلات: لو فشل، السطر القديم بيفضل ومابيضرش.
            // Clearing the last call from preferences: a failure leaves the old row, which does no harm.
        }
    }

    /** آخر مكالمة محفوظة، أو null لو مفيش. / The last remembered call, or null when there is none. */
    fun last(context: Context): Entry? {
        val standIn = storeOverride
        if (standIn != null) return standIn["last"]
        return try {
            val p = prefs(context)
            val id = p.getString(KEY_ID, "").orEmpty()
            if (id.isBlank()) {
                null
            } else {
                Entry(
                    callId = id,
                    outgoing = p.getBoolean(KEY_OUTGOING, false),
                    peerName = p.getString(KEY_PEER, "").orEmpty(),
                    at = p.getLong(KEY_AT, 0L),
                    pendingEnd = p.getBoolean(KEY_PENDING_END, false)
                )
            }
        } catch (e: Throwable) {
            null
        }
    }

    /**
     * المكالمة المحفوظة بتتعلّم إن قفلها مابوصلش، فبتفضل محفوظة لحد ما تقفل فعلًا. من غير كده
     * المستند بيفضل مفتوح على السيرفر والجهاز نسي المكالمة، فمفيش حاجة تقفلها ومفيش زرار يفتحها.
     *
     * The remembered call is marked as having an end that did not land, so it stays remembered until
     * it is really closed. Without this the document stays open on the server while the device has
     * forgotten the call: nothing closes it and no button opens it.
     */
    fun keepPendingEnd(context: Context) {
        val last = last(context) ?: return
        remember(context, last.callId, last.outgoing, last.peerName)
        val standIn = storeOverride
        if (standIn != null) {
            standIn["last"] = last.copy(pendingEnd = true)
            return
        }
        try {
            prefs(context).edit().putBoolean(KEY_PENDING_END, true).apply()
        } catch (e: Throwable) {
            // تعليم المكالمة إنها مستنية تقفيل: لو فشل، القفيل بيحصل في المستند زي ما هو.
            // Marking the call as waiting to end: if it fails, the end still happens in the document.
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
