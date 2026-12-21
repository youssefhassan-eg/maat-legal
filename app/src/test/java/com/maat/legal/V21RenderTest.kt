package com.maat.legal

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.ScrollView
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.lessons.Assignment
import com.maat.legal.lessons.Lecture
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.AssignmentsActivity
import com.maat.legal.ui.LecturePlayerActivity
import com.maat.legal.ui.LecturesActivity
import com.maat.legal.ui.ProfileActivity
import com.maat.legal.ui.SettingsActivity
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders for the v21 review: dashboard, profile, theme list, notes, and the two new screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class V21RenderTest {

    // الدور بقى من مستند الصلاحية في Firestore؛ الكاش بياخد نفس الإجابة قبل كل فحص.
    // The role now comes from the permission document in Firestore; the cache takes that answer before each test.
    @org.junit.Before fun seedAdminRole() {
        val c =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        c.getSharedPreferences("maat_account", android.content.Context.MODE_PRIVATE).edit()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
    }
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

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

    private fun findScroll(v: View?): ScrollView? {
        if (v == null) return null
        if (v is ScrollView) return v
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findScroll(v.getChildAt(i))?.let { return it }
        return null
    }

    /**
     * بينطر الشغل اللي بيرجع على الخيط الرئيسي: الساعة الوهمية بتتقدم بالمدة دي، فكل اللي مستحق فيها
     * بيتنفذ على طول وبنفس النتيجة كل مرة. النوم على الوقت الحقيقي كان بيخلّي النتيجة تتغير مع سرعة
     * الجهاز، والتست اللي بيبني على الوقت الحقيقي بيبقى رهان.
     *
     * Waits for the work that comes back on the main thread: the virtual clock advances by this
     * interval, so everything due in it runs at once and with the same result every time. Sleeping on
     * real time made the result depend on how fast the machine is, and a test built on real time is a
     * gamble.
     */
    private fun settle(ms: Long) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofMillis(ms))
    }

    @After fun resetBackend() {
        SubmissionService.backend = com.maat.legal.lessons.FirebaseSubmissionBackend()
    }

    @Test fun dashboardAndProfile() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val fake = LectureFake(SignedInUser("t1", TEST_ADMIN_EMAIL, "يوسف"))
        SubmissionService.backend = fake
        val main = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(500)
        assertShot(main, "v21_main")
        val profile = Robolectric.buildActivity(ProfileActivity::class.java).setup().get()
        settle(400)
        assertShot(profile, "v21_profile", fullScroll = true)
    }

    @Test fun settingsScreen() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val s = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        settle(400)
        assertShot(s, "v21_settings", fullScroll = true)
    }

    @Test fun modeListDialog() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val s = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        settle(300)
        // الشاشة بقت Compose، فقائمة الأوضاع بتتفتح من نفس الإجراء اللي الصف بيناديه.
        // The screen is Compose now, so the mode list opens from the same action the row calls.
        s.onModePick()
        settle(300)
        val d = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        val bmp = Bitmap.createBitmap(1080, 1600, Bitmap.Config.ARGB_8888)
        val decor = d.window!!.decorView
        decor.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, 1080, 1600)
        decor.draw(Canvas(bmp))
        saveShot("v21_theme_list", bmp)
        // القايمة اللي اتفتحت هي قايمة الأوضاع: النافذة ظاهرة وفيها صفوف.
        // The list that opened is the modes list: the window is showing and it carries rows.
        org.junit.Assert.assertTrue("the modes dialog is showing", d.isShowing)
        org.junit.Assert.assertTrue("the modes dialog lists its choices", (d.listView?.childCount ?: 0) > 0)
    }

    @Test fun notesAndFavorites() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val user = com.maat.legal.data.Db.user(ctx)
        val c = com.maat.legal.data.MaatDatabase.getInstance(ctx).readableDatabase.rawQuery("SELECT law_id, article_number FROM articles ORDER BY id LIMIT 2", null)
        val rows = ArrayList<Pair<String, String>>()
        while (c.moveToNext()) rows.add(c.getString(0) to c.getString(1))
        c.close()
        rows.forEach { (law, num) ->
            user.toggleFavorite(law, num)
            user.setNote(law, num, "ملاحظة على هذه المادة: نقطة تحتاج مراجعة قبل الجلسة.")
        }
        val main = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(600)
        assertShot(main, "v21_notes", fullScroll = true)
        rows.forEach { (law, num) -> user.toggleFavorite(law, num); user.setNote(law, num, "") }
    }

    @Test fun lecturesList() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val fake = LectureFake(SignedInUser("t1", TEST_ADMIN_EMAIL, "يوسف"))
        fake.lectures += Lecture("lec1", "محاضرة ١: مصادر الالتزام", 1, 1000, 780, 6_200_000, 9)
        fake.lectures += Lecture("lec2", "محاضرة ٢: انقضاء الالتزام", 2, 2000, 900, 7_100_000, 11)
        SubmissionService.backend = fake
        val a = Robolectric.buildActivity(LecturesActivity::class.java).setup().get()
        settle(500)
        assertShot(a, "v21_lectures", fullScroll = true)
    }

    @Test fun player() {
        val f = java.io.File(ctx.filesDir, "v21_player.m4a").apply { writeBytes(ByteArray(2048)) }
        val a = Robolectric.buildActivity(
            LecturePlayerActivity::class.java,
            android.content.Intent(ctx, LecturePlayerActivity::class.java)
                .putExtra(LecturePlayerActivity.EXTRA_FILE, f.absolutePath)
                .putExtra(LecturePlayerActivity.EXTRA_TITLE, "محاضرة ١: مصادر الالتزام")
                .putExtra(LecturePlayerActivity.EXTRA_DURATION, 780)
        ).setup().get()
        settle(300)
        assertShot(a, "v21_player")
    }

    @Test fun assignmentsTeacherView() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val fake = AdminFake(SignedInUser("t1", TEST_ADMIN_EMAIL, "يوسف"))
        fake.assignments += Assignment("a1", "تكليف: الالتزامات", Assignment.KIND_LESSON, "l1", emptyList(), System.currentTimeMillis() + 86_400_000, listOf("u1", "u3"))
        fake.assignments += Assignment("a2", "تكليف: المواد المختارة", Assignment.KIND_ARTICLES, "", listOf("x|1"), System.currentTimeMillis() + 172_800_000, listOf("u2"))
        fake.doneMarks += "a1|u1"
        SubmissionService.backend = fake
        val a = Robolectric.buildActivity(AssignmentsActivity::class.java).setup().get()
        settle(500)
        assertShot(a, "v21_assignments", fullScroll = true)
    }
}
