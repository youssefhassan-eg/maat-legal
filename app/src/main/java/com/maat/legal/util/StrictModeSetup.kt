package com.maat.legal.util

import android.os.StrictMode

/**
 * بوابة StrictMode لنسخة التطوير بس: أي قراءة أو كتابة على الخيط الرئيسي، أو مؤشر ملف اتقفل ناقص،
 * أو Activity اتسرب، بتتكتب في logcat بدل ما تعدي صامتة.
 *
 * StrictMode for debug builds only: any disk or network read on the main thread, a closable left
 * open, or a leaked Activity is written to logcat instead of slipping by silently.
 *
 * العقوبة سجل بس مش انهيار: التطبيق بيشتغل على أجهزة الطلبة، وانهيار عند المستخدم عشان تحذير
 * أداء أسوأ من التحذير نفسه. الحاجات اللي بتتصلح بتتصلح، والباقي بيبان في السجل.
 * The penalty is a log line, never a crash: the app runs on students' phones, and crashing on a
 * performance warning is worse than the warning. What gets fixed gets fixed; the rest stays visible.
 */
object StrictModeSetup {

    /** بتركّب مرة واحدة عند بدء العملية. / Installed once, at the start of the process. */
    fun install() {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectAll()
                .penaltyLog()
                .build()
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectAll()
                .penaltyLog()
                .build()
        )
    }
}
