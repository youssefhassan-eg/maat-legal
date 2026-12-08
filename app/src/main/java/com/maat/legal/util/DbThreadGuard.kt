package com.maat.legal.util

import android.os.Looper

/**
 * حارس خيط قاعدة البيانات: لما يتقفل، أي قراءة أو كتابة على الخيط الرئيسي بترمي استثناء بدل ما
 * تسيب الشاشة تتجمّد. مقفول في التطبيق العادي، وبيتقفل في اختبار القبول بس، عشان أي مسار جديد
 * بيرجع يقرا القاعدة على الخيط الرئيسي يقع في الـCI بدل ما يوصل للمستخدم.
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
