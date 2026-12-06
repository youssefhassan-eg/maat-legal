package com.maat.legal.util

import android.os.Looper

/**
 * حارس خيط قاعدة البيانات: لما يتقفل، أي قراءة أو كتابة على الخيط الرئيسي بترمي استثناء بدل ما
 * تسيب الشاشة تتجمّد. مقفول في التطبيق العادي، وبيتقفل في اختبار القبول بس، عشان أي مسار جديد
 * بيرجع يقرا القاعدة على الخيط الرئيسي يقع في الـCI بدل ما يوصل للمستخدم.
 *
 * The database thread guard: when it is on, any read or write on the main thread throws instead of
 * leaving the screen frozen. It is off in the ordinary app and turned on only by the acceptance
 * test, so any new path that reads the database on the main thread falls in CI instead of reaching
 * the user.
 */
object DbThreadGuard {
    @Volatile
    var enforce: Boolean = false

    fun check() {
        if (!enforce) return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            throw IllegalStateException(
                "قاعدة البيانات اتقرأت أو اتكتبت على الخيط الرئيسي. حط الشغل على AppExecutors.diskIO."
            )
        }
    }
}
