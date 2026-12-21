package com.maat.legal

import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.util.WindowClass
import com.maat.legal.util.windowClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * التصميم على كل الشاشات: موبايلات سامسونج وشاومي وهواوي ولينوفو، وتابلتاتهم. الاختبارات دي بتقيس
 * اللي ممكن يتقاس من غير جهاز: فئات العرض، ومقاسات الموارد لكل فئة، وعرض القائمة، والقائمة كاملة
 * على التابلت، وإن مفيش أي مقاس بالبكسل في الموارد.
 *
 * The design across screens: Samsung, Xiaomi, Huawei and Lenovo phones, and their tablets. These
 * tests measure what can be measured without a device: the width classes, the per-class dimension
 * resources, the menu's width, the whole menu on a tablet, and that no size in the resources is in
 * pixels.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class AdaptiveLayoutTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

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

    private fun layout(a: android.app.Activity, w: Int, h: Int) {
        val decor = a.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, w, h)
    }

    private fun moduleFile(path: String): File =
        listOf(File(path), File("app/$path")).firstOrNull { it.exists() } ?: error("missing $path")

    private fun dimen(path: String, name: String): Int {
        val text = moduleFile(path).readText()
        return Regex("<dimen name=\"$name\">(\\d+)dp</dimen>").find(text)
            ?.groupValues?.get(1)?.toIntOrNull()
            ?: error("$name مش موجود في $path")
    }

    /**
     * فئات العرض بنقاط توقف Material 3: ٦٠٠ و٨٤٠. الموبايلات كلها تحت ٦٠٠، والتابلتات فوقها.
     * The width classes at the Material 3 breakpoints, 600 and 840: phones sit below 600, tablets above.
     */
    @Test fun theWidthClassesSitOnTheBreakpoints() {
        assertEquals(WindowClass.COMPACT, WindowClass.of(320))
        assertEquals(WindowClass.COMPACT, WindowClass.of(411))
        assertEquals(WindowClass.COMPACT, WindowClass.of(599))
        assertEquals(WindowClass.MEDIUM, WindowClass.of(600))
        assertEquals(WindowClass.MEDIUM, WindowClass.of(800))
        assertEquals(WindowClass.MEDIUM, WindowClass.of(839))
        assertEquals(WindowClass.EXPANDED, WindowClass.of(840))
        assertEquals(WindowClass.EXPANDED, WindowClass.of(1280))
    }

    /** الشاشة الحالية بتتقري من الإعدادات: الموبايل مضغوط والتابلت متوسط. */
    /** The current screen comes from the configuration: a phone is compact, a tablet is medium. */
    @Test fun theScreenClassFollowsTheConfiguration() {
        assertEquals(WindowClass.COMPACT, ctx.windowClass())
    }

    @Test @Config(qualifiers = "ar-rEG-w800dp-h1280dp-xhdpi")
    fun aTabletReadsAsMedium() {
        assertEquals(WindowClass.MEDIUM, ctx.windowClass())
    }

    @Test @Config(qualifiers = "ar-rEG-w1280dp-h800dp-xhdpi")
    fun aLargeTabletReadsAsExpanded() {
        assertEquals(WindowClass.EXPANDED, ctx.windowClass())
    }

    /**
     * مقاسات الموارد لكل فئة: اللوجو بيكبر مع الفئة وبنسبة 250:783 في التلاتة، والقائمة والرئيسية
     * بيكبروا معاها.
     * The per-class dimension resources: the logo grows with the class and keeps the 250:783 ratio in
     * all three, and the menu and the home page grow with it.
     */
    @Test fun everyClassHasItsOwnNumbersAndTheLogoKeepsItsRatio() {
        val phone = "src/main/res/values/dimens.xml"
        val medium = "src/main/res/values-sw600dp/dimens.xml"
        val expanded = "src/main/res/values-sw720dp/dimens.xml"
        val classes = listOf(phone, medium, expanded)
        for (path in classes) {
            val w = dimen(path, "splash_logo_width")
            val h = dimen(path, "splash_logo_height")
            assertEquals("نسبة اللوجو في $path", 250.0 / 783.0, w.toDouble() / h.toDouble(), 0.01)
        }
        val logoW = classes.map { dimen(it, "splash_logo_width") }
        val logoH = classes.map { dimen(it, "splash_logo_height") }
        assertTrue("اللوجو بيكبر مع الفئة: $logoW", logoW[0] < logoW[1] && logoW[1] < logoW[2])
        assertTrue("وارتفاعه كمان: $logoH", logoH[0] < logoH[1] && logoH[1] < logoH[2])
        // أطول موبايل قصير ٦٤٠ نقطة تقريبًا: اللوجو ما ياخدش أكتر من خمس الشاشة.
        // The shortest common phone is about 640dp tall: the logo never takes more than a fifth of it.
        assertTrue("اللوجو ما ياخدش خُمس الشاشة", logoH[0] <= 128)
        val drawer = classes.map { dimen(it, "drawer_width") }
        assertTrue("القائمة بتوسع مع الفئة: $drawer", drawer[0] < drawer[1] && drawer[1] < drawer[2])
        val content = classes.map { dimen(it, "content_max_width") }
        assertTrue("وعرض المحتوى كمان: $content", content[0] < content[1] && content[1] < content[2])
        // على الموبايل الحد أوسع من الشاشة، فمفيش أي تغيير في الشكل.
        // On a phone the cap is wider than the screen, so nothing about the look changes.
        assertTrue("حد المحتوى على الموبايل أوسع من ٤١١ نقطة", content[0] > 411)
    }

    /**
     * عرض القائمة من المورد: ٣٠٠ نقطة على الموبايل، و٤٢٠ على التابلت الكبير.
     * The menu's width comes from the resource: 300dp on a phone, 420dp on a large tablet.
     */
    @Test fun theMenuTakesItsWidthFromTheSizeClass() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        val a = Robolectric.buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java)).setup().get()
        settle(1200)
        a.openDrawer()
        settle(200)
        layout(a, 1080, 2400)
        val panel = a.findViewById<ViewGroup>(R.id.drawerPanel)
        assertEquals("عرض القائمة على الموبايل", 300 * 3, panel.width)
    }

    @Test @Config(qualifiers = "ar-rEG-w1280dp-h800dp-xhdpi")
    fun aLargeTabletGetsTheWiderMenu() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        val a = Robolectric.buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java)).setup().get()
        settle(1200)
        a.openDrawer()
        settle(200)
        layout(a, 2560, 1600)
        val panel = a.findViewById<ViewGroup>(R.id.drawerPanel)
        assertEquals("عرض القائمة على التابلت الكبير", 420 * 2, panel.width)
    }

    /**
     * القائمة على التابلت كاملة: كل البنود ظاهرة من غير سطر «باقي القائمة»، لأن المساحة موجودة.
     * The menu on a tablet is whole: every row shows, with no "rest of the list" row, because the
     * space is there.
     */
    @Test @Config(qualifiers = "ar-rEG-w800dp-h1280dp-xhdpi")
    fun theWholeMenuShowsOnATablet() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        val a = Robolectric.buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java)).setup().get()
        settle(1200)
        a.openDrawer()
        settle(200)
        layout(a, 1600, 2560)
        val box = a.findViewById<ViewGroup>(R.id.drawerItems)
        assertNull("مفيش سطر «باقي القائمة» على التابلت", box.findViewWithTag<View>(TAG_MENU_TOGGLE))
        val hidden = (0 until box.childCount).count { box.getChildAt(it).visibility != View.VISIBLE }
        assertEquals("وكل البنود ظاهرة", 0, hidden)
        assertTrue("والقائمة فيها بنود كفاية", box.childCount >= 10)
    }

    /**
     * الرئيسية على التابلت: الحد أضيق من الشاشة، فالمحتوى بيتوسّط بدل ما يتمدّد. وعلى الموبايل الحد
     * أوسع من الشاشة، فمفيش تغيير.
     * The home page on a tablet: the cap is narrower than the screen, so the content is centred
     * instead of stretching. On a phone the cap is wider than the screen, so nothing changes.
     */
    @Test @Config(qualifiers = "ar-rEG-w1280dp-h800dp-xhdpi")
    fun theHomePageIsCappedAndCentredOnATablet() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        val a = Robolectric.buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java)).setup().get()
        settle(1200)
        layout(a, 2560, 1600)
        val cap = a.resources.getDimensionPixelSize(R.dimen.content_max_width)
        assertEquals("حد المحتوى على التابلت الكبير", 840 * 2, cap)
        assertTrue("والحد أضيق من الشاشة، فالتوسيط شغال", cap < 2560)
        val host = a.findViewById<ViewGroup>(R.id.homeContent)
        assertTrue("والرئيسية لسه بترسم", host.childCount > 0)
    }

    @Test fun theHomePageKeepsItsFullWidthOnAPhone() {
        val cap = ctx.resources.getDimensionPixelSize(R.dimen.content_max_width)
        assertTrue("الحد على الموبايل أوسع من الشاشة، فمفيش تغيير", cap > 1080)
    }

    /**
     * مفيش أي مقاس بالبكسل في الموارد: كل حاجة نقط (dp) أو مقياس نص (sp) أو مورد.
     * No size in the resources is in pixels: everything is dp, sp, or a resource.
     */
    @Test fun nothingIsSizedInPixels() {
        val res = moduleFile("src/main/res")
        val offenders = ArrayList<String>()
        res.walkTopDown().filter { it.isFile && it.extension == "xml" }.forEach { f ->
            Regex("\\d+(\\.\\d+)?px").findAll(f.readText()).forEach { offenders.add(f.name + ": " + it.value) }
        }
        assertTrue("مقاسات بالبكسل: $offenders", offenders.isEmpty())
    }
}
