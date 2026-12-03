package com.maat.legal

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import com.maat.legal.ui.AboutActivity
import com.maat.legal.ui.SettingsActivity
import com.maat.legal.util.ThemeManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class ThemeRenderTest {
    private fun shot(a: Activity, name: String) {
        val decor = a.window.decorView
        val w = 1080; val h = 2400
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        java.io.FileOutputStream("/tmp/$name.png").use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun settle(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(50) }
    }
    private val ctx get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun everyThemeMainAndSettings() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        for (t in ThemeManager.themes) {
            ThemeManager.setThemeKey(ctx, t.key); ThemeManager.setFontStep(ctx, 1)
            val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); settle(2500)
            shot(a, "th_main_" + t.key)
            val s = Robolectric.buildActivity(SettingsActivity::class.java).setup().get(); settle(300)
            shot(s, "th_settings_" + t.key)
        }
        ThemeManager.setThemeKey(ctx, "light")
    }

    @Test fun largestFontStillLaysOut() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        ThemeManager.setThemeKey(ctx, "dark"); ThemeManager.setFontStep(ctx, ThemeManager.fontSteps.size - 1)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); settle(2500)
        shot(a, "th_main_dark_2x")
        val s = Robolectric.buildActivity(SettingsActivity::class.java).setup().get(); settle(300)
        shot(s, "th_settings_dark_2x")
        assertEquals(2.0f, s.resources.configuration.fontScale / s.applicationContext.resources.configuration.fontScale, 0.01f)
        ThemeManager.setFontStep(ctx, 1); ThemeManager.setThemeKey(ctx, "light")
    }

    @Test fun fontButtonsMoveThroughStepsAndStopAtTheEnds() {
        ThemeManager.setFontStep(ctx, 1)
        var s = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        s.findViewById<View>(R.id.fontLarger).performClick(); settle(300)
        assertEquals(2, ThemeManager.fontStep(ctx))
        s.findViewById<View>(R.id.fontSmaller).performClick(); settle(300)
        assertEquals(1, ThemeManager.fontStep(ctx))
        ThemeManager.setFontStep(ctx, ThemeManager.fontSteps.size - 1)
        s = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        val before = ThemeManager.fontStep(ctx)
        s.findViewById<View>(R.id.fontLarger).performClick()
        assertEquals(before, ThemeManager.fontStep(ctx))
        assertTrue(s.findViewById<android.widget.TextView>(R.id.fontStatus).text.contains("أكبر"))
        ThemeManager.setFontStep(ctx, 1)
    }

    @Test fun themeChoiceIsSavedAndEveryThemeHasAnAccessibleName() {
        val s = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        val group = s.findViewById<android.widget.RadioGroup>(R.id.themeGroup)
        assertEquals(5, group.childCount)
        for (i in 0 until group.childCount) assertTrue(group.getChildAt(i).contentDescription.isNotBlank())
        (group.getChildAt(4) as android.widget.RadioButton).performClick()
        assertEquals("sepia", ThemeManager.themeKey(ctx))
        ThemeManager.setThemeKey(ctx, "light")
    }

    @Test fun aboutWithLogo() {
        val a = Robolectric.buildActivity(AboutActivity::class.java).setup().get()
        shot(a, "th_about")
    }
}
