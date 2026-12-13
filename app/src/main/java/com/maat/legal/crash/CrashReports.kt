package com.maat.legal.crash

import android.content.Context
import android.os.Build
import com.maat.legal.BuildConfig
import io.sentry.SentryEvent
import io.sentry.SentryOptions
import io.sentry.android.core.SentryAndroid
import io.sentry.android.core.SentryAndroidOptions

/**
 * تقارير الكراش في ماعت: كراشات بس، بأقل تكلفة ممكنة على الجهاز، ومن غير أي بيانات شخصية.
 *
 * اللي مقفول عن قصد: قياس الأداء والبروفايلات (معالج وبطارية)، والجلسات (طلبات زيادة)، وحارس الـANR
 * (خيط بيصحى لوحده)، والـNDK (مكتبات أصلية في الرام والتخزين)، والـbreadcrumbs (بتتخزن في الرام)،
 * ولقطات الشاشة وشجرة الواجهة (وقت وذاكرة، وممكن تشيل محتوى المستخدم). اللي شغال حاجة واحدة: مقبض
 * الاستثناءات اللي مش متعالجة، فالتطبيق اللي بيقع بيتكتب اسم الاستثناء ومكانه بس.
 *
 * Crash reports in Maat: crashes only, at the lowest cost the device can pay, and with no personal data.
 *
 * Turned off on purpose: performance tracing and profiles (processor and battery), sessions (extra
 * requests), the ANR watchdog (a thread of its own), the NDK (native libraries in memory and storage),
 * breadcrumbs (kept in memory), and screenshots and view hierarchy (time and memory, and they can
 * carry the user's content). What is on is one thing: the uncaught-exception handler, so a crash
 * writes down the exception's name and where it happened, and nothing else.
 */
object CrashReports {

    /**
     * بيشغّل التقارير لو فيه DSN. DSN فاضي معناه مفيش أي إرسال ومفيش أي شغل: مش بنهيّئ حاجة أصلًا.
     *
     * Starts the reports when there is a DSN. An empty DSN means nothing is sent and nothing runs: no
     * initialisation at all.
     */
    fun start(
        app: Context,
        dsn: String = BuildConfig.SENTRY_DSN,
        isDebug: Boolean = BuildConfig.DEBUG,
        force: Boolean = false
    ) {
        if (dsn.isBlank()) return
        // تشغيل التستات بيشغّل نفس التطبيق بنفس الـonCreate، ومفيش داعي كل تست يفتح تقارير ويبعت
        // للمشروع. الفحص ده بيقفلها في التستات بس، والفحص الحقيقي بيتفوّق بـforce.
        // A test run starts the same app through the same onCreate, and there is no reason for every
        // test to open the reports and send to the project. This check closes them in tests only, and
        // the end-to-end check overrides it with force.
        if (!force && Build.FINGERPRINT.startsWith("robolectric")) return
        try {
            SentryAndroid.init(app) { options -> apply(options, dsn, isDebug) }
        } catch (e: Throwable) {
            // التهيئة نفسها مابتوقعش التطبيق: لو Sentry مش قادر يشتغل، ماعت بيكمل من غيره.
            // Initialisation never brings the app down: when Sentry cannot start, Maat carries on without it.
        }
    }

    /** الإعدادات نفسها، منفصلة عشان تتفحص في تست من غير شبكة ولا سياق. */
    /** The options themselves, kept apart so a test can check them with no network and no context. */
    internal fun apply(options: SentryAndroidOptions, dsn: String, isDebug: Boolean) {
        options.dsn = dsn
        options.environment = if (isDebug) "debug" else "release"
        options.release = BuildConfig.APPLICATION_ID + "@" + BuildConfig.VERSION_NAME + "+" + BuildConfig.VERSION_CODE

        // مفيش قياس أداء ولا بروفايلات ولا قياس بدء التشغيل: دول اللي بيكلّفوا معالج وبطارية.
        // No performance tracing, no profiles, no app-start profiling: these are what cost processor and battery.
        options.tracesSampleRate = 0.0
        options.profilesSampleRate = 0.0
        options.isEnableAppStartProfiling = false

        // مفيش جلسات ولا حارس ANR ولا طبقة أصلية: الجلسة طلب زيادة، والحارس خيط بيصحى لوحده، والـNDK
        // مكتبات أصلية في الرام والتخزين.
        // No sessions, no ANR watchdog, no native layer: a session is an extra request, the watchdog is
        // a thread of its own, and the NDK is native libraries in memory and storage.
        options.isEnableAutoSessionTracking = false
        options.isAnrEnabled = false
        options.isEnableNdk = false

        // مفيش breadcrumbs: الكراش مش محتاجها، وكل واحدة بتتخزن في الرام.
        // No breadcrumbs: a crash does not need them, and each one sits in memory.
        options.maxBreadcrumbs = 0
        options.isEnableSystemEventBreadcrumbs = false
        options.isEnableAppLifecycleBreadcrumbs = false
        options.isEnableActivityLifecycleBreadcrumbs = false

        // مفيش لقطة شاشة ولا شجرة واجهة: وقت وذاكرة، وممكن تشيل محتوى المستخدم.
        // No screenshot and no view hierarchy: time and memory, and they can carry the user's content.
        options.isAttachScreenshot = false
        options.isAttachViewHierarchy = false

        // مفيش بيانات شخصية افتراضية، والمستخدم بيتشال من الحدث نفسه كمان.
        // No default personal data, and the user is removed from the event itself as well.
        options.isSendDefaultPii = false
        options.beforeSend = SentryOptions.BeforeSendCallback { event, _ -> withoutPerson(event) }
    }

    /**
     * الحدث بيتشال منه المستخدم والطلب وأي breadcrumbs، فمافيش إيميل ولا معرّف حساب ولا محتوى
     * مذكرات في الريبورت. مكان الخطأ واسم الاستثناء بيفضلوا، وهم اللي بيتصلح بيهم.
     *
     * The event loses its user, its request and any breadcrumbs, so no address, no account id and no
     * memo content reaches the report. The place of the failure and the exception's name stay, and
     * those are what gets fixed.
     */
    internal fun withoutPerson(event: SentryEvent): SentryEvent {
        event.user = null
        event.request = null
        event.breadcrumbs = null
        return event
    }
}
