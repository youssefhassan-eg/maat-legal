package com.maat.legal

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.maat.legal.ui.SessionGuard
import dagger.hilt.android.HiltAndroidApp

/**
 * نقطة بداية التطبيق، وHilt بيبني منها الرسم اللي كل الشاشات بتاخد منه اعتمادياتها.
 * Installs the crash log before any screen exists, so a crash during launch is written down too.
 *
 * The app's starting point, and the Hilt graph every screen takes its dependencies from is built
 * from it.
 */
@HiltAndroidApp
class MaatApp : Application() {
    private var started = 0

    override fun onCreate() {
        // في نسخة التطوير بس: الشغل التقيل على الخيط الرئيسي والتسريبات بتتكتب في السجل بدل ما تعدي
        // صامتة. نسخة الإصدار مابتشغّلش السطر ده خالص.
        // Debug builds only: heavy main-thread work and leaks are written to the log instead of slipping
        // by silently. A release build never runs this line.
        if (BuildConfig.DEBUG) com.maat.legal.util.StrictModeSetup.install()
        // المنهج بيتفك في الخلفية مرة واحدة، فالشاشات اللي بتقراه في الرسم مابتقراش ملف على الخيط
        // الرئيسي. قبل كده كان كل نداء بيقرا `lessons/curriculum.json` ويفك الـJSON من جديد.
        // The curriculum is parsed once in the background, so the screens that read it while drawing
        // do not read a file on the main thread. Every call used to read `lessons/curriculum.json`
        // and parse the JSON again.
        com.maat.legal.lessons.LessonRepository.warm(this)
        // App Check قبل أي استخدام لـFirebase، في الإصدار كمان مش الـdebug بس. توكن فاضي معناه
        // مفيش تثبيت ومفيش انتظار، والتطبيق بيكمل عادي.
        // App Check before any Firebase use, in release as well, not only debug. An empty token means
        // no install and no waiting, and the app carries on.
        com.maat.legal.ai.AppCheckSetup.install()
        // السياق بيتظبط هنا عشان سطر رفض App Check يتكتب في «سجل الأخطاء» من غير ما الكلاس يشيل Context.
        // The context is set here so the App Check rejection line can reach "سجل الأخطاء" without the class holding a Context.
        com.maat.legal.ai.AppCheckSetup.bind(this)
        SessionGuard.enabled = SessionGuard.goesHome(this)
        super.onCreate()
        // تقارير الكراش: كراشات بس، ومن غير أي بيانات شخصية. DSN فاضي معناه مفيش أي إرسال خالص.
        // Crash reports: crashes only, with no personal data. An empty DSN means nothing is sent at all.
        com.maat.legal.crash.CrashReports.start(this)
        com.maat.legal.util.ErrorLog.install(this)
        // سطر تشخيص App Check بيتكتب في «سجل الأخطاء» مرة واحدة عند كل بدء، عشان اللي بيستخدم
        // قارئ الشاشة يقرا حالة التثبيت وأول أربع حروف وآخر أربع من التوكن من غير كمبيوتر ولا logcat.
        // The App Check diagnosis goes into "سجل الأخطاء" once per start, so a screen-reader user can
        // read the install state and the token's first and last four characters without a computer or logcat.
        try {
            com.maat.legal.ai.AppCheckSetup.diagnosticLines().forEach {
                com.maat.legal.util.ErrorLog.note(this, "appcheck", it)
            }
        } catch (e: Throwable) {
            // سطر تشخيص App Check اتكتب بالفعل في محاولات سابقة، وفشله مايمنعش فتح التطبيق.
            // The App Check diagnosis line already tried; failing to write it must not stop startup.
        }
        // مكالمة سابها التطبيق لما اتقفل بالعافية: بتتقفل في المستند أول ما التطبيق يفتح، فالطرفين
        // مايفضلوش معلّقين في مكالمة خلصت.
        // A call the app left behind when it was killed outright: it is ended in the document the first
        // time the app opens, so neither side is left stuck inside a call that is over.
        try {
            com.maat.legal.calls.CallRuntime.settleStale(this)
        } catch (e: Throwable) {
            // تنضيف مكالمة سابقة على الشبكة؛ لو فشل، أول مكالمة جديدة بتحاول تاني.
            // Settling a stale call over the network; a failure here is retried on the next call.
        }
        // التسجيلات بتتمسح بعد ثلاثين يوم من تاريخ التسجيل، والمسح بيشتغل عند فتح التطبيق مش بمؤقت في الخلفية.
        // Recordings expire thirty days after they were recorded; the sweep runs at app open, not on a background timer.
        Thread {
            try { com.maat.legal.record.RecordingStore.pruneExpired(this) }
            catch (e: Throwable) { com.maat.legal.util.ErrorLog.record(this, "rec_expiry", e) }
        }.start()
        // The app counts as "in the background" only when no screen of it is started.
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                if (started == 0) SessionGuard.appCameToForeground()
                started++
            }
            override fun onActivityStopped(activity: Activity) {
                if (started > 0) started--
                // A rotation stops and restarts a screen; only a real stop starts the clock.
                if (started == 0 && !activity.isChangingConfigurations) SessionGuard.appWentToBackground()
            }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }
}
