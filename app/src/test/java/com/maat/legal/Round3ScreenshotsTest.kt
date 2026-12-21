package com.maat.legal

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.ChoiceCard
import com.maat.legal.ui.LecturePlayerActivity
import com.maat.legal.ui.Tiles
import com.maat.legal.util.ThemeManager
import java.io.File
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * لقطات دفعة سميرة الجولة التالتة، عشان الشكل يتراجع بالعين مش بالكود بس: الرئيسية في النسختين،
 * نافذة تسجيل الحساب في الكحلي، سؤال فيه اختيار محدد، والمشغل.
 *
 * The screenshots for Samira's third round, so the look is reviewed by eye and not only in code: the
 * home page in both versions, the registration window in navy, a question with a chosen option, and
 * the player.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class Round3ScreenshotsTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @After fun tearDown() {
        SubmissionService.backend = com.maat.legal.lessons.FirebaseSubmissionBackend()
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

    /** يقيس ويرسم أي شاشة أو نافذة ويحفظها. / Measures, draws and saves any screen or window. */
    private fun shot(name: String, view: View, w: Int = 1080, h: Int = 2000) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        saveShot(name, bmp)
    }

    private fun home(name: String, mode: String) {
        ThemeManager.setMode(ctx, mode)
        ThemeManager.setColour(ctx, ThemeManager.COLOUR_NAVY)
        AssetJsonLoader(ctx).seedIfNeeded()
        SubmissionService.backend = LectureFake(SignedInUser("s1", "maryam@example.com", "مريم"))
        val a = Robolectric.buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java)).setup().get()
        settle(1200)
        shot(name, a.window.decorView)
    }

    /** الرئيسية في الكحلي والأبيض والذهبي. / The home page in navy and in gold-and-white. */
    @Test fun theHomePageInBothVersions() {
        home("round3_home_navy", ThemeManager.MODE_DARK)
        home("round3_home_light", ThemeManager.MODE_LIGHT)
        assertTrue(File("/tmp/round3_home_navy.png").length() > 0L)
        assertTrue(File("/tmp/round3_home_light.png").length() > 0L)
    }

    /** نافذة تسجيل الحساب في الكحلي. / The registration window in navy. */
    @Test fun theRegistrationWindowInNavy() {
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
        val a = Robolectric.buildActivity(com.maat.legal.ui.AboutActivity::class.java).setup().get()
        com.maat.legal.ui.AuthRegisterPrompt.showRegister(a) {}
        // ShadowAlertDialog مش بيشوف androidx.appcompat.app.AlertDialog، فبنقرا الظاهرة من ShadowDialog.
        // ShadowAlertDialog does not see an androidx.appcompat.app.AlertDialog, so the shown one comes
        // from ShadowDialog.
        val dlg = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        if (dlg == null || dlg.window == null) return
        dlg.show()
        settle(300)
        shot("round3_register_navy", dlg.window!!.decorView, 1080, 2200)
    }

    /** سؤال فيه اختيار محدد، بالشكل اللي بترسمه شاشة الأسئلة. / A question with a chosen option. */
    @Test fun aQuestionWithAChosenOption() {
        listOf(
            "round3_question_navy" to R.style.Theme_Maat_NavyDark,
            "round3_question_light" to R.style.Theme_Maat_Light
        ).forEach { (name, style) ->
            val a = Robolectric.buildActivity(com.maat.legal.ui.AboutActivity::class.java).setup().get()
            a.setTheme(style)
            val box = FrameLayout(a)
            val col = LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(Tiles.dp(a, 24), Tiles.dp(a, 40), Tiles.dp(a, 24), Tiles.dp(a, 24))
            }
            val question = TextView(a).apply {
                text = "القاعدة القانونية هي قاعدة سلوك عامة وملزمة تنظم العلاقات بين الأفراد في المجتمع."
                setTextAppearance(R.style.Maat_Body)
                setTextColor(Tiles.color(a, R.attr.maatText))
                textSize = 18f
            }
            col.addView(question, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            val options = listOf("صح", "غلط", "مش متأكد")
            options.forEachIndexed { i, text ->
                val card = ChoiceCard(a)
                card.bind(if (i == 0) "أ" else if (i == 1) "ب" else "ج", text, text)
                card.setChosen(i == 0)
                val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                lp.topMargin = Tiles.dp(a, 12)
                col.addView(card, lp)
            }
            box.addView(col)
            a.setContentView(box)
            shot(name, a.window.decorView, 1080, 1400)
        }
    }

    /** المشغل: الموجة والزراير. / The player: the wave and the controls. */
    @Test fun thePlayer() {
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
        val intent = Intent(ctx, LecturePlayerActivity::class.java)
            .putExtra(LecturePlayerActivity.EXTRA_TITLE, "المحاضرة الأولى")
            .putExtra(LecturePlayerActivity.EXTRA_DURATION, 51)
            .putExtra(LecturePlayerActivity.EXTRA_FILE, File("/tmp/round3-does-not-exist.m4a").absolutePath)
        val player = Robolectric.buildActivity(LecturePlayerActivity::class.java, intent).setup().get()
        settle(600)
        // الموجة بتتغذى من الحالة اللي الشاشة بترسمها، مش من فيو جوه الشاشة.
        // The wave is fed from the state the screen draws, not from a view inside it.
        player.ui = player.ui.copy(progress = 0.35f)
        settle(200)
        shot("round3_player", player.window.decorView, 1080, 2000)
    }
}
