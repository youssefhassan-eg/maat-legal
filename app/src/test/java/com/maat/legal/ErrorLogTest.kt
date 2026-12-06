package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.util.ErrorLog
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A cloud that records what the error log tries to send. */
class ErrorFake(user: SignedInUser?) : FakeBackend(user) {
    val sent = mutableListOf<Map<String, Any>>()
    var fail = false
    override fun submitErrorReport(fields: Map<String, Any>, done: (Result<Unit>) -> Unit) {
        if (fail) return done(Result.failure(IllegalStateException("offline")))
        sent += fields
        done(Result.success(Unit))
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class ErrorLogTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var fake: ErrorFake

    @Before fun setUp() {
        fake = ErrorFake(SignedInUser("u1", "student@example.com"))
        SubmissionService.backend = fake
        ErrorLog.clear(ctx)
    }

    @After fun tearDown() {
        SubmissionService.backend = com.maat.legal.lessons.FirebaseSubmissionBackend()
        ErrorLog.clear(ctx)
    }

    @Test fun aRecordedProblemIsKeptAndRead() {
        assertEquals(0, ErrorLog.recent(ctx).size)
        ErrorLog.record(ctx, "seed", IllegalStateException(" قاعدة البيانات لم تُبنَ"))
        val lines = ErrorLog.recent(ctx)
        assertEquals(1, lines.size)
        assertTrue(lines[0].contains("seed"))
        assertTrue(lines[0].contains("IllegalStateException"))
        val text = ErrorLog.reportText(ctx)
        assertTrue(text.contains("سجل أخطاء ماعت"))
        assertTrue(text.contains("seed"))
        assertTrue(text.contains("النسخة"))
    }

    @Test fun theLogKeepsTheNewestSixtyOnly() {
        repeat(80) { ErrorLog.record(ctx, "area$it", RuntimeException("خطأ $it")) }
        val lines = ErrorLog.recent(ctx)
        assertEquals(60, lines.size)
        assertTrue(lines.last().contains("area79"))
        assertFalse(lines.any { it.contains("area0 ") })
    }

    @Test fun theMailDraftGoesToTheTeacherAndCarriesNoStudentIdentity() {
        ErrorLog.record(ctx, "lecture_download", IllegalStateException("انقطع الاتصال"))
        val i = ErrorLog.mailIntent(ctx)
        assertEquals(android.content.Intent.ACTION_SENDTO, i.action)
        assertTrue(i.data.toString().contains("yousefjooa70"))
        val body = i.getStringExtra(android.content.Intent.EXTRA_TEXT).orEmpty()
        assertTrue(body.contains("lecture_download"))
        assertFalse(body.contains("student@example.com"))
    }

    @Test fun aReportCarriesOnlyTheAreaTheMessageAndTheDevice() {
        val fields = ErrorLog.fields(ctx, "publish", "فشل الرفع")
        assertEquals("publish", fields["area"])
        assertEquals("فشل الرفع", fields["message"])
        assertEquals("u1", fields["uid"])
        assertFalse(fields.containsKey("email"))
        assertTrue(fields.containsKey("device"))
        assertTrue(fields.containsKey("versionCode"))
    }

    @Test fun uploadingSendsOneReportAndStopsAfterTwentyADay() {
        var ok = 0
        repeat(25) {
            ErrorLog.upload(ctx, "manual", "خطأ $it") { r -> if (r.isSuccess) ok++ }
        }
        assertEquals(20, ok)
        assertEquals(20, fake.sent.size)
    }
    @Test fun aFailedUploadSaysSoAndKeepsTheLog() {
        ErrorLog.record(ctx, "seed", IllegalStateException("خطأ"))
        fake.fail = true
        var failed = false
        ErrorLog.upload(ctx, "manual", "خطأ") { r -> failed = r.isFailure }
        assertTrue(failed)
        assertEquals(1, ErrorLog.recent(ctx).size)
    }

    @Test fun theSettingsScreenShowsTheLogAndItsButtons() {
        ErrorLog.record(ctx, "seed", IllegalStateException("خطأ في التهيئة"))
        val a =Robolectric.buildActivity(com.maat.legal.ui.SettingsActivity::class.java).setup().get()
        // The settings screen is Compose now; this is the same call its "سجل الأخطاء" button makes.
        a.onErrorLog()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val d = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        val text = d.window!!.decorView.findViewWithTag<android.widget.TextView>("err_text")
        assertNotNull(text)
        assertTrue(text!!.text.toString().contains("seed"))

assertTrue(d.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).text.isNotBlank())

assertTrue(d.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEUTRAL).text.isNotBlank())
    }
}
