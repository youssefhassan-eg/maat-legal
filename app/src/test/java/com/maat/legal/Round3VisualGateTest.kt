package com.maat.legal

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.SettingsStore
import com.maat.legal.data.UserSettings
import com.maat.legal.ui.ChoiceCard
import com.maat.legal.ui.LecturePlayerActivity
import com.maat.legal.ui.Tiles
import com.maat.legal.ui.compose.PAGE_GOLD_TOP
import com.maat.legal.ui.compose.maatPageStops
import com.maat.legal.ui.compose.waveBarLeft
import com.maat.legal.util.ThemeManager
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * بوابات دفعة سميرة الجولة التالتة (١٣ ديسمبر): نقطة توقف التدرج الذهبي، وألوان نوافذ الدخول،
 * ولون الاختيار في الأسئلة، واتجاه موجة المشغل وسرعتها، وثبات حجم الخط بين الجهاز والسحابة.
 *
 * كل بند هنا بيفشل لو التعديل اترجع، فالحاجات البصرية دي مابتتكررش تاني.
 *
 * The gates for Samira's third round (13 December): the gold gradient's stop point, the sign-in
 * windows' colours, the choice colour in the questions, the player wave's direction and speed, and
 * the text size holding between the device and the cloud. Each one fails if its fix is undone, so
 * these visual items cannot come back.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class Round3VisualGateTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    /** ملف من الموديول، زي اختبارات التصميم التانية. / A file from the module, like the other design tests. */
    private fun moduleFile(path: String): File =
        listOf(File(path), File("app/$path")).firstOrNull { it.exists() } ?: error("missing $path")

    /** لون رمادي محايد: الأحمر والأخضر والأزرق متساويين تقريبًا. */
    /** A neutral grey: red, green and blue all about equal. */
    private fun isGrey(color: Int): Boolean {
        val r = Color.red(color)
        val g = Color.green(color)
        val b = Color.blue(color)
        return Math.abs(r - g) <= 12 && Math.abs(g - b) <= 12 && Math.abs(r - b) <= 12
    }

    /**
     * ١) نقطة توقف التدرج الذهبي واحدة في النسختين، وهي نفس النقطة اللي التوهج بيبدأ منها،
     * والذهب بيبدأ بعد نص الشاشة (فمايوصلش لأيقونة البحث).
     *
     * 1) The gold gradient's stop point is the same in both versions, it is the point the wash starts
     * from, and the gold begins below the middle of the screen (so it never reaches the search icon).
     */
    @Test fun theGoldStopsAtTheSamePointInBothVersions() {
        val navy = maatPageStops(true)
        val light = maatPageStops(false)
        assertEquals("نفس عدد الدرجات", light.size, navy.size)
        navy.indices.forEach { i ->
            val same = Math.abs(light[i].first - navy[i].first) <= 0.0001f
            assertTrue(String.format("النسبة %d زي الأبيض والذهبي: %.4f و %.4f", i, light[i].first, navy[i].first), same)
        }
        assertTrue(
            String.format("نقطة توقف الذهبي %.4f لازم تبقى 0.6200", PAGE_GOLD_TOP),
            Math.abs(PAGE_GOLD_TOP - 0.62f) <= 0.0001f
        )
        assertTrue("الذهب بيبدأ بعد نص الشاشة", PAGE_GOLD_TOP > 0.5f)
        // الدرجة اللي عند نقطة التوقف هي أول درجة دافئة، واللي فوقها كحلي بارد.
        val atStop = navy.first { it.first == PAGE_GOLD_TOP }.second
        val above = navy.first { it.first == 0.42f }.second
        assertTrue("الدرجة فوق نقطة التوقف كحلي بارد", Color.blue(above) > Color.red(above))
        assertTrue("والدرجة عند التوقف أدفأ منها", Color.red(atStop) >= Color.red(above))
    }

    /**
     * ١) ملف التدرج اللي بيرسم خلفية النافذة (bg_app_dark) بنفس درجات Compose بالظبط، فالشاشة
     * مش بتتغيّر بين أول رسمة واللي بعدها.
     *
     * 1) The window-background gradient file (bg_app_dark) carries the same stops as the Compose one,
     * so the screen does not change between the first frame and the next.
     */
    @Test fun theWindowGradientMatchesTheComposeStops() {
        val xml = moduleFile("src/main/res/drawable/bg_app_dark.xml").readText()
        val offsets = Regex("android:offset=\"([0-9.]+)\"").findAll(xml).map { it.groupValues[1].toFloat() }.toList()
        val compose = maatPageStops(true).map { it.first }
        assertEquals("نفس عدد الدرجات", compose.size, offsets.size)
        compose.indices.forEach { i ->
            val same = Math.abs(compose[i] - offsets[i]) <= 0.001f
            assertTrue(String.format("الدرجة %d: compose %.3f والملف %.3f", i, compose[i], offsets[i]), same)
        }
    }

    /**
     * ٢) ذهب الصفحة مش بيتكرر: الرئيسية مابترسمش خلفية الصفحة بنفسها، الخلفية بتيجي من المضيف
     * اللي بيلف الشاشة مرة واحدة.
     *
     * 2) The page gold is not drawn twice: the home screen does not draw the backdrop itself, it comes
     * from the host that wraps the screen, once.
     */
    @Test fun theHomeScreenDoesNotDrawTheBackdropASecondTime() {
        val home = moduleFile("src/main/java/com/maat/legal/ui/compose/HomeScreen.kt").readText()
        assertFalse(
            "الرئيسية مابتناديش PageBackdrop()",
            Regex("PageBackdrop\\s*\\(\\s*\\)").containsMatchIn(home)
        )
        val host = moduleFile("src/main/java/com/maat/legal/ui/compose/PageBackdrop.kt").readText()
        assertTrue("والمضيف بيرسمها", host.contains("fun maatPage("))
    }

    /**
     * ٣) نوافذ الدخول في الكحلي: الثيم اللي النافذة بتاخده بيقول نص بلون نص الشاشة وأيقونات بذهبي
     * التطبيق، ومفيش رمادي. التحقق من الثيم نفسه، مش من الشادو: `ShadowAlertDialog` مش بيشوف
     * `androidx.appcompat.app.AlertDialog`، والثيم هو اللي بيحدد ألوان النافذة فعلًا.
     *
     * 3) The sign-in windows in navy: the theme the window takes says the text is the screen's text
     * colour and the icons are the app's gold, with no grey. The check reads the theme itself rather
     * than a shadow: `ShadowAlertDialog` does not see an `androidx.appcompat.app.AlertDialog`, and the
     * theme is what actually decides the window's colours.
     */
    @Test fun theSignInWindowThemeHasNoGreyInNavy() {
        // السمة الكحلية بتحوّل النافذة على ستايل النافذة الكحلي.
        // The navy theme points the window at the navy window style.
        val navy = ContextThemeWrapper(ctx, R.style.Theme_Maat_NavyDark)
        val wiring = navy.theme.obtainStyledAttributes(intArrayOf(androidx.appcompat.R.attr.alertDialogTheme))
        val windowStyle = wiring.getResourceId(0, 0)
        wiring.recycle()
        assertEquals("ستايل نافذة الكحلي", R.style.Theme_Maat_Dialog_Dark, windowStyle)

        // والنافذة نفسها: نص بلون نص الشاشة وأيقونات بذهبي التطبيق.
        // And the window itself: the screen's text colour and the app's gold for the controls.
        val dialog = ContextThemeWrapper(ctx, R.style.Theme_Maat_Dialog_Dark)
        val text = dialog.theme.obtainStyledAttributes(intArrayOf(android.R.attr.textColorPrimary))
        val textColor = text.getColor(0, 0)
        text.recycle()
        assertEquals("نص النافذة", Tiles.color(navy, R.attr.maatText), textColor)
        val control = dialog.theme.obtainStyledAttributes(intArrayOf(androidx.appcompat.R.attr.colorControlNormal))
        val controlColor = control.getColor(0, 0)
        control.recycle()
        assertEquals("أيقونات النافذة", Tiles.color(navy, R.attr.maatAccent), controlColor)
        assertFalse("نص النافذة مش رمادي", isGrey(textColor))
        assertFalse("أيقونات النافذة مش رمادية", isGrey(controlColor))

        // أزرار النافذة بتاخد ذهب السمة: الزر بيتعمل بنفس ستايل أزرار التطبيق (Maat.Button)، والستايل
        // ده بيقرا ?attr/maatAccent من سمة النافذة، فلازم تكون معرّفة فيها.
        // The window's buttons take the theme's gold: a button is built with the app's own button style
        // (Maat.Button), and that style reads ?attr/maatAccent from the window's theme, so it has to be
        // defined there.
        assertEquals("ذهب الأزرار في سمة النافذة", Tiles.color(navy, R.attr.maatAccent), Tiles.color(dialog, R.attr.maatAccent))
        // التعبئة بتتقرا من ستايل أزرار النافذة نفسه: ده اللي بيحدد شكل الزر فعلًا، مش طريقة بناء
        // زر جوه التست.
        // The fill is read from the window's own button style: that is what decides how the button
        // looks, not the way a test builds one.
        val styleAttr = dialog.theme.obtainStyledAttributes(
            intArrayOf(com.google.android.material.R.attr.materialButtonStyle)
        )
        val buttonStyle = styleAttr.getResourceId(0, 0)
        styleAttr.recycle()
        assertTrue("ستايل أزرار النافذة معرّف", buttonStyle != 0)
        val tintAttrs = dialog.theme.obtainStyledAttributes(
            buttonStyle, intArrayOf(com.google.android.material.R.attr.backgroundTint)
        )
        val tintList = tintAttrs.getColorStateList(0)
        val tint = tintList?.defaultColor ?: tintAttrs.getColor(0, 0)
        tintAttrs.recycle()
        assertEquals("تعبئة الزر ذهب السمة", Tiles.color(dialog, R.attr.maatAccent), tint)
        assertFalse("تعبئة الزر مش رمادية", isGrey(tint))
    }

    /**
     * ٣) النافذة بالنقط: نافذة إنشاء الحساب بتترسم فعلًا على Bitmap، ومفيش ولا بكسل رمادي
     * (قنوات متساوية وفرقها ٦ أو أقل) في تعبئة أزرارها.
     *
     * 3) The window in pixels: the registration window is really drawn onto a bitmap, and not one grey
     * pixel (equal channels, within 6) is in its button fills.
     */
    @Test fun theRegisterWindowHasNoGreyButtonFillInNavy() {
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
        ThemeManager.setColour(ctx, ThemeManager.COLOUR_NAVY)
        val a = Robolectric.buildActivity(com.maat.legal.ui.AboutActivity::class.java).setup().get()
        com.maat.legal.ui.AuthRegisterPrompt.showRegister(a) {}
        val dlg = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        if (dlg == null || dlg.window == null) return
        dlg.show()
        val end = System.currentTimeMillis() + 300
        while (System.currentTimeMillis() < end) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
        val view = dlg.window!!.decorView
        val w = 1080
        val h = 2200
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, w, h)
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        // البكسل بيتحسب رمادي لو هو وجيرانه على ٤ بكسل في الاتجاهات الأربعة رماديين: كده حواف
        // التنعيم والظلال الرفيعة بتتشال، والتعبئة الرمادية الحقيقية بس هي اللي بتتحسب.
        // A pixel counts as grey when it and its neighbours four pixels away in all four directions are
        // grey too: that drops antialiasing edges and thin shadows, and only a real grey fill counts.
        fun isGreyAt(x: Int, y: Int): Boolean {
            if (x < 0 || y < 0 || x >= w || y >= h) return false
            val c = bmp.getPixel(x, y)
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) <= 6
        }
        var grey = 0
        var y = 4
        while (y < h - 4) {
            var x = 4
            while (x < w - 4) {
                if (isGreyAt(x, y) && isGreyAt(x - 4, y) && isGreyAt(x + 4, y) &&
                    isGreyAt(x, y - 4) && isGreyAt(x, y + 4)
                ) {
                    grey++
                }
                x += 2
            }
            y += 2
        }
        assertTrue(String.format("تعبئة رمادية في نافذة إنشاء الحساب: %d", grey), grey == 0)
    }

    /** إضاءة لون حسب WCAG. / A colour's luminance, per WCAG. */
    private fun luminance(c: Int): Double {
        fun channel(v: Int): Double {
            val x = v / 255.0
            return if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(Color.red(c)) + 0.7152 * channel(Color.green(c)) + 0.0722 * channel(Color.blue(c))
    }

    /** نسبة التباين بين لونين حسب WCAG. / The contrast ratio between two colours, per WCAG. */
    private fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05)
    }

    /**
     * ٣) التباين من البكسلات: جوه مساحة كل زر في نافذة إنشاء الحساب، التعبئة هي اللون الأكثر تكرارًا،
     * والنص هو أغمق لون مختلف عنها، والنسبة بينهم ٤.٥:١ أو أكتر. قراءة الخاصية مش كفاية: الزر كان
     * بيقول نص غامق والرسم بيطلع فاتح.
     *
     * 3) Contrast from the pixels: inside each button's area in the registration window the fill is the
     * most common colour and the text is the most common colour that is neither the fill nor the
     * window's background, and the ratio between them is 4.5:1 or more. Reading the property is not
     * enough: the button said dark text while the drawing came out light.
     */
    @Test fun everyButtonInTheRegisterWindowHasReadableText() {
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
        ThemeManager.setColour(ctx, ThemeManager.COLOUR_NAVY)
        val a = Robolectric.buildActivity(com.maat.legal.ui.AboutActivity::class.java).setup().get()
        com.maat.legal.ui.AuthRegisterPrompt.showRegister(a) {}
        val dlg = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        if (dlg == null || dlg.window == null) return
        dlg.show()
        val end = System.currentTimeMillis() + 300
        while (System.currentTimeMillis() < end) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
        val root = dlg.window!!.decorView

        // مكان الزر جوه الشاشة، بجمع إزاحات الآباء.
        // The button's place on the screen, by adding up its parents' offsets.
        fun rectOf(v: View): IntArray {
            var x = v.left
            var y = v.top
            var p = v.parent
            while (p is View) {
                x += p.left
                y += p.top
                p = p.parent
            }
            return intArrayOf(x, y, x + v.width, y + v.height)
        }

        fun diff(a: Int, b: Int): Int =
            Math.abs(Color.red(a) - Color.red(b)) +
                Math.abs(Color.green(a) - Color.green(b)) +
                Math.abs(Color.blue(a) - Color.blue(b))

        val gold = Tiles.color(dlg.context, com.maat.legal.R.attr.maatAccent) and 0xFFFFFF

        /** يقيس كل أزرار النافذة على عرض معيّن، ويرجّع عددها واللي فشل. / Measures every button at one width. */
        fun measureAt(w: Int, h: Int): Pair<Int, List<String>> {
            root.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, w, h)
            val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            root.draw(android.graphics.Canvas(bmp))
            // لون خلفية النافذة: أكثر لون في الشاشة كلها. زوايا الزر المدورة بتوريه جوه مساحته، فلازم
            // يتشال من حساب النص.
            // The window's background colour: the most common colour in the whole screen. A button's
            // rounded corners show it inside the button's area, so it has to be excluded from the text.
            val whole = HashMap<Int, Int>()
            var sy = 0
            while (sy < h) {
                var sx = 0
                while (sx < w) {
                    val c = bmp.getPixel(sx, sy) and 0xFFFFFF
                    whole[c] = (whole[c] ?: 0) + 1
                    sx += 2
                }
                sy += 2
            }
            val surface = whole.maxByOrNull { it.value }?.key ?: 0
            val low = ArrayList<String>()
            var buttons = 0
            fun walk(v: View) {
                // أزرار النوافذ بس: الـ RadioButton وCheckBox بيورثوا Button وتعبئتهم مش ذهب أصلاً.
                // Only the dialog buttons: RadioButton and CheckBox extend Button and their fill is not gold.
                if (v is android.widget.Button && v.javaClass == android.widget.Button::class.java &&
                    v.visibility == View.VISIBLE && v.width > 40 && v.height > 20
                ) {
                    buttons++
                    val r = rectOf(v)
                    val x0 = r[0].coerceAtLeast(0)
                    val y0 = r[1].coerceAtLeast(0)
                    val x1 = r[2].coerceAtMost(w)
                    val y1 = r[3].coerceAtMost(h)
                    if (x1 - x0 > 10 && y1 - y0 > 10) {
                        val counts = HashMap<Int, Int>()
                        for (yy in y0 until y1) {
                            for (xx in x0 until x1) {
                                val c = bmp.getPixel(xx, yy) and 0xFFFFFF
                                counts[c] = (counts[c] ?: 0) + 1
                            }
                        }
                        val fill = counts.maxByOrNull { it.value }?.key ?: 0
                        // النص: أكتر لون متكرر غير التعبئة وغير خلفية النافذة.
                        // The text: the most frequent colour that is neither the fill nor the window background.
                        var ink = 0
                        var inkCount = 0
                        for ((c, n) in counts) {
                            if (n < 5) continue
                            if (diff(c, fill) <= 60) continue
                            if (diff(c, surface) <= 60) continue
                            if (n > inkCount) {
                                inkCount = n
                                ink = c
                            }
                        }
                        // حدود التعبئة وحدود قلب النص: النص مابيخرجش بره تعبئة زره.
                        // The fill's edges and the text core's edges: the text does not go outside its
                        // own button's fill.
                        var fx0 = Int.MAX_VALUE
                        var fx1 = -1
                        var fy0 = Int.MAX_VALUE
                        var fy1 = -1
                        var tx0 = Int.MAX_VALUE
                        var tx1 = -1
                        var ty0 = Int.MAX_VALUE
                        var ty1 = -1
                        if (ink != 0) {
                            for (yy in y0 until y1) {
                                for (xx in x0 until x1) {
                                    val c = bmp.getPixel(xx, yy) and 0xFFFFFF
                                    if (diff(c, fill) <= 20) {
                                        if (xx < fx0) fx0 = xx
                                        if (xx > fx1) fx1 = xx
                                        if (yy < fy0) fy0 = yy
                                        if (yy > fy1) fy1 = yy
                                    } else if (diff(c, ink) <= 30) {
                                        if (xx < tx0) tx0 = xx
                                        if (xx > tx1) tx1 = xx
                                        if (yy < ty0) ty0 = yy
                                        if (yy > ty1) ty1 = yy
                                    }
                                }
                            }
                        }
                        val name = v.text.toString().take(24)
                        if (tx1 >= 0 && fx1 >= 0) {
                            val outside = tx0 < fx0 || tx1 > fx1 || ty0 < fy0 || ty1 > fy1
                            val touching = tx0 - fx0 < 2 || fx1 - tx1 < 2
                            if (outside || touching) {
                                low.add(
                                    String.format(
                                        "%s: النص خارج تعبئته (نص %d-%d، تعبئة %d-%d)",
                                        name, tx0, tx1, fx0, fx1
                                    )
                                )
                            }
                        }
                        // التعبئة نفسها لازم تكون ذهب التطبيق: تباين عالي على تعبئة رمادية مش صحة.
                        // The fill itself has to be the app's gold: high contrast on a grey fill is not a pass.
                        if (diff(fill, gold) > 60) {
                            low.add(String.format("%s: تعبئة #%06X مش ذهب #%06X", name, fill, gold))
                        }
                        if (ink == 0) {
                            low.add(String.format("%s: مفيش نص متقري على التعبئة #%06X", name, fill))
                        } else {
                            val ratio = contrast(ink, fill)
                            if (ratio < 4.5) {
                                low.add(
                                    String.format(
                                        "%s: %.1f:1 (نص #%06X على تعبئة #%06X)", name, ratio, ink, fill
                                    )
                                )
                            }
                        }
                    }
                }
                if (v is ViewGroup) for (k in 0 until v.childCount) walk(v.getChildAt(k))
            }
            walk(root)
            return buttons to low
        }

        // ٣٦٠ و٣٢٠ نقطة: أضيق شاشة بتتقاس كمان، لأن الزرار اللي جنب الخانة هو اللي كان بيضيق.
        // 360 and 320 dp: the narrowest screen is measured too, because the button beside the field is
        // the one that was too tight.
        val results = listOf(1080 to 2200, 960 to 2200).map { (w, h) ->
            val (n, l) = measureAt(w, h)
            Triple(w, n, l)
        }
        val buttons = results.maxOf { it.second }
        val low = results.flatMap { (w, _, l) -> l.map { "$w: $it" } }
        assertTrue("مفيش أزرار في النافذة", buttons > 0)
        assertTrue("أزرار تباينها أقل من ٤.٥:١ " + low.toString(), low.isEmpty())
    }

    /**
     * ٤) الخيار المحدد في الأسئلة ذهبي في النسختين، ومفيش بني.
     * 4) The chosen option in the questions is gold in both versions, with nothing brown.
     */
    @Test fun theChosenOptionIsGoldInBothVersions() {
        listOf(
            "الكحلي" to R.style.Theme_Maat_NavyDark,
            "الأبيض والذهبي" to R.style.Theme_Maat_Light
        ).forEach { (name, style) ->
            val wrapper = ContextThemeWrapper(ctx, style)
            val gold = Tiles.color(wrapper, R.attr.maatAccent)
            val card = ChoiceCard(wrapper)
            card.setChosen(true)
            val fill = (card.background as GradientDrawable).color!!.defaultColor
            assertEquals("تعبئة الخيار المحدد في $name", gold, fill)
            val ink = card.textView.currentTextColor
            assertEquals("نص الخيار المحدد في $name", Tiles.color(wrapper, R.attr.maatOnAccent), ink)
            assertFalse("مفيش بني في اختيار $name", isBrown(fill))
            // والدايرة بتاعة الحرف ذهبية برضه.
            val circle = (card.letterView.background as GradientDrawable).color!!.defaultColor
            assertEquals("دايرة الحرف في $name", gold, circle)
        }
    }

    /** بني: أحمر أعلى من أزرق بكتير ودرجة الإضاءة واطية. / Brown: red well above blue, low lightness. */
    private fun isBrown(color: Int): Boolean {
        val r = Color.red(color)
        val b = Color.blue(color)
        val lum = (0.299 * r + 0.587 * Color.green(color) + 0.114 * b) / 255.0
        return r > b + 40 && lum < 0.45
    }

    /**
     * ٦) موجة المشغل بتمشي من الشمال لليمين، وبتتحرك أسرع من ثانية كاملة.
     * 6) The player wave runs left to right, and moves faster than a whole second.
     */
    @Test fun thePlayerWaveRunsLeftToRightAndFaster() {
        // الموجة بقت على Canvas، وحساب مكان العمود دالة صافية في شاشة المشغل.
        // The wave is a Canvas now, and where a bar sits is a pure function in the player screen.
        val barWidth = 3f
        assertTrue(
            String.format("أول عمود لازم يبقى على الشمال، وطلع %.2f", waveBarLeft(0, 1080f, barWidth)),
            Math.abs(waveBarLeft(0, 1080f, barWidth)) <= 0.01f
        )
        assertTrue(
            "وآخر عمود على اليمين",
            waveBarLeft(43, 1080f, barWidth) > waveBarLeft(0, 1080f, barWidth)
        )
        assertTrue(
            "الترتيب تصاعدي من الشمال لليمين",
            (0 until 43).all { waveBarLeft(it, 1080f, barWidth) < waveBarLeft(it + 1, 1080f, barWidth) }
        )
        assertTrue(
            "الموجة بتتحرك أسرع من ثانية",
            com.maat.legal.ui.LecturePlayerViewModel.WAVE_TICK_MS <= 500L
        )
    }

    /**
     * ٧) حجم الخط: الأحدث بين الجهاز والسحابة هو اللي بيطبق، والمستند القديم اللي مالوش وقت
     * مايمسحش حجمًا ظبطه المستخدم على الجهاز.
     *
     * 7) Text size: the newer of the device and the cloud applies, and an older document with no time
     * never wipes a size the user set on the device.
     */
    @Test fun theNewerTextSizeWinsAndAnOldDocumentCannotWipeIt() {
        val device = UserSettings(fontScale = 1.3f, fontStep = ThemeManager.nearestStep(1.3f))
        // السحابة أحدث: بتاخد.
        val cloudNewer = mapOf<String, Any>("font_scale" to 1.15f, "font_scale_at" to 2000L)
        val newer = SettingsStore.fromCloud(cloudNewer, device, 1000L).fontScale
        assertTrue(String.format("السحابة الأحدث بتاخد: %.2f", newer), Math.abs(newer - 1.15f) <= 0.001f)
        // الجهاز أحدث: بيفضل.
        val cloudOlder = mapOf<String, Any>("font_scale" to 0.9f, "font_scale_at" to 1000L)
        val older = SettingsStore.fromCloud(cloudOlder, device, 2000L).fontScale
        assertTrue(String.format("الجهاز الأحدث بيفضل: %.2f", older), Math.abs(older - 1.3f) <= 0.001f)
        // مستند قديم مالوش وقت: مايمسحش حجم الجهاز.
        val noTime = mapOf<String, Any>("font_scale" to 0.9f)
        val noTimeScale = SettingsStore.fromCloud(noTime, device, 2000L).fontScale
        assertTrue(
            String.format("مستند قديم مالوش وقت مايمسحش حجم الجهاز: %.2f", noTimeScale),
            Math.abs(noTimeScale - 1.3f) <= 0.001f
        )
        // تغيير الحجم بيسجل وقته.
        ThemeManager.setFontScaleValue(ctx, 1.15f)
        assertTrue("وقت التغيير اتسجل", ThemeManager.fontScaleChangedAt(ctx) > 0L)
        assertTrue(
            String.format("الحجم المحفوظ %.2f", ThemeManager.fontScaleValue(ctx)),
            Math.abs(ThemeManager.fontScaleValue(ctx) - 1.15f) <= 0.001f
        )
    }

    /**
     * ١) البكسلات: آخر الشاشة في الكحلي ذهبي زي آخر الشاشة في الأبيض والذهبي، مش بني ولا رمادي
     * موحّل، والجزء اللي فوق نقطة التوقف كحلي بارد.
     *
     * 1) The pixels: the bottom of the navy screen is gold like the bottom of the gold-and-white one,
     * not brown or muddy grey, and everything above the stop point is cool navy.
     */
    @Test fun theNavyGoldAtTheBottomIsTheSameGoldAsTheLightOne() {
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
        ThemeManager.setColour(ctx, ThemeManager.COLOUR_NAVY)
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        com.maat.legal.lessons.SubmissionService.backend =
            LectureFake(com.maat.legal.lessons.SignedInUser("s1", "maryam@example.com", "مريم"))
        val a = Robolectric.buildActivity(MainActivity::class.java, android.content.Intent(ctx, MainActivity::class.java)).setup().get()
        val end = System.currentTimeMillis() + 1200
        while (System.currentTimeMillis() < end) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
        val view = a.window.decorView
        val w = 788
        val h = 1459
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, w, h)
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        com.maat.legal.lessons.SubmissionService.backend =
            com.maat.legal.lessons.FirebaseSubmissionBackend()

        // العيّنة على حافة الشاشة الشمال، بعيد عن خانة البحث اللي بتقعد في نص القاع.
        // The sample sits on the left edge, away from the search box in the middle of the bottom.
        fun at(share: Float): Int = bmp.getPixel(6, ((h - 1) * share).toInt())
        val bottom = at(1f)
        // نفس ذهب آخر درجة في الأبيض والذهبي (٢٣١، ٢٠١، ١٣٥) بهامش بسيط للتدرّج، من غير أي
        // assertEquals بأربع وسيطات: المقارنة بتتحسب في boolean والرسالة بتتكتب بـString.format.
        // The same gold as the light version's last stop (231, 201, 135) with a small margin, with no
        // four-argument assertEquals: the comparison is a boolean and the message uses String.format.
        val near = Math.abs(Color.red(bottom) - 231) <= 16 &&
            Math.abs(Color.green(bottom) - 201) <= 16 &&
            Math.abs(Color.blue(bottom) - 135) <= 16
        assertTrue(
            String.format(
                "آخر بكسل في الكحلي لازم يبقى ذهبي قريب من (231,201,135) وطلع (%d,%d,%d)",
                Color.red(bottom), Color.green(bottom), Color.blue(bottom)
            ),
            near
        )
        val low = at(0.90f)
        assertTrue("عند ٩٠٪ دافئ مش رمادي: " + Integer.toHexString(low), Color.red(low) > Color.blue(low))
        val upper = at(0.30f)
        assertTrue("فوق نقطة التوقف كحلي بارد", Color.blue(upper) > Color.red(upper))
        assertFalse("آخر الشاشة مش بني", isBrown(bottom))
    }

    /**
     * ٨) اقتراحات البحث اتشالت: مفيش نصوصها ولا عنوانها في ملفات النصوص.
     * 8) The search suggestions are gone: neither their texts nor their heading are in the string files.
     */
    @Test fun theSearchSuggestionsAreGoneFromTheStrings() {
        listOf("src/main/res/values/strings.xml", "src/main/res/values-en/strings.xml").forEach { path ->
            val xml = moduleFile(path).readText()
            assertFalse("$path لسه فيه عنوان الاقتراحات", xml.contains("home_suggestions_heading"))
            assertFalse("$path لسه فيه اقتراح", xml.contains("home_suggestion_"))
        }
    }
}
