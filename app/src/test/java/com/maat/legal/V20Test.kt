package com.maat.legal

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.record.*
import com.maat.legal.ui.RecorderActivity
import com.maat.legal.ui.SettingsActivity
import com.maat.legal.update.ReleaseInfo
import com.maat.legal.update.UpdateChecker
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

class FakeCapture : AudioCapture {
    var started = 0; var paused = 0; var resumed = 0; var stopped = 0; var failStart = false; var limitCb: (() -> Unit)? = null
    var maxMs = 0
    private var f: File? = null
    override fun start(file: File, maxMillis: Int, onLimit: () -> Unit) {
        if (failStart) throw IllegalStateException("no mic")
        started++; f = file; maxMs = maxMillis; limitCb = onLimit; file.writeBytes(ByteArray(10))
    }
    override fun pause() { paused++ }
    override fun resume() { resumed++ }
    override fun stop(): Boolean { stopped++; return true }
    override fun release() {}
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class V20Test {

    // الدور بقى من مستند صلاحية في Firestore، فالكاش بيتظبط قبل كل فحص زي ما بيتظبط عند تسجيل الدخول.
    // The role now comes from a permission document in Firestore, so the cache is seeded before each test the way sign-in seeds it.
    @org.junit.Before fun seedAdminRole() {
        val c =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        c.getSharedPreferences("maat_account", android.content.Context.MODE_PRIVATE).edit()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
    }
    // الجولة بتفتح مرة واحدة بعد أول فتح وقبل سؤال التحديث، والفحوص هنا عن سؤال التحديث نفسه،
    // فبنعتبر إن الجولة اتشافت قبل الفتح. والترتيب بينهم ليه فحصه المستقل تحت.
    // The tour opens once after the first launch and before the update question, and these tests are
    // about the question itself, so the tour counts as seen before the screen opens. The order between
    // them has its own test below.
    @org.junit.Before fun guideAlreadySeen() {
        com.maat.legal.data.PreferencesManager(
            ApplicationProvider.getApplicationContext<Context>()
        ).guideSeenVersion = com.maat.legal.guide.GuideCatalog.VERSION
    }
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private var clock = 1_000_000L
    private val cap = FakeCapture()

    @org.junit.Before fun noModelDownload() {
        // النموذج بيتنزّل في الشاشة الحقيقية بس؛ التست مابيلمسش الشبكة.
        // The model downloads on the real screen only; a test never touches the network.
        com.maat.legal.record.DenoiseModel.downloadOverride = { _, _, done -> done(false) }
    }

    @After fun tearDown() {
        com.maat.legal.record.DenoiseModel.downloadOverride = null
        RecorderActivity.factory = null; RecorderActivity.skipPermission = false
        UpdateChecker.sourceOverride = null
        RecordingStore.dir(ctx).listFiles()?.forEach { it.delete() }
    }

    private fun open(): RecorderActivity {
        RecordingStore.dir(ctx).listFiles()?.forEach { it.delete() }
        com.maat.legal.lessons.SubmissionService.backend =
            LectureFake(com.maat.legal.lessons.SignedInUser("t1", TEST_ADMIN_EMAIL, "يوسف"))
        RecorderActivity.skipPermission = true
        RecorderActivity.factory = { c -> RecorderController(cap, { RecordingStore.newFile(c, it) }, { f, t, s -> RecordingStore.finalize(f, t, s) }, { clock }) }
        return Robolectric.buildActivity(RecorderActivity::class.java).setup().get()
    }

    private fun <T : View> RecorderActivity.tag(t: String): T? =window.decorView.findViewWithTag<T>(t)
    private fun visible(a: RecorderActivity, t: String) = a.tag<View>(t)?.visibility ==View.VISIBLE

    @Test fun recordingStatesAreSpokenSentencesAndButtonsAreLabelled() {
        val a = open()
        // الشاشة كومبوز، فالحالة بتتقرا من الـuiState اللي بترسمه، والأزرار من علامات ظهورها.
        // The screen is Compose, so the state is read from the uiState it draws and the buttons from
        // their visibility flags. The live-region property is checked in RecorderScreenTest, where
        // the Compose semantics tree is available.
        val st = a.uiState
        assertTrue(st.status, st.status.contains("جاهز للتسجيل"))
        assertTrue(st.showStart); assertFalse(st.showPause); assertFalse(st.showFinish)
        a.actions.onStart()
        assertEquals("جارٍ التسجيل.", st.status)
        assertTrue(st.showPause); assertTrue(st.showFinish); assertFalse(st.showStart)
        clock += 75_000
        a.actions.onPause()
        // الأرقام بتتكتب جوه عوازل اتجاه (U+2066/U+2069)، فبنشيلها قبل المقارنة.
        // The digits are wrapped in bidi isolates (U+2066/U+2069), so they are stripped before comparing.
        val paused = st.status.replace("\u2066", "").replace("\u2069", "")
        assertTrue(st.status, paused.contains("متوقف مؤقتًا") && paused.contains("١ دقيقة و ١٥ ثانية"))
        assertTrue(st.showResume); assertEquals(1, cap.paused)
        clock += 600_000 // paused time must not count
        a.actions.onResume()
        assertEquals("جارٍ التسجيل.", st.status)
        clock += 30_000
        a.actions.onFinish()
        // Saving is announced, and the denoise pass then takes over the status line; both are correct.
        assertTrue(
            st.status,
            st.status.contains("تم إيقاف التسجيل وحفظه") || st.status.contains("تنقية الصوت")
        )
        val saved = RecordingStore.list(ctx)
        assertEquals(1, saved.size); assertEquals(105, saved[0].seconds)
        assertEquals(1, st.items.size)
        assertTrue(st.items[0].playLabel, st.items[0].playLabel.contains("تشغيل"))
        assertTrue(st.items[0].deleteLabel, st.items[0].deleteLabel.contains("حذف"))
        assertEquals(900_000, cap.maxMs)
    }

    @Test fun theFifteenMinuteCapStopsAndSaysSo() {
        val a = open()
        a.actions.onStart()
        clock += 900_000
        cap.limitCb!!.invoke()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue(a.uiState.status, a.uiState.status.contains("الحد الأقصى"))
        assertEquals(900, RecordingStore.list(ctx)[0].seconds)
    }

    @Test fun aFailedStartSaysSoAndSavesNothing() {
        cap.failStart = true
        val a = open()
        a.actions.onStart()
        assertTrue(a.uiState.status, a.uiState.status.contains("تعذر التسجيل"))
        assertEquals(0, RecordingStore.list(ctx).size)
    }

    @Test fun deleteAsksFirstThenRemoves() {
        val a = open()
        a.actions.onStart(); clock += 5000; a.actions.onFinish()
        a.actions.onDelete(0)
        val d = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        assertTrue(d.isShowing)
        d.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals(0, RecordingStore.list(ctx).size)
        assertTrue(a.uiState.status, a.uiState.status.contains("تم حذف"))
        shot(a, "rec_screen")
    }

    @Test fun theTourOpensFirstAndTheUpdateQuestionFollowsIt() {
        val code = BuildConfig.VERSION_CODE + 1
        UpdateChecker.sourceOverride = { Result.success(ReleaseInfo(code, "v" + code, "https://x/a.apk", "", 1L)) }
        com.maat.legal.update.UpdateNotifier.clearForTests(ctx)
        // تليفون جديد: الجولة لسه ما اتعرضتش.
        // A new phone: the tour has not been shown yet.
        com.maat.legal.data.PreferencesManager(ctx).guideSeenVersion = 0
        val first = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertFalse("the update question must not cut the tour", openedUpdateQuestion(first))
        assertTrue("the tour opens on a new phone, before any account prompt", first.tourOpened)
        first.finish()
        // والجولة نفسها بتسجّل إنها اتشافت لما تفتح، والفتحة اللي بعدها بتعرض سؤال التحديث زي الأول.
        // The tour records itself as seen when it opens, and the next launch shows the update question
        // exactly as before.
        Robolectric.buildActivity(com.maat.legal.ui.GuideTourActivity::class.java).setup().get().finish()
        val second = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue("the update question follows the tour", openedUpdateQuestion(second))
        assertFalse("the tour does not come back on the next open", second.tourOpened)
        assertFalse(com.maat.legal.update.UpdateNotifier.alreadyNotified(ctx, code))
    }

    @Test fun theUpdateQuestionComesOnEveryOpenAndClosingItStopsTheAskingForThatOpen() {
        val code = BuildConfig.VERSION_CODE + 1
        UpdateChecker.sourceOverride = {
            Result.success(ReleaseInfo(code, "v" + code, "https://x/a.apk", "", 1L, displayVersion = "1.2"))
        }
        com.maat.legal.update.UpdateNotifier.clearForTests(ctx)
        com.maat.legal.update.UpdateCenter.reset()
        // الجولة اتشافت خلاص، فسؤال التحديث هو اللي بييجي عند الفتح.
        // The tour has already been seen, so the update question is what comes on launch.
        seen()
        val first = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue(
            "the update question must appear when the app opens on an older version",
            openedUpdateQuestion(first)
        )
        assertFalse(
            "opening the app must not mark the version as announced",
            com.maat.legal.update.UpdateNotifier.alreadyNotified(ctx, code)
        )
        // «لا» في شاشة السؤال: بتقفل الشاشة، والسؤال مابيرجعش في نفس الفتحة، والتطبيق بيكمل شغله.
        // "No" on the question screen: it closes the screen, the question does not come back in the
        // same run, and the app carries on.
        com.maat.legal.update.UpdateCenter.markPromptDeclined()
        first.offerUpdateIfNewer()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertFalse("the question must not come back in the same run", openedUpdateQuestion(first))
        assertFalse("the app must keep running after «لا»", first.isFinishing)
        // والفتحة الجديدة بتسأل تاني زي السلوك القديم: مفيش حاجة بتتخزن على الجهاز.
        // The next launch asks again, as before: nothing is stored on the device.
        com.maat.legal.update.UpdateCenter.reset()
        val second = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue("the update question must appear again on the next open", openedUpdateQuestion(second))
        assertFalse(com.maat.legal.update.UpdateNotifier.alreadyNotified(ctx, code))
    }

    @Test fun theQuestionScreenIsTheFallbackWhenNotificationsAreOff() {
        val code = BuildConfig.VERSION_CODE + 1
        UpdateChecker.sourceOverride = { Result.success(ReleaseInfo(code, "v" + code, "https://x/a.apk", "", 1L)) }
        com.maat.legal.update.UpdateNotifier.clearForTests(ctx)
        seen()
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        org.robolectric.Shadows.shadowOf(nm).setNotificationsEnabled(false)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue("the question must appear when notifications are off", openedUpdateQuestion(a))
        org.robolectric.Shadows.shadowOf(nm).setNotificationsEnabled(true)
    }

    @Test fun noQuestionWhenCurrent() {
        UpdateChecker.sourceOverride = { Result.success(ReleaseInfo(BuildConfig.VERSION_CODE, "v", "https://x/a.apk", "", 1L)) }
        seen()
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertFalse("the app is current, so no question opens", openedUpdateQuestion(a))
    }

    /** الجولة اتشافت: نسجّل آخر نسخة من الدليل، فسؤال التحديث هو أول حاجة عند الفتح. */
    /** The tour has been seen: the guide's version is recorded, so the update question comes first. */
    private fun seen() {
        com.maat.legal.data.PreferencesManager(ctx).guideSeenVersion = com.maat.legal.guide.GuideCatalog.VERSION
    }

    /**
     * هل الشاشة دي فتحت شاشة سؤال التحديث. الشاشة بتفتح أكتر من intent عند الفتح — طلب إذن الإشعارات
     * واحد منهم — فترتيبهم في محاكي الفحص مش مضمون، زي ما هو مكتوب عند [tourOpened]. فبنقرا الطابور
     * كله وندوّر على شاشة السؤال بدل ما نفترض إن أول واحد هو المطلوب.
     *
     * Whether this screen opened the update question screen. The screen starts more than one intent on
     * open — the notifications permission request is one of them — so their order in the test's shadow
     * is not guaranteed, as written at [tourOpened]. The whole queue is read and searched for the
     * question screen instead of assuming the first one is the one we want.
     */
    private fun openedUpdateQuestion(a: android.app.Activity): Boolean {
        val shadow = shadowOf(a)
        var found = false
        var next = shadow.nextStartedActivity
        while (next != null) {
            if (next.component?.className == com.maat.legal.ui.UpdatePromptActivity::class.java.name) found = true
            next = shadow.nextStartedActivity
        }
        return found
    }

    private fun shot(a: android.app.Activity, name: String) {
        val decor = a.window.decorView; val w = 1080
        fun scroll(v: View): android.widget.ScrollView? { if (v is android.widget.ScrollView) return v; if (v is ViewGroup) for (i in 0 until v.childCount) scroll(v.getChildAt(i))?.let { return it }; return null }
        // شاشة التسجيل بقت Compose فيها عمود بيتسكرول، والقياس بارتفاع غير محدد بيرمي استثناء،
        // فبنقيس بارتفاع الشاشة بالظبط.
        // The recorder is Compose with a scrollable column now, and measuring with an unspecified
        // height throws, so it is measured at the screen's exact height.
        val h = 2400
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        val t = decor
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.drawColor(android.graphics.Color.WHITE); t.draw(c)
        java.io.FileOutputStream("/tmp/$name.png").use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
