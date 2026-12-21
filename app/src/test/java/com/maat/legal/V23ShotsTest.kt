package com.maat.legal

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.ScrollView
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.record.RecorderController
import com.maat.legal.record.RecordingStore
import com.maat.legal.ui.DefinitionActivity
import com.maat.legal.ui.ProfileActivity
import com.maat.legal.ui.RecorderActivity
import com.maat.legal.ui.SettingsActivity
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The v23 screens, rendered from the real layouts for review. Each test writes /tmp/v23_*.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class V23ShotsTest {

    @org.junit.Before fun seedAdminRole() {
        val c =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        c.getSharedPreferences("maat_account", android.content.Context.MODE_PRIVATE).edit()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
    }
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val student = SignedInUser("s1", "maryam@example.com", "مريم")
    private val teacher = SignedInUser("t1", TEST_ADMIN_EMAIL, "يوسف")

    /** شاشة السوابق مابتبدأش استيراد جوه اختبار لقطات. / No import inside a screenshot test. */
    @org.junit.Before fun noRulingsImport() {
        com.maat.legal.data.Db.rulings(ctx).autoImportOnOpen = false
    }

    @org.junit.Before fun noModelDownload() {
        // النموذج بيتنزّل في الشاشة الحقيقية بس؛ التست مابيلمسش الشبكة.
        // The model downloads on the real screen only; a test never touches the network.
        com.maat.legal.record.DenoiseModel.downloadOverride = { _, _, done -> done(false) }
    }

    @After fun tearDown() {
        com.maat.legal.data.Db.rulings(ctx).autoImportOnOpen = true
        com.maat.legal.record.DenoiseModel.downloadOverride = null
        SubmissionService.backend = com.maat.legal.lessons.FirebaseSubmissionBackend()
        RecorderActivity.factory = null
        RecorderActivity.skipPermission = false
        RecordingStore.dir(ctx).listFiles()?.forEach { it.delete() }
    }

    private fun assertShot(a: Activity, name: String, fullScroll: Boolean = false) {
        val decor = a.window.decorView
        val w = 1080
        var h = 2400
        if (fullScroll) {
            val sv = findScroll(decor.findViewById<View>(android.R.id.content))
            if (sv != null) {
                decor.measure(
                    View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
                )
                h = sv.getChildAt(0).measuredHeight + 200
            }
        }
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        saveShot("$name", bmp)
    }

    private fun assertShotDialog(name: String) {
        val d = org.robolectric.shadows.ShadowDialog.getLatestDialog() ?: return
        val decor = d.window!!.decorView
        decor.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1800, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, 1000, 1800)
        val bmp = Bitmap.createBitmap(1000, 1800, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        saveShot("$name", bmp)
    }

    private fun findScroll(v: View?): ScrollView? {
        if (v == null) return null
        if (v is ScrollView) return v
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findScroll(v.getChildAt(i))?.let { return it }
        return null
    }

    /**
     * بينتظر الشغل اللي بيروح وييجي على خيوط تانية (قراية من القاعدة أو من الملفات) لحد ما يرجع
     * ويتنفذ على الخيط الرئيسي، وبعدها بيقدّم الساعة الوهمية بالمدة المطلوبة فكل اللي مستحق فيها
     * بيتنفذ على طول وبنفس النتيجة كل مرة، وبعدها بيستنى الشغل اللي قدّم الساعة جدوله (بحث مؤجل أو
     * قراية تانية). النوم على الوقت الحقيقي كان بيخلّي النتيجة تتغير مع سرعة الجهاز.
     *
     * Waits for the work that goes out to other threads (a database or a file read) to come back and
     * run on the main thread, then advances the virtual clock by the interval so everything due in it
     * runs at once and with the same result every time, then waits for the work the clock's advance
     * scheduled (a debounced search or another read). Sleeping on real time made the result depend on
     * how fast the machine is.
     */
    private fun settle(ms: Long) {
        repeat(2) {
            com.maat.legal.util.AppExecutors.drain(1_000)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
        }
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofMillis(ms))
        repeat(2) {
            com.maat.legal.util.AppExecutors.drain(1_000)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
        }
    }

    private fun menuRow(a: Activity, label: String): View? {
        val box = a.findViewById<android.view.ViewGroup>(R.id.drawerItems) ?: return null
        for (i in 0 until box.childCount) {
            val v = box.getChildAt(i)
            if (v.contentDescription?.toString()?.startsWith(label) == true) return v
        }
        return null
    }

    @Test fun home() {
        AssetJsonLoader(ctx).seedIfNeeded()
        SubmissionService.backend = LectureFake(student)
        val main = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(700)
        assertShot(main, "v23_home")
    }

    @Test fun drawer() {
        AssetJsonLoader(ctx).seedIfNeeded()
        SubmissionService.backend = LectureFake(teacher)
        val main = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(700)
        val drawer = main.findViewById<androidx.drawerlayout.widget.DrawerLayout> (R.id.drawerLayout)
        val panel = main.findViewById<View>(R.id.drawerPanel)
        drawer.openDrawer(panel, false)
        settle(300)
        // Robolectric does not advance the drawer's animation frames, so place the panel by hand.
        panel.visibility = View.VISIBLE
        val pw = (300 * main.resources.displayMetrics.density).toInt()
        panel.measure(
            View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
        )
        panel.layout(0, 0, pw, 2400)
        panel.translationX = 0f
        assertShot(main, "v23_drawer")
    }

    @Test fun definitionsList() {
        AssetJsonLoader(ctx).seedIfNeeded()
        SubmissionService.backend = LectureFake(teacher)
        val main = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(700)
        menuRow(main, "التعريفات")?.performClick()
        settle(600)
        assertShot(main, "v23_definitions", fullScroll = true)
    }

    @Test fun definitionDetail() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val i = Intent(ctx, DefinitionActivity::class.java).putExtra(DefinitionActivity.EXTRA_ID, "def-049")
        val a = Robolectric.buildActivity(DefinitionActivity::class.java, i).setup().get()
        settle(400)
        assertShot(a, "v23_definition_detail", fullScroll = true)
    }

    @Test fun searchResult() {
        AssetJsonLoader(ctx).seedIfNeeded()
        SubmissionService.backend = LectureFake(student)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(2500)
        a.searchAsTypedForTest("القاعدة القانونية")
        settle(4000)
        assertShot(a, "v23_search")
    }

    @Test fun lawsList() {
        AssetJsonLoader(ctx).seedIfNeeded()
        SubmissionService.backend = LectureFake(student)
        val main = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(700)
        menuRow(main, "الأقسام")?.performClick()
        settle(600)
        assertShot(main, "v23_laws", fullScroll = true)
    }

    @Test fun casesList() {
        AssetJsonLoader(ctx).seedIfNeeded()
        SubmissionService.backend = LectureFake(student)
        val main = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(700)
        menuRow(main, "السوابق")?.performClick()
        settle(600)
        assertShot(main, "v23_cases", fullScroll = true)
    }

    @Test fun rulingDetail() {
        AssetJsonLoader(ctx).seedIfNeeded()
        SubmissionService.backend = LectureFake(student)
        val main = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(700)
        menuRow(main, "السوابق")?.performClick()
        settle(600)
        // القائمة بقت Compose، فمفيش RecyclerView نقرا منه. بنفتح نفس الكارت اللي الصف بيفتحه،
        // من نفس المصدر اللي الشاشة بتقرا منه، وبعدها بنصوّر الكارت.
        // The list is Compose now, so there is no RecyclerView to read. The same card the row opens
        // is opened from the same source the screen reads, and the card is what gets the screenshot.
        val screen = main.supportFragmentManager.fragments
            .filterIsInstance<com.maat.legal.ui.CasesFragment>().firstOrNull()
        org.junit.Assert.assertNotNull(screen)
        org.junit.Assert.assertTrue(screen!!.clickRowForTest(""))
        settle(700)
        assertShotDialog("v23_ruling_detail")
    }

    private fun firstClickableRow(v: View?): View? {
        if (v == null) return null
        if (v is android.widget.Button && v.tag?.toString()?.startsWith("case_") == true) return v
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) firstClickableRow(v.getChildAt(i))?.let { return it }
        return null
    }

    @Test fun recorderIdle() {
        AssetJsonLoader(ctx).seedIfNeeded()
        SubmissionService.backend = LectureFake(teacher)
        RecordingStore.dir(ctx).listFiles()?.forEach { it.delete() }
        RecorderActivity.skipPermission = true
        val cap = FakeCapture()
        var clock = 1_000_000L
        RecorderActivity.factory = { c ->
            RecorderController(cap, { RecordingStore.newFile(c, it) }, { f, t, s -> RecordingStore.finalize(f, t, s) }, { clock })
        }
        val a = Robolectric.buildActivity(RecorderActivity::class.java).setup().get()
        settle(400)
        assertShot(a, "v23_recorder_idle", fullScroll = true)
    }

    @Test fun recorderMidRecording() {
        AssetJsonLoader(ctx).seedIfNeeded()
        SubmissionService.backend = LectureFake(teacher)
        RecordingStore.dir(ctx).listFiles()?.forEach { it.delete() }
        RecorderActivity.skipPermission = true
        val cap = FakeCapture()
        var clock = 1_000_000L
        RecorderActivity.factory = { c ->
            RecorderController(cap, { RecordingStore.newFile(c, it) }, { f, t, s -> RecordingStore.finalize(f, t, s) }, { clock })
        }
        val a = Robolectric.buildActivity(RecorderActivity::class.java).setup().get()
        settle(400)
        a.window.decorView.findViewWithTag<View>("rec_start")?.performClick()
        clock += 42_000
        settle(1500)
        assertShot(a, "v23_recorder_recording", fullScroll = true)
    }

    @Test fun recordingsListWithDenoiseButtons() {
        AssetJsonLoader(ctx).seedIfNeeded()
        SubmissionService.backend = LectureFake(teacher)
        val dir = RecordingStore.dir(ctx)
        dir.listFiles()?.forEach { it.delete() }
        val raw = java.io.File(dir, "rec_1733000000000_754.m4a").apply { writeBytes(ByteArray(4096)) }
        // A second recording that already has a denoised copy next to it.
        val raw2 = java.io.File(dir, "rec_1732900000000_610.m4a").apply { writeBytes(ByteArray(4096)) }
        java.io.File(dir, "rec_1732900000000_610_clean.m4a").writeBytes(ByteArray(4096))
        RecorderActivity.skipPermission = true
        RecorderActivity.factory = { c ->
            RecorderController(FakeCapture(), { RecordingStore.newFile(c, it) }, { f, t, s -> RecordingStore.finalize(f, t, s) }, { 1_000_000L })
        }
        val a = Robolectric.buildActivity(RecorderActivity::class.java).setup().get()
        settle(500)
        assertShot(a, "v23_recordings", fullScroll = true)
        raw.delete(); raw2.delete()
    }

    @Test fun settings() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val a = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        settle(400)
        assertShot(a, "v23_settings", fullScroll = true)
    }

    @Test fun teacherProfile() {
        AssetJsonLoader(ctx).seedIfNeeded()
        SubmissionService.backend = LectureFake(teacher)
        val a = Robolectric.buildActivity(ProfileActivity::class.java).setup().get()
        settle(500)
        assertShot(a, "v23_profile_teacher", fullScroll = true)
    }
}
