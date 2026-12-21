package com.maat.legal

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import com.maat.legal.ui.AboutActivity
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.SettingsActivity
import com.maat.legal.ui.SourcesActivity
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
    private fun assertShot(a: Activity, name: String) {
        val decor = a.window.decorView
        val w = 1080; val h = 2400
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        saveShot("$name", bmp)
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

    /**
     * بينتظر شغل الخلفية اللي جايبه الصفوف (القوانين بتتقرا على خيط تاني) وبعدها بينفّذ اللي رجع على
     * الخيط الرئيسي، بدل نوم بمدة ثابتة بيتمنى إنها كفاية.
     *
     * Waits for the background work that brings the rows (the laws are read on another thread) and then
     * runs what came back on the main thread, instead of a fixed sleep hoping it was long enough.
     */
    private fun awaitBackground() {
        com.maat.legal.util.AppExecutors.drain()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
    }
    private val ctx get() =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()

    /**
     * صفحة المصادر الجديدة، في الوضعين، عشان تتراجع بالعين زي باقي الشاشات.
     * The new sources page, in both modes, so it can be reviewed by eye like the other screens.
     */
    @Test fun sourcesPage() {
        for (m in listOf(ThemeManager.MODE_DARK, ThemeManager.MODE_LIGHT)) {
            ThemeManager.setMode(ctx, m); ThemeManager.setFontStep(ctx, 1)
            val s = Robolectric.buildActivity(SourcesActivity::class.java).setup().get(); settle(300)
            assertShot(s, "sources_" + m)
        }
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
    }

    /**
     * سمة واحدة بمتغيرين: الداكنة (كحلي وذهبي) والفاتحة (ذهبي وأبيض)، والرئيسية والإعدادات
     * بيترسموا في الاتنين.
     */
    @Test fun bothModesMainAndSettings() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        for (m in listOf(ThemeManager.MODE_DARK, ThemeManager.MODE_LIGHT)) {
            ThemeManager.setMode(ctx, m); ThemeManager.setFontStep(ctx, 1)
            val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); settle(2500)
            assertShot(a, "th_main_" + m)
            val s = Robolectric.buildActivity(SettingsActivity::class.java).setup().get(); settle(300)
            assertShot(s, "th_settings_" + m)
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
            assertShot(a, "home_" + m + "_greeting")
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
            assertShot(a, "drawer_" + m)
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
            box.getChildAt(i).performClick()
            awaitBackground()
            settle(200)
            assertShot(a, "sections_" + m)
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
            assertShot(a, "wtd_" + m)
        }
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
    }

    @Test fun largestFontStillLaysOut() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK); ThemeManager.setFontStep(ctx, ThemeManager.fontSteps.size - 1)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); settle(2500)
        assertShot(a, "th_main_dark_2x")
        val s = Robolectric.buildActivity(SettingsActivity::class.java).setup().get(); settle(300)
        assertShot(s, "th_settings_dark_2x")
        // أكبر درجة بتوصل لأعلى سقف، والسقف ده تحت الضعف بعد ملاحظة الدكتور.
        // The top step reaches the highest cap, and that cap stays under double after the doctor's note.
        assertEquals(ThemeManager.fontSteps.last(), s.resources.configuration.fontScale /s.applicationContext.resources.configuration.fontScale, 0.01f)
        assertTrue("the top text size stays under double", ThemeManager.fontSteps.last() < 2.0f)
        ThemeManager.setFontStep(ctx, 1); ThemeManager.setMode(ctx, ThemeManager.MODE_SYSTEM)
    }

    // حجم الخط بقى شريط سحب مستمر: بيتحرك في المدى كله، وبيقف عند الطرفين، وبيتحفظ بالكسر مش
    // بدرجة ثابتة، والمعاينة بتتحرك من غير ما الشاشة تتحفظ.
    // The text size is a continuous slider now: it moves through the whole range, stops at the ends,
    // saves the fraction rather than a fixed step, and previews without saving.
    @Test fun fontSizeMovesThroughTheRangeAndStopsAtTheEnds() {
        val last = ThemeManager.fontSteps.size - 1
        ThemeManager.setFontStep(ctx, 1)
        Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
            .onFontSet(ThemeManager.fontSteps[3])
        assertEquals(3, ThemeManager.fontStep(ctx))

        Robolectric.buildActivity(SettingsActivity::class.java).setup().get().onFontSet(99f)
        assertEquals(ThemeManager.MAX_SCALE, ThemeManager.fontScaleValue(ctx), 0.001f)
        assertEquals(last, ThemeManager.fontStep(ctx))

        Robolectric.buildActivity(SettingsActivity::class.java).setup().get().onFontSet(-4f)
        assertEquals(ThemeManager.MIN_SCALE, ThemeManager.fontScaleValue(ctx), 0.001f)
        assertEquals(0, ThemeManager.fontStep(ctx))

        // الحجم بيتحفظ بالكسر: قيمة بين درجتين بتفضل زي ما هي، مش بتقفز لدرجة ثابتة.
        // The size is saved as a fraction: a value between two steps stays as it is, no jumping to a
        // fixed step.
        ThemeManager.setFontScaleValue(ctx, 1.37f)
        assertEquals(1.37f, ThemeManager.fontScaleValue(ctx), 0.001f)
        assertEquals(3, ThemeManager.fontStep(ctx))

        // وحفظ درجة كاملة لما المقياس واقع على نفس الدرجة ما بيرجّعش الحجم لدرجة ثابتة.
        // And saving the same whole step does not snap a dragged size back.
        ThemeManager.setFontStep(ctx, ThemeManager.fontStep(ctx))
        assertEquals(1.37f, ThemeManager.fontScaleValue(ctx), 0.001f)

        // الشريط بيعلن النسبة في نفس اللحظة اللي بتتسحب فيها، من غير ما يحفظ.
        ThemeManager.setFontScaleValue(ctx, ThemeManager.fontSteps[1])
        val s = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        s.onFontPreview(1.2f)
        assertEquals(ThemeManager.fontSteps[1], ThemeManager.fontScaleValue(ctx), 0.001f)
        assertEquals(1.2f, s.state.fontScale, 0.001f)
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
        assertShot(a, "th_about")
    }

    /**
     * لون التطبيق منفصل عن وضع الإضاءة: كل لون له ستايل فاتح وستايل داكن مختلفين، فالاختيارين مع
     * بعض بيدّوا أربع توليفات، واختيار اللون بيتحفظ ويغيّر الستايل اللي بيتطبق.
     */
    @Test fun theColourIsSeparateFromTheModeAndGivesFourCombinations() {
        ThemeManager.setColour(ctx, ThemeManager.COLOUR_NAVY)
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
        val navyDark = ThemeManager.theme(ctx).style
        ThemeManager.setMode(ctx, ThemeManager.MODE_LIGHT)
        val navyLight = ThemeManager.theme(ctx).style
        ThemeManager.setColour(ctx, ThemeManager.COLOUR_GOLD)
        val goldLight = ThemeManager.theme(ctx).style
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
        val goldDark = ThemeManager.theme(ctx).style

        // الأربع توليفات أربع ستايلات مختلفة، مش ستايل واحد بأربع أسماء.
        // The four combinations are four different styles, not one style under four names.
        assertEquals(4, setOf(navyDark, navyLight, goldLight, goldDark).size)
        assertEquals(ThemeManager.COLOUR_GOLD, ThemeManager.colourKey(ctx))

        // مفتاح قديم أو غلط بيرجع للكحلي، لون التطبيق، مش لسمة عشوائية.
        // An old or wrong stored key falls back to navy, the app's own colour, never to a random style.
        ThemeManager.setColour(ctx, "not-a-colour")
        assertEquals(ThemeManager.COLOUR_NAVY, ThemeManager.colourKey(ctx))

        // البصمة بتتغير مع اللون، وإلا الشاشة مش هتعيد بناء نفسها لما اللون يتغير.
        // The signature changes with the colour, or the screen would not rebuild when it changes.
        ThemeManager.setColour(ctx, ThemeManager.COLOUR_NAVY)
        val navySig = ThemeManager.signature(ctx)
        ThemeManager.setColour(ctx, ThemeManager.COLOUR_GOLD)
        assertTrue(navySig != ThemeManager.signature(ctx))

        ThemeManager.setColour(ctx, ThemeManager.COLOUR_NAVY)
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
    }

    /**
     * الأربع توليفات: كحلي وذهبي، كل واحد فاتح وداكن، الرئيسية والإعدادات في كل واحدة. الصور دي هي
     * اللي تتراجع بالعين، لأن الدكتور أعمى والتأكد من الشكل مسؤولية المراجع.
     * The four combinations: navy and gold, each light and dark, with the home screen and settings in
     * each. These pictures are what gets reviewed by eye, since the doctor is blind and checking the
     * look falls to the reviewer.
     */
    @Test fun theFourColourAndModeCombinations() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        for (colour in ThemeManager.colours) {
            for (mode in listOf(ThemeManager.MODE_DARK, ThemeManager.MODE_LIGHT)) {
                ThemeManager.setColour(ctx, colour.key)
                ThemeManager.setMode(ctx, mode)
                ThemeManager.setFontStep(ctx, 1)
                val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); settle(2500)
                assertShot(a, "combo_" + colour.key + "_" + mode + "_main")
                val s = Robolectric.buildActivity(SettingsActivity::class.java).setup().get(); settle(300)
                assertShot(s, "combo_" + colour.key + "_" + mode + "_settings")
            }
        }
        ThemeManager.setColour(ctx, ThemeManager.COLOUR_NAVY)
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
    }
}
