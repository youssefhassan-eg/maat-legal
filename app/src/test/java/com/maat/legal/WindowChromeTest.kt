package com.maat.legal

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.ui.Tiles
import com.maat.legal.util.ThemeManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/**
 * شريط الموبايل السفلي (بند ٩): لون شريط التنقل بيبقى لون خلفية التطبيق بدل الرمادي الافتراضي،
 * في النسختين، بلا طبقة رمادية فوقه.
 *
 * The phone's bottom bar (item 9): the navigation bar takes the app's background colour instead of
 * the default grey, in both versions, with no grey scrim over it.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class WindowChromeTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun about() = Robolectric.buildActivity(com.maat.legal.ui.AboutActivity::class.java).setup().get()

    @Test fun theLightVersionPaintsTheNavigationBarWithTheAppBackground() {
        ThemeManager.setMode(ctx, ThemeManager.MODE_LIGHT)
        val a = about()
        val background = Tiles.color(a, R.attr.maatBg)
        assertEquals("شريط التنقل بلون خلفية التطبيق", background, a.window.navigationBarColor)
        assertFalse("مفيش طبقة رمادية فوق اللون", a.window.isNavigationBarContrastEnforced)
        ThemeManager.setMode(ctx, ThemeManager.MODE_SYSTEM)
    }

    @Test fun theDarkVersionKeepsTheSameBackgroundColour() {
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
        val a = about()
        assertEquals(Tiles.color(a, R.attr.maatBg), a.window.navigationBarColor)
        assertFalse("مفيش طبقة رمادية فوق اللون", a.window.isNavigationBarContrastEnforced)
        ThemeManager.setMode(ctx, ThemeManager.MODE_SYSTEM)
    }
}
