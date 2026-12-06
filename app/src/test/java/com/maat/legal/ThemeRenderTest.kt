package com.maat.legal

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import com.maat.legal.ui.AboutActivity
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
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
    private val ctx get() =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()

    /**
     * سمة واحدة بمتغيرين: الداكنة (كحلي وذهبي) والفاتحة (ذهبي وأبيض)، والرئيسية والإعدادات
     * بيترسموا في الاتنين.
     *
     * One theme with two variants: dark (navy and gold) and light (gold and white), with the home
     * screen and settings drawn in both.
     */
    @Test fun bothModesMainAndSettings() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        for (m in listOf(ThemeManager.MODE_DARK, ThemeManager.MODE_LIGHT)) {
            ThemeManager.setMode(ctx, m); ThemeManager.setFontStep(ctx, 1)
            val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); settle(2500)
            shot(a, "th_main_" + m)
            val s = Robolectric.buildActivity(SettingsActivity::class.java).setup().get(); settle(300)
            shot(s, "th_settings_" + m)
        }
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
    }

    /**
     * الرئيسية في الوضعين وفيها تحية باسم الحساب، عشان تتراجع بالعين في الاتنين.
     * The home page in both modes with the greeting from the account, so both can be looked at.
     */
    @Test fun homeWithGreetingInBothModes() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        SubmissionService.backend = FakeBackend(SignedInUser("s1", "maryam@example.com",
"مريم"))
        for (m in listOf(ThemeManager.MODE_DARK, ThemeManager.MODE_LIGHT)) {
            ThemeManager.setMode(ctx, m); ThemeManager.setFontStep(ctx, 1)
            val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); settle(2500)
            shot(a, "home_" + m + "_greeting")
        }
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
        SubmissionService.backend = com.maat.legal.lessons.FirebaseSubmissionBackend()
    }

    /**
     * القائمة الجانبية في الوضعين، عشان تتراجع بالعين: الشعار وصورة الحساب والاسم والبريد والبنود.
     * The side menu in both modes, so it can be looked at: the logo, the account picture, the name,
     * the address and the rows.
     */
    @Test fun drawerInBothModes() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        SubmissionService.backend = FakeBackend(SignedInUser("s1", "maryam@example.com",
"مريم"))
        for (m in listOf(ThemeManager.MODE_DARK, ThemeManager.MODE_LIGHT)) {
            ThemeManager.setMode(ctx, m); ThemeManager.setFontStep(ctx, 1)
            val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); settle(2000)
            // القائمة بتتفتح من نفس الدالة اللي الزرار بينادي عليها، وبعدين بنستنى لحد ما تبان.
            // The menu opens through the same call the button makes, then we wait until it shows.
            a.openMenu(); settle(1500)
            shot(a, "drawer_" + m)
        }
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
        SubmissionService.backend = com.maat.legal.lessons.FirebaseSubmissionBackend()
    }

    /**
     * الأقسام في الوضعين: كبسولة البحث فوق، والقائمة في بطاقة واحدة، والتنبيه تحت.
     * The sections screen in both modes: the search capsule on top, the list in one card, the
     * notice at the foot.
     */
    @Test fun theSectionsScreenInBothModes() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        SubmissionService.backend = FakeBackend(SignedInUser("s1", "maryam@example.com",
"مريم"))
        for (m in listOf(ThemeManager.MODE_DARK, ThemeManager.MODE_LIGHT)) {
            ThemeManager.setMode(ctx, m); ThemeManager.setFontStep(ctx, 1)
            val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); settle(2000)
            a.openMenu(); settle(800)
            val box = a.findViewById<android.view.ViewGroup>(R.id.drawerItems)
            val labels = (0 until box.childCount).map { box.getChildAt(it).contentDescription?.toString().orEmpty() }
            val i = labels.indexOfFirst { it.startsWith(a.getString(R.string.drawer_sections)) }
            box.getChildAt(i).performClick(); settle(2500)
            shot(a, "sections_" + m)
        }
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
        SubmissionService.backend = com.maat.legal.lessons.FirebaseSubmissionBackend()
    }

    /**
     * «أعمل إيه؟» في الوضعين: شاشة بشريط علوي، للتأكد إن تدرّج الصفحة واصل لكل الشاشات.
     * The "what do I do?" screen in both modes: a screen with the top bar, to confirm the page
     * gradient reaches every screen and not only the home page.
     */
    @Test fun theWhatToDoScreenInBothModes() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        for (m in listOf(ThemeManager.MODE_DARK, ThemeManager.MODE_LIGHT)) {
            ThemeManager.setMode(ctx, m); ThemeManager.setFontStep(ctx, 1)
            val a =Robolectric.buildActivity(com.maat.legal.ui.WhatToDoActivity::class.java).setup().get()
            settle(2500)
            shot(a, "wtd_" + m)
        }
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
    }

    @Test fun largestFontStillLaysOut() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK); ThemeManager.setFontStep(ctx, ThemeManager.fontSteps.size - 1)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); settle(2500)
        shot(a, "th_main_dark_2x")
        val s = Robolectric.buildActivity(SettingsActivity::class.java).setup().get(); settle(300)
        shot(s, "th_settings_dark_2x")
        assertEquals(2.0f, s.resources.configuration.fontScale /s.applicationContext.resources.configuration.fontScale, 0.01f)
        ThemeManager.setFontStep(ctx, 1); ThemeManager.setMode(ctx, ThemeManager.MODE_SYSTEM)
    }

    // حجم الخط بقى شريط سحب، فالمعنى اللي بنفحصه زي ما هو: بيتحرك بين الدرجات وبيقف عند الطرفين.
    // The text size is a slider now, so the meaning under test is unchanged: it moves through the steps and stops at the ends.
    @Test fun fontSizeMovesThroughStepsAndStopsAtTheEnds() {
        val last = ThemeManager.fontSteps.size - 1
        ThemeManager.setFontStep(ctx, 1)
        Robolectric.buildActivity(SettingsActivity::class.java).setup().get().onFontSet(3)
        assertEquals(3, ThemeManager.fontStep(ctx))

        Robolectric.buildActivity(SettingsActivity::class.java).setup().get().onFontSet(last +5)
        assertEquals(last, ThemeManager.fontStep(ctx))

        Robolectric.buildActivity(SettingsActivity::class.java).setup().get().onFontSet(-4)
        assertEquals(0, ThemeManager.fontStep(ctx))

        // الشريط بيعلن النسبة في نفس اللحظة اللي بتتسحب فيها، من غير ما يحفظ.
        ThemeManager.setFontStep(ctx, 1)
        val s = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        s.onFontPreview(last)
        assertEquals(1, ThemeManager.fontStep(ctx))
        ThemeManager.setFontStep(ctx, 1)
    }

    @Test fun theModeChoiceIsSavedAndHasThreeReadableOptions() {
        val s = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        settle(200)
        // السمة الواحدة ليها اسم ووصف مقروءين، والوضع فيه تلات اختيارات بأسماء مقروءة.
        // The one theme has a readable name and description, and the mode offers three named choices.
        ThemeManager.themes.forEach {
            assertTrue(ctx.getString(it.nameRes).isNotBlank())
            assertTrue(ctx.getString(it.descRes).isNotBlank())
        }
        assertEquals(3, ThemeManager.modes.size)

        s.onModePick()
        settle(200)
        val modes = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        assertEquals(ThemeManager.modes.size, modes.listView.count)
        // التاني في القائمة هو «فاتح».
        // The second entry in the list is light.
        modes.listView.performItemClick(null, 1, 1L)
        settle(300)
        assertEquals(ThemeManager.MODE_LIGHT, ThemeManager.mode(ctx))

        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
    }

    @Test fun aboutWithLogo() {
        val a = Robolectric.buildActivity(AboutActivity::class.java).setup().get()
        shot(a, "th_about")
    }
}
