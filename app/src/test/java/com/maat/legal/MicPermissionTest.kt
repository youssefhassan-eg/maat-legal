package com.maat.legal

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import androidx.appcompat.app.AlertDialog
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.RecorderActivity
import com.maat.legal.util.MicPermission
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * إذن الميكروفون وقت الاستخدام: البحث بالصوت والمسجّل بيطلبوه لما المستخدم يدوس،
 * والرفض مالوش إنه يقفل البحث بالكتابة، والرفض النهائي بيوصل لإعدادات التطبيق.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class MicPermissionTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Before fun setUp() {
        SubmissionService.onlineOverride = false
        SubmissionService.backend = FakeBackend(SignedInUser("u1", "s@example.com"))
        shadowOf(ctx as android.app.Application).denyPermissions(Manifest.permission.RECORD_AUDIO)
        MicPermission.permanentlyDeniedOverride = null
        // المسجّل للمعلمين بس، فدور المعلم محفوظ قبل فتح شاشته.
        // The recorder is for teachers only, so the teacher role is cached before its screen opens.
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
        // الجولة بتفتح مرة واحدة بعد أول فتح، والفحص هنا عن إذن الميكروفون، فبنعتبر إنها اتشافت
        // قبل ما الشاشة تفتح، عشان ما تدخلش في عدّ النشاطات اللي بتفتح.
        // The tour opens once after the first launch; this test is about the microphone permission,
        // so the tour counts as seen before the screen opens and stays out of the started activities.
        com.maat.legal.data.PreferencesManager(ctx).guideSeenVersion =
            com.maat.legal.guide.GuideCatalog.VERSION
    }

    @org.junit.Before fun noModelDownload() {
        // النموذج بيتنزّل في الشاشة الحقيقية بس؛ التست مابيلمسش الشبكة.
        // The model downloads on the real screen only; a test never touches the network.
        com.maat.legal.record.DenoiseModel.downloadOverride = { _, _, done -> done(false) }
    }

    @After fun tearDown() {
        com.maat.legal.record.DenoiseModel.downloadOverride = null
        RecorderActivity.skipPermission = false
        MicPermission.permanentlyDeniedOverride = null
        SubmissionService.backend = FirebaseSubmissionBackend()
    }

    @Test fun theManifestDeclaresTheMicrophonePermission() {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS)
        assertTrue(
            "RECORD_AUDIO must be declared for the review to see it",
            info.requestedPermissions.orEmpty().contains(Manifest.permission.RECORD_AUDIO)
        )
    }

    @Test fun grantedIsReadFromTheSystemNotFromACache() {
        assertFalse(MicPermission.granted(ctx))
        shadowOf(ctx as android.app.Application).grantPermissions(Manifest.permission.RECORD_AUDIO)
        assertTrue(MicPermission.granted(ctx))
    }

    @Test fun pressingVoiceSearchWithoutThePermissionDoesNotOpenTheMicrophone() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        a.startVoice()
        // في الفحص النظام بيرد بالرفض فورًا، فاللي بيتقال هو سطر الرفض: محتاج الميكروفون، والكتابة شغالة.
        // In the test the system answers the request with a refusal at once, so the line said is the
        // refusal: it needs the microphone, and typing still works.
        assertEquals("البحث بالصوت محتاج إذن الميكروفون. البحث بالكتابة شغال عادي.", a.homeStatus)
        val first = shadowOf(a).nextStartedActivity
        assertEquals("only the system permission request opens, never the recogniser",
            "android.content.pm.action.REQUEST_PERMISSIONS", first?.action)
        assertNull(shadowOf(a).nextStartedActivity)
        // والكتابة شغالة في نفس اللحظة.
        // Typing works at that same moment.
        a.searchAsTypedForTest("إثبات")
        assertTrue(a.homeStatus != ctx.getString(R.string.voice_permission_denied))
    }

    @Test fun aRefusalSaysWhyAndLeavesTypingWorking() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        a.voiceDenied(permanent = false)
        assertEquals("البحث بالصوت محتاج إذن الميكروفون. البحث بالكتابة شغال عادي.", a.homeStatus)
        assertNull("a plain refusal does not jump to settings", ShadowDialog.getLatestDialog())
        a.searchAsTypedForTest("إثبات")
        assertFalse(a.homeStatus.contains("إذن الميكروفون"))
    }

    @Test fun aPermanentRefusalOffersTheAppSettingsAndTakesThemThere() {
        MicPermission.permanentlyDeniedOverride = true
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        a.voiceDenied()
        while (shadowOf(a).nextStartedActivity != null) { }
        val d = ShadowDialog.getLatestDialog() as AlertDialog
        assertTrue(d.isShowing)
        assertEquals(ctx.getString(R.string.mic_open_settings_ask), shadowOf(d).let { d.findViewById<android.widget.TextView>(android.R.id.message)?.text?.toString() })
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val opened = shadowOf(a).nextStartedActivity
        assertNotNull("the app's own settings page opens", opened)
        assertEquals(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, opened.action)
        assertTrue(opened.data.toString().contains(ctx.packageName))
    }

    @Test fun theRecorderSendsAPermanentRefusalToTheSettingsPage() {
        MicPermission.permanentlyDeniedOverride = true
        SubmissionService.backend = FakeBackend(SignedInUser("t1", TEST_ADMIN_EMAIL, "يوسف"))
        val a = Robolectric.buildActivity(RecorderActivity::class.java).setup().get()
        a.onRequestPermissionsResult(71, arrayOf(Manifest.permission.RECORD_AUDIO), intArrayOf(PackageManager.PERMISSION_DENIED))
        // الرفض النهائي مثّبَت للفحص، فالمفروض تظهر نافذة الإعدادات.
        // The permanent refusal is pinned for the test, so the settings dialog is what should appear.
        val d = ShadowDialog.getLatestDialog() as? AlertDialog
        assertNotNull("the settings question is offered", d)
        assertTrue(d!!.isShowing)
        d.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        assertNull("declining stays in the app", shadowOf(a).nextStartedActivity)
    }

    @Test fun everyScreenThatUsesTheMicrophoneGoesThroughTheSamePermission() {
        // المسجّل والبحث بالصوت بس هما اللي بيفتحوا الميكروفون، والاتنين بيسألوا.
        // Only the recorder and voice search open the microphone, and both ask first. The assistant
        // screen is gone, so it is not in the list any more.
        val src = java.io.File("src/main/java/com/maat/legal")
        val users = src.walkTopDown().filter { it.extension == "kt" }
            .filter { f ->
                val t = f.readText()
                t.contains("MediaRecorder(") || t.contains("AudioRecord(") || t.contains("RecognizerIntent.ACTION_RECOGNIZE_SPEECH")
            }.map { it.name }.toSet()
        assertEquals(
            "only the capture class and the two voice screens touch the microphone: " + users,
            setOf("Recording.kt", "MainActivity.kt"),
            users
        )
        // والمسجّل بيسأل قبل ما ينادي على الالتقاط، والبحث بالصوت بيسأل قبل ما يفتح الميكروفون.
        // The recorder asks before it calls the capture class, and voice search asks before it opens
        // the microphone.
        val rec =java.io.File("src/main/java/com/maat/legal/ui/RecorderActivity.kt").readText()
        assertTrue(rec.contains("MicPermission.granted") || rec.contains("checkSelfPermission(Manifest.permission.RECORD_AUDIO)"))
        val main = java.io.File("src/main/java/com/maat/legal/MainActivity.kt").readText()
        assertTrue(main.contains("MicPermission.granted(this)"))
        // ومفيش شاشة تالتة بتفتح الميكروفون من غير الإذن: القايمة اللي فوق هي كل الملفات اللي
        // بتلمس الالتقاط، والاتنين اللي فيها بيسألوا.
        // And no third screen opens the microphone without the permission: the list above is every
        // file that touches capture, and both of them ask.
    }
}
