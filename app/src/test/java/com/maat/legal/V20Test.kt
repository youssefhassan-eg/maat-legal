package com.maat.legal

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.record.*
import com.maat.legal.ui.RecorderActivity
import com.maat.legal.ui.SettingsActivity
import com.maat.legal.update.ReleaseInfo
import com.maat.legal.update.UpdateChecker
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    /** أول نشاط بيفتح من الشاشة، سواء اتفتح عادي أو بنتيجة. / The first activity the screen starts, either way. */
    private fun firstStarted(a: android.app.Activity): android.content.Intent? =
        shadowOf(a).peekNextStartedActivity() ?: shadowOf(a).peekNextStartedActivityForResult()?.intent

    @Test fun theTourOpensFirstAndTheUpdateQuestionFollowsIt() {
        val code = BuildConfig.VERSION_CODE + 1
        UpdateChecker.sourceOverride = { Result.success(ReleaseInfo(code, "v" + code, "https://x/a.apk", "", 1L)) }
        com.maat.legal.update.UpdateNotifier.clearForTests(ctx)
        // تليفون جديد: الجولة لسه ما اتعرضتش.
        // A new phone: the tour has not been shown yet.
        com.maat.legal.data.PreferencesManager(ctx).guideSeenVersion = 0
        val first = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertNull("the update question must not cut the tour", first.updateDialog)
        assertEquals(
            "the tour is the first screen that opens, before any account prompt",
            com.maat.legal.ui.GuideTourActivity::class.java.name,
            firstStarted(first)?.component?.className
        )
        first.finish()
        // والجولة نفسها بتسجّل إنها اتشافت لما تفتح، والفتحة اللي بعدها بتعرض سؤال التحديث زي الأول.
        // The tour records itself as seen when it opens, and the next launch shows the update question
        // exactly as before.
        Robolectric.buildActivity(com.maat.legal.ui.GuideTourActivity::class.java).setup().get().finish()
        val second = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val d = second.updateDialog
        assertNotNull("the update question follows the tour", d)
        assertTrue(d!!.isShowing)
        assertFalse(com.maat.legal.update.UpdateNotifier.alreadyNotified(ctx, code))
    }

    @Test fun theUpdateQuestionComesOnEveryOpenAndClosingItStopsTheAskingForThatOpen() {
        val code = BuildConfig.VERSION_CODE + 1
        UpdateChecker.sourceOverride = {
            Result.success(ReleaseInfo(code, "v" + code, "https://x/a.apk", "", 1L, displayVersion = "1.2"))
        }
        com.maat.legal.update.UpdateNotifier.clearForTests(ctx)
        com.maat.legal.update.UpdateCenter.reset()
        val first = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val d1 = first.updateDialog
        org.junit.Assert.assertNotNull("the update question must appear when the app opens on an older version", d1)
        assertTrue(d1!!.isShowing)
        // السؤال بيقول رقم النسخة، ومابيقولش رقم البناء في أي حال.
        // The question says the version name, and never the build number.
        val message = d1.findViewById<TextView>(android.R.id.message)?.text?.toString().orEmpty()
        assertTrue(message, message.contains("1.2") || message.contains("١.٢"))
        assertFalse(message, message.contains(code.toString()))
        assertFalse(message, message.contains(code.toString().toArabic()))
        // «إلغاء» closes the question and the user keeps using the app.
        d1.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE).performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertFalse("the app must keep running after إلغاء", first.isFinishing)
        assertFalse("opening the app must not mark the version as announced", com.maat.legal.update.UpdateNotifier.alreadyNotified(ctx, code))
        // ومفيش سؤال تاني في نفس الفتحة، حتى لو الفحص رجع تاني.
        // No second question in the same run, even when the check comes back again.
        first.offerUpdateIfNewer()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue("the question must not come back in the same run", first.updateDialog === d1)
        assertFalse(d1.isShowing)
        // والفتحة الجديدة بتسأل تاني زي السلوك القديم: مفيش حاجة بتتخزن على الجهاز.
        // The next launch asks again, as before: nothing is stored on the device.
        com.maat.legal.update.UpdateCenter.reset()
        val second = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val d2 = second.updateDialog
        org.junit.Assert.assertNotNull("the update question must appear again on the next open", d2)
        assertTrue(d2!!.isShowing)
        assertFalse(com.maat.legal.update.UpdateNotifier.alreadyNotified(ctx, code))
    }

    /** الأرقام العربية للأرقام اللاتينية، عشان الفحص يبص على الصيغتين. */
    private fun String.toArabic(): String = map { if (it in '0'..'9') ('\u0660' + (it - '0')) else it }.joinToString("")

    @Test fun theDialogIsTheFallbackWhenNotificationsAreOff() {
        val code = BuildConfig.VERSION_CODE + 1
        UpdateChecker.sourceOverride = { Result.success(ReleaseInfo(code, "v" + code, "https://x/a.apk", "", 1L)) }
        com.maat.legal.update.UpdateNotifier.clearForTests(ctx)
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        org.robolectric.Shadows.shadowOf(nm).setNotificationsEnabled(false)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val d = a.updateDialog
        org.junit.Assert.assertNotNull("the dialog must appear when notifications are off", d)
        assertTrue(d!!.isShowing)
        org.robolectric.Shadows.shadowOf(nm).setNotificationsEnabled(true)
    }

    @Test fun noDialogWhenCurrent() {
        UpdateChecker.sourceOverride = { Result.success(ReleaseInfo(BuildConfig.VERSION_CODE, "v", "https://x/a.apk", "", 1L)) }
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue(a.updateDialog == null)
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
