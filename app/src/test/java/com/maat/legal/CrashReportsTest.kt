package com.maat.legal

import com.maat.legal.crash.CrashReports
import io.sentry.Sentry
import io.sentry.SentryEvent
import io.sentry.android.core.SentryAndroidOptions
import io.sentry.protocol.Request
import io.sentry.protocol.User
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * تقارير الكراش: مفيش DSN يعني مفيش إرسال ولا تهيئة، والإعدادات مابتكلّفش الجهاز حاجة، والحدث
 * مابيشيلش أي بيانات شخصية. والتست الأخير بيبعت حدث حقيقي على المشروع، وبيتشغّل بس لما يبقى فيه
 * MAAT_SENTRY_E2E_DSN، عشان الـCI مايبعتش أحداث كل مرة.
 *
 * Crash reports: no DSN means no sending and no initialisation, the options cost the device nothing,
 * and the event carries no personal data. The last test sends a real event to the project, and it
 * only runs when MAAT_SENTRY_E2E_DSN is set, so CI never sends an event on every run.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CrashReportsTest {

    @After
    fun tearDown() {
        try {
            Sentry.close()
        } catch (e: Throwable) {
        }
    }

    @Test
    fun anEmptyDsnSendsNothingAndStartsNothing() {
        CrashReports.start(RuntimeEnvironment.getApplication(), dsn = "", isDebug = true)

        // مفيش DSN: مفيش تهيئة أصلًا، فمفيش أي شبكة ولا خيوط. الدليل إن مفيش DSN اتظبط، وإن
        // إعداداتنا هي اللي ماشتغلتش (البيئة اللي بنحطها كانت هتبقى debug).
        // No DSN: no initialisation at all, so no network and no threads. The proof is that no DSN
        // was set, and that our own options never ran (the environment we set would have been debug).
        val options = Sentry.getCurrentHub().options
        assertTrue("no DSN was set", options.dsn.isNullOrBlank())
        assertFalse("our init never ran", options.environment == "debug")
    }

    @Test
    fun theOptionsKeepTheDeviceQuiet() {
        val options = SentryAndroidOptions()
        CrashReports.apply(options, "https://key@example.ingest.sentry.io/1", isDebug = false)

        assertEquals("https://key@example.ingest.sentry.io/1", options.dsn)
        assertEquals("release", options.environment)
        // مفيش قياس أداء ولا بروفايلات.
        assertEquals(0.0, options.tracesSampleRate ?: -1.0, 0.0)
        assertEquals(0.0, options.profilesSampleRate ?: -1.0, 0.0)
        assertFalse("no app-start profiling", options.isEnableAppStartProfiling)
        // مفيش جلسات ولا ANR ولا NDK.
        assertFalse("no session tracking", options.isEnableAutoSessionTracking)
        assertFalse("no ANR watchdog", options.isAnrEnabled)
        assertFalse("no native layer", options.isEnableNdk)
        // مفيش breadcrumbs.
        assertEquals("no breadcrumbs kept", 0, options.maxBreadcrumbs)
        assertFalse(options.isEnableSystemEventBreadcrumbs)
        assertFalse(options.isEnableAppLifecycleBreadcrumbs)
        assertFalse(options.isEnableActivityLifecycleBreadcrumbs)
        // مفيش لقطة شاشة ولا شجرة واجهة، ومفيش بيانات شخصية افتراضية.
        assertFalse(options.isAttachScreenshot)
        assertFalse(options.isAttachViewHierarchy)
        assertFalse(options.isSendDefaultPii)
    }

    @Test
    fun theEventCarriesNoPerson() {
        val event = SentryEvent()
        event.user = User().apply {
            id = "uid-1"
            email = "student@example.com"
        }
        event.request = Request().apply { url = "https://maat.example/lesson?token=1" }

        CrashReports.withoutPerson(event)

        assertNull("no user", event.user)
        assertNull("no request", event.request)
        assertNull("no breadcrumbs", event.breadcrumbs)
    }

    @Test
    fun aRealEventReachesTheProject() {
        val dsn = System.getenv("MAAT_SENTRY_E2E_DSN") ?: return
        CrashReports.start(RuntimeEnvironment.getApplication(), dsn = dsn, isDebug = true, force = true)

        assertTrue("the reports started", Sentry.isEnabled())
        assertNotNull("an event was captured", Sentry.captureMessage("maat sentry check"))
        // الـflush بيستنى الإرسال يخلص. الدليل إن الحدث وصل بيتأكد من المشروع نفسه بعد التست.
        // flush waits for the send to finish. The proof that it arrived is checked on the project
        // itself after the test.
        Sentry.flush(15_000)
    }
}
