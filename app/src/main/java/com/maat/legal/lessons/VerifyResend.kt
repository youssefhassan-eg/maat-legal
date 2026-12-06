package com.maat.legal.lessons

import android.content.Context

/**
 * زرار رابط التفعيل: وقت آخر إرسال محفوظ على الجهاز، ودقيقة انتظار قبل المحاولة التانية.
 * الفايربيز عنده حدايته هو كمان؛ الدقيقة دي بتقول للقارئ ليه مفيش حاجة حصلت بدل ما يضغط ويكتشف.
 *
 * The activation-link button: the time of the last send is kept on the device, with a one-minute
 * wait before another try. Firebase has its own limit too; this one tells the reader why nothing
 * happened instead of letting them press and find out.
 */
object VerifyResend {

    /** ثواني الانتظار بين محاولة وأخرى. / Seconds to wait between one try and the next. */
    const val WAIT_SECONDS = 60

    private fun prefs(c: Context) =
        c.applicationContext.getSharedPreferences("maat_account", Context.MODE_PRIVATE)

    /** وقت آخر إرسال، أو صفر لو ما اتبعتش قبل كده. / The last send time, or zero if none yet. */
    fun lastSentAt(c: Context): Long = prefs(c).getLong("verify_sent_at", 0L)

    /** يسجّل إن الرابط اتبعت دلوقتي. / Records that the link was just sent. */
    fun noteSent(c: Context, now: Long = System.currentTimeMillis()) {
        prefs(c).edit().putLong("verify_sent_at", now).apply()
    }

    /** الثواني الباقية قبل المحاولة التانية، وصفر لما يكون مسموح. / Seconds left, or zero when allowed. */
    fun secondsToWait(c: Context, now: Long = System.currentTimeMillis()): Int {
        val passed = ((now - lastSentAt(c)) / 1000L).toInt()
        return if (passed >= WAIT_SECONDS) 0 else WAIT_SECONDS - passed
    }
}
