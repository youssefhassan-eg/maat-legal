package com.maat.legal

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.update.ReleaseInfo
import com.maat.legal.update.UpdateCenter
import com.maat.legal.update.UpdateChecker
import com.maat.legal.update.UpdateInstaller
import com.maat.legal.update.UpdateText
import com.maat.legal.ui.UpdateActivity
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * شاشة تنزيل التحديث زي ما المستخدم بيشوفها: العدّاد بيتحرك، قارئ الشاشة بيسمع الخطوات، سؤال التثبيت
 * بييجي بعد اكتمال التنزيل بس، و«نعم» بتفتح مثبّت النظام. ومفيش رحلة للإعدادات في المسار الطبيعي —
 * الاستثناء الوحيد إذن التثبيت أول مرة.
 *
 * The update download screen as the user meets it: the counter moves, the screen reader hears the
 * steps, the install question comes only once the download is complete, and "yes" opens the system
 * installer. There is no trip to the settings screen on the normal path — the one exception is the
 * install permission the first time.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class UpdateActivityTest {

    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Before fun setUp() {
        UpdateCenter.reset()
        // كل تنزيل في الملف ده وهمي: مفيش شبكة ومفيش خيط حقيقي، حتى لو تست نسي يحقن التنزيل بتاعه.
        // قبل كده كان الافتراضي null، وتست واحد (سطر رقم النسخة) فتح الشاشة من غير ما يحقن حاجة،
        // فالتنزيل الحقيقي اشتغل وخيطه رجع فشل (example.invalid) بعد ما التست خلص، ولوّث حالة
        // التست اللي بعده — فالملف عدّى مرة ووقع مرة على main. الافتراضي دلوقتي وهمي بيكمّلش،
        // وكل تست بيحتاج إن التنزيل يخلص بيحط الوهمي بتاعه.
        // Every download in this file is a fake: no network and no real thread, even when a test
        // forgets to inject its own download. Before this the default was null, and one test (the
        // version line) opened the screen without injecting anything, so the real download ran, its
        // thread came back with a failure (example.invalid) after that test finished, and it dirtied
        // the next test's state — the file passed once and failed once on main. The default is now a
        // fake that never completes, and every test that needs a finished download sets its own.
        UpdateCenter.downloaderOverride = { _, _, _, _, _ -> }
        UpdateChecker.sourceOverride = null
        UpdateInstaller.signatureCheckOverride = { _, _ -> true }
        UpdateInstaller.canInstallOverride = { true }
        // مسار الملف للمثبّت في الإنتاج بيجي من FileProvider؛ الاختبار بيستخدم مسار ثابت عشان
        // يفحص الـIntent اللي بيتفتح مش مزوّد الملفات نفسه.
        // The installer's file URI comes from FileProvider in production; the test uses a fixed one
        // so it checks the intent that opens, not the file provider itself.
        UpdateInstaller.uriOverride = { _, f -> android.net.Uri.parse("content://maat.test/updates/" + f.name) }
    }

    @After fun tearDown() {
        UpdateCenter.stopObserving()
        UpdateCenter.reset()
        UpdateCenter.downloaderOverride = null
        UpdateChecker.sourceOverride = null
        UpdateInstaller.signatureCheckOverride = null
        UpdateInstaller.canInstallOverride = null
        UpdateInstaller.uriOverride = null
    }

    private fun info() = ReleaseInfo(
        BuildConfig.VERSION_CODE + 1, "v49", "https://example.invalid/maat.apk", "", 4L,
        displayVersion = "1.2"
    )

    /** ملف الـAPK الوهمي اللي بيتنزّل في الاختبار. / The pretend APK the download hands over. */
    private fun apk(): File =
        File(ctx.cacheDir, "updates/maat-test.apk").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(4))
        }

    private fun open(): ActivityController<UpdateActivity> {
        val c = Robolectric.buildActivity(UpdateActivity::class.java, UpdateActivity.intent(ctx, info())).setup()
        ShadowLooper.idleMainLooper()
        return c
    }

    /** تنزيل وهمي: بيسجّل النسبة وآخر الدالة، ويخلص لما الاختبار يطلب. */
    private class FakeDownload {
        var progress: ((Int) -> Unit)? = null
        var done: ((Result<File>) -> Unit)? = null
    }

    private fun fakeDownload(): FakeDownload {
        val f = FakeDownload()
        UpdateCenter.downloaderOverride = { _, _, _, onProgress, onDone -> f.progress = onProgress; f.done = onDone }
        return f
    }

    @Test fun theCounterMovesWithEveryPercentAndTheReaderHearsTheSteps() {
        val d = fakeDownload()
        val a = open().get()
        assertEquals(0, a.ui.percent)

        d.progress!!.invoke(3); ShadowLooper.idleMainLooper()
        assertEquals("العدّاد بيتحرك مع كل نسبة", 3, a.ui.percent)
        assertEquals(UpdateText.percent(ctx, 3), a.ui.percentText)
        assertEquals(
            "قبل أول خطوة الحالة بتقول إن التنزيل شغال من غير رقم",
            ctx.getString(R.string.update_downloading_start), a.ui.statusText
        )

        d.progress!!.invoke(10); ShadowLooper.idleMainLooper()
        assertEquals(UpdateText.downloading(ctx, 10), a.ui.statusText)

        d.progress!!.invoke(12); ShadowLooper.idleMainLooper()
        assertEquals(12, a.ui.percent)
        assertEquals(UpdateText.percent(ctx, 12), a.ui.percentText)
        assertEquals("مفيش إعلان تاني جوه نفس الخطوة", UpdateText.downloading(ctx, 10), a.ui.statusText)

        d.progress!!.invoke(100); ShadowLooper.idleMainLooper()
        assertEquals(UpdateText.downloading(ctx, 100), a.ui.statusText)
    }

    @Test fun noOnTheInstallQuestionClosesTheWholeScreenAndLeavesNoTripToTheSettings() {
        val d = fakeDownload()
        val a = open().get()
        // الملف بيتكتب بعد بدء التنزيل، لأن بداية التنزيل بتمسح أي ملف قديم في مجلد التحديثات.
        // The file is written after the download starts, because starting a download clears any old
        // file in the updates folder.
        val file = apk()
        d.done!!.invoke(Result.success(file)); ShadowLooper.idleMainLooper()
        assertEquals(ctx.getString(R.string.update_install_question), a.ui.installQuestion)

        // «لا» بتقفل الشاشة كلها، والمستخدم بيرجع للتطبيق في مكانه.
        // "No" closes the whole screen, and the user is back where they were in the app.
        a.declineInstall()
        ShadowLooper.idleMainLooper()
        assertTrue("شاشة التحديث لازم تقفل", a.isFinishing)
        assertNull("«لا» مابتفتحش أي شاشة، ولا الإعدادات", shadowOf(a).nextStartedActivity)

        // والنسخة المنزّلة بتفضل محفوظة وجاهزة، وزر التثبيت في الإعدادات بيلاقيها.
        // The downloaded version stays saved and ready, and the settings screen's install button
        // still finds it.
        assertTrue("ملف التحديث لازم يفضل في الكاش", file.isFile)
        val stage = UpdateCenter.stage
        assertTrue("الحالة لازم تفضل «نزل» عشان زر الإعدادات يشتغل: $stage", stage is UpdateCenter.Stage.Downloaded)
        assertEquals(file, (stage as UpdateCenter.Stage.Downloaded).file)
    }

    @Test fun theInstallQuestionComesAfterTheDownloadAndYesOpensTheInstaller() {
        val d = fakeDownload()
        val a = open().get()
        assertNull("مفيش سؤال تثبيت قبل ما التنزيل يخلص", a.ui.installQuestion)

        d.done!!.invoke(Result.success(apk())); ShadowLooper.idleMainLooper()
        assertEquals(ctx.getString(R.string.update_install_question), a.ui.installQuestion)
        assertNull("مفيش شرح إذن والإذن مفعّل", a.ui.explainer)

        a.installNow()
        val next = shadowOf(a).nextStartedActivity
        assertNotNull("«نعم» لازم تفتح مثبّت النظام", next)
        assertEquals(Intent.ACTION_VIEW, next.action)
        assertEquals("application/vnd.android.package-archive", next.type)
        assertTrue("المسار اللي بيتفتح هو ملف الـAPK", next.data.toString().endsWith("maat-test.apk"))
        assertNull("السؤال بيتقفل بعد ما المثبّت يتفتح", a.ui.installQuestion)
    }

    @Test fun theNormalPathNeverOpensTheSettingsScreen() {
        // تنزيل وهمي بيكتب الملف بنفسه وبيكمّل على طول: الشاشة بتبدأه من onCreate، وبنشوف إن
        // زر التثبيت بيفتح مثبّت النظام مش شاشة الإعدادات.
        // A pretend download that writes the file itself and completes at once: the screen starts it
        // in onCreate, and the install button opens the system installer, not the settings screen.
        UpdateCenter.downloaderOverride = { _, dest, _, _, onDone ->
            dest.parentFile?.mkdirs()
            dest.writeBytes(ByteArray(4))
            onDone(Result.success(dest))
        }
        val a = open().get()
        ShadowLooper.idleMainLooper()
        val stage = UpdateCenter.stage
        assertTrue("التنزيل لازم يبدأ لما الشاشة تفتح، والحالة كانت: $stage", stage is UpdateCenter.Stage.Downloaded)
        assertEquals(ctx.getString(R.string.update_install_question), a.ui.installQuestion)

        a.installNow()
        val next = shadowOf(a).nextStartedActivity
        assertNotNull("زر التثبيت لازم يفتح مثبّت النظام", next)
        assertFalse(
            "المسار الطبيعي مابيروحش للإعدادات",
            next.component?.className == com.maat.legal.ui.SettingsActivity::class.java.name
        )
        assertEquals(Intent.ACTION_VIEW, next.action)
    }

    @Test fun thePermissionIsExplainedInWordsFirstAndTheQuestionComesAfterItIsGranted() {
        UpdateInstaller.canInstallOverride = { false }
        val d = fakeDownload()
        val controller = open()
        val a = controller.get()

        d.done!!.invoke(Result.success(apk())); ShadowLooper.idleMainLooper()
        assertNull("السؤال مابيظهرش والإذن ناقص", a.ui.installQuestion)
        assertEquals(ctx.getString(R.string.update_permission_explainer), a.ui.explainer)
        assertEquals(ctx.getString(R.string.update_open_permission), a.ui.explainerAction)

        // الزرار بيفتح إعداد النظام لماعت نفسها.
        a.openPermissionSetting()
        val next = shadowOf(a).nextStartedActivity
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, next.action)
        assertTrue(next.data.toString().contains(ctx.packageName))

        // بعد التفعيل والرجوع: السؤال بيظهر، والشرح مابيتكررش.
        UpdateInstaller.canInstallOverride = { true }
        controller.pause().resume()
        ShadowLooper.idleMainLooper()
        assertEquals(ctx.getString(R.string.update_install_question), a.ui.installQuestion)
        assertNull("الشرح مابيتكررش بعد التفعيل", a.ui.explainer)
    }

    @Test fun aFailedDownloadSaysWhyAndTheRetryStartsAgain() {
        UpdateCenter.downloaderOverride = { _, _, _, _, onDone ->
            onDone(Result.failure(IllegalStateException("HTTP 404")))
        }
        val a = open().get()
        assertTrue(a.ui.error.orEmpty().contains("HTTP 404"))
        assertEquals(ctx.getString(R.string.update_retry), a.ui.retryLabel)

        // إعادة المحاولة بتعيد التنزيل من الأول.
        val d = fakeDownload()
        a.startDownload(info())
        ShadowLooper.idleMainLooper()
        assertNotNull("التنزيل بدأ تاني", d.progress)
        assertNull(a.ui.error)
    }

    @Test fun theScreenSaysTheVersionNameNotTheBuildNumber() {
        // التنزيل هنا وهمي بيكمّلش (الافتراضي في @Before): الشاشة بتفتح والعدّاد شغال، ومفيش أي
        // طلب شبكة حقيقي.
        // The download here is the fake that never completes (the @Before default): the screen opens
        // with the counter running, and no real network request is made.
        val a = open().get()
        // الشاشة بتفتح على إصدار جاي معاها؛ النص اللي بيتقال رقم نسخة، مش رقم بناء.
        assertEquals(UpdateText.versionLine(ctx, info()), a.ui.versionText)
        assertFalse(a.ui.versionText.contains("49"))
        assertTrue("التنزيل الوهمي هو اللي شغال", UpdateCenter.stage is UpdateCenter.Stage.Downloading)
    }

    /**
     * حارس ضد الرجوع: الملف ده مابيوصلش للتنزيل الحقيقي. لو حد رجّع الافتراضي في @Before لـnull،
     * أو شال التنضيف، التست ده بيفشل قبل ما الملف يبقى غير حتمي تاني.
     *
     * A guard against coming back: this file never reaches the real downloader. If anyone puts the
     * @Before default back to null, or drops the cleanup, this test fails before the file can turn
     * non-deterministic again.
     */
    @Test fun theRealDownloaderNeverRunsInThisClass() {
        val source = listOf(
            java.io.File("src/test/java/com/maat/legal/UpdateActivityTest.kt"),
            java.io.File("app/src/test/java/com/maat/legal/UpdateActivityTest.kt")
        ).firstOrNull { it.isFile } ?: error("ملف التست مش موجود / the test source file is not reachable")
        val text = source.readText()
        val setUp = text.substringAfter("@Before fun setUp()", "").substringBefore("@After")
        assertTrue(
            "@Before لازم يحقن تنزيل وهمي افتراضي / @Before must inject a default fake download",
            setUp.contains("UpdateCenter.downloaderOverride = {")
        )
        val tearDown = text.substringAfter("@After fun tearDown()", "")
        assertTrue(
            "@After لازم يشيل التنزيل الوهمي / @After must clear the fake download",
            tearDown.contains("UpdateCenter.downloaderOverride = null")
        )
        assertTrue(
            "@After لازم يوقف متابعة الحالة / @After must stop observing the state",
            tearDown.contains("UpdateCenter.stopObserving()")
        )
    }
}
