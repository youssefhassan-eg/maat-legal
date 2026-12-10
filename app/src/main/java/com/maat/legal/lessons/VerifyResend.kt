package com.maat.legal.lessons

import android.content.Context

/**
 * زرار رابط التفعيل: وقت آخر إرسال محفوظ على الجهاز، ودقيقة انتظار قبل المحاولة التانية.
 * الفايربيز عنده حدايته هو كمان؛ الدقيقة دي بتقول للقارئ ليه مفيش حاجة حصلت بدل ما يضغط ويكتشف.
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

    /**
     * الثواني الباقية قبل المحاولة التانية، وصفر لما يكون مسموح.
     *
     * ساعة الجهاز ممكن ترجع لورا (المستخدم بيغيّر الوقت، أو توقيت الشبكة بيتصحّح)، وساعتها الفرق
     * بيطلع سالب، والطرح من [WAIT_SECONDS] كان بيدي رقم ضخم يقفل الزرار. والتحويل لـInt كان ممكن
     * يزوّد فوق حده لو الفرق كبير. الحساب هنا كله Long، والتحويل لـInt بيحصل بس والناتج بين صفر
     * و[WAIT_SECONDS]، فمفيش سالب ومفيش Overflow.
     *
     * Seconds left, or zero when allowed. The device clock can move backwards (the user changes the
     * time, or the network time corrects it); the difference then comes out negative, and subtracting
     * it from [WAIT_SECONDS] used to hand back a huge number that locked the button. The Int cast
     * could also overflow on a large difference. The arithmetic is Long throughout, and the result is
     * cast only while it sits between zero and [WAIT_SECONDS], so there is no negative and no
     * overflow.
     */
    fun secondsToWait(c: Context, now: Long = System.currentTimeMillis()): Int {
        val last = lastSentAt(c)
        if (last <= 0L) return 0
        val passed = (now - last) / 1000L
        return if (passed < 0L || passed >= WAIT_SECONDS.toLong()) 0 else (WAIT_SECONDS - passed).toInt()
    }
}
