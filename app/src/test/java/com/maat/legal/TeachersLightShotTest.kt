package com.maat.legal

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.TeacherCard
import com.maat.legal.util.ThemeManager
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * لقطة قايمة المعلمين في النسخة الفاتحة، عشان البند العاشر يتراجع بالعين: كارت لكل معلم بيتشوف
 * على الصفحة البيضا، وعدد الكروت قد عدد المعلمين.
 *
 * A screenshot of the teachers list in the light version, so item ten is reviewed by eye: a card per
 * teacher that can be seen on the white page, and as many cards as teachers.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class TeachersLightShotTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val fake = TeachersFake(SignedInUser("s1", "student@example.com", "يوسف"))

    init {
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
        // النسخة الفاتحة والذهبية قبل ما الشاشة تتبني، لأن السمة بتتقرا وقت الإنشاء.
        // The light gold version before the screen is built, because the theme is read at creation.
        ThemeManager.setMode(ctx, ThemeManager.MODE_LIGHT)
        ThemeManager.setColour(ctx, ThemeManager.COLOUR_GOLD)
        fake.cards = listOf(
            TeacherCard("t1", "أ. أحمد", "حقوق"),
            TeacherCard("t2", "د. مريم", "اقتصاد وعلوم سياسية"),
            TeacherCard("t3", "أ. سامي", "")
        )
        SubmissionService.backend = fake
        SubmissionService.onlineOverride = true
    }

    @get:org.junit.Rule val compose = createAndroidComposeRule<com.maat.legal.ui.TeachersActivity>()

    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        SubmissionService.onlineOverride = null
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
        ThemeManager.setColour(ctx, ThemeManager.COLOUR_NAVY)
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun theTeachersListInTheLightVersion() {
        compose.waitForIdle()
        assertEquals(3, compose.activity.uiState.rows.size)
        val root = compose.activity.window.decorView
        val w = 1080
        val h = 2000
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        saveShot("round3_teachers_light", bmp)
        assertTrue(File("/tmp/round3_teachers_light.png").length() > 0L)
    }
}
