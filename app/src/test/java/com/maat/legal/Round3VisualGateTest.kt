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
import com.maat.legal.ui.AuthPrompt
import com.maat.legal.ui.ChoiceCard
import com.maat.legal.ui.LecturePlayerActivity
import com.maat.legal.ui.Tiles
import com.maat.legal.ui.compose.PAGE_GOLD_TOP
import com.maat.legal.ui.compose.goldWashTop
import com.maat.legal.ui.compose.maatPageStops
import com.maat.legal.util.ThemeManager
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog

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
            assertEquals("النسبة $i زي الأبيض والذهبي", light[i].first, navy[i].first, 0.0001f)
        }
        assertEquals("نقطة توقف الذهبي", 0.62f, PAGE_GOLD_TOP, 0.0001f)
        assertTrue("الذهب بيبدأ بعد نص الشاشة", PAGE_GOLD_TOP > 0.5f)
        assertEquals("التوهج بيبدأ من نفس النقطة", 800f * PAGE_GOLD_TOP, goldWashTop(800f), 0.01f)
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
            assertEquals("الدرجة $i", compose[i], offsets[i], 0.001f)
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
     * ٣) نوافذ الدخول في الكحلي: النص بلون نص الشاشة والأيقونات بذهبي، مفيش رمادي.
     * 3) The sign-in windows in navy: the text is the screen's text colour and the icons are gold,
     * with no grey.
     */
    @Test fun theSignInWindowHasNoGreyInNavy() {
        ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
        ThemeManager.setColour(ctx, ThemeManager.COLOUR_NAVY)
        val a = Robolectric.buildActivity(com.maat.legal.ui.AboutActivity::class.java).setup().get()
        AuthPrompt.showSignIn(a) {}
        val dlg = ShadowAlertDialog.getLatestAlertDialog()
        assertNotNull("نافذة الدخول اتفتحت", dlg)

        val theme = dlg!!.context.theme
        val text = theme.obtainStyledAttributes(intArrayOf(android.R.attr.textColorPrimary))
        val textColor = text.getColor(0, 0)
        text.recycle()
        assertEquals("نص النافذة بلون نص الشاشة", Tiles.color(a, R.attr.maatText), textColor)

        val control = theme.obtainStyledAttributes(intArrayOf(androidx.appcompat.R.attr.colorControlNormal))
        val controlColor = control.getColor(0, 0)
        control.recycle()
        assertEquals("أيقونات النافذة ذهبية", Tiles.color(a, R.attr.maatAccent), controlColor)

        val greys = ArrayList<String>()
        fun walk(v: View) {
            if (v is TextView && v.visibility == View.VISIBLE && isGrey(v.currentTextColor)) {
                greys.add(v.text.toString().take(30) + " #" + Integer.toHexString(v.currentTextColor))
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(dlg.window!!.decorView)
        assertTrue("في نصوص رمادية في نافذة الدخول: $greys", greys.isEmpty())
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
        val wave = LecturePlayerActivity.WaveView(ctx)
        assertEquals("أول عمود على الشمال", 0f, wave.barLeft(0, 1080), 0.01f)
        assertTrue("وآخر عمود على اليمين", wave.barLeft(43, 1080) > wave.barLeft(0, 1080))
        assertTrue(
            "الترتيب تصاعدي من الشمال لليمين",
            (0 until 43).all { wave.barLeft(it, 1080) < wave.barLeft(it + 1, 1080) }
        )
        assertTrue("الموجة بتتحرك أسرع من ثانية", LecturePlayerActivity.WAVE_TICK_MS <= 500L)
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
        assertEquals(1.15f, SettingsStore.fromCloud(cloudNewer, device, 1000L).fontScale, 0.001f)
        // الجهاز أحدث: بيفضل.
        val cloudOlder = mapOf<String, Any>("font_scale" to 0.9f, "font_scale_at" to 1000L)
        assertEquals(1.3f, SettingsStore.fromCloud(cloudOlder, device, 2000L).fontScale, 0.001f)
        // مستند قديم مالوش وقت: مايمسحش حجم الجهاز.
        val noTime = mapOf<String, Any>("font_scale" to 0.9f)
        assertEquals(1.3f, SettingsStore.fromCloud(noTime, device, 2000L).fontScale, 0.001f)
        // تغيير الحجم بيسجل وقته.
        ThemeManager.setFontScaleValue(ctx, 1.15f)
        assertTrue("وقت التغيير اتسجل", ThemeManager.fontScaleChangedAt(ctx) > 0L)
        assertEquals(1.15f, ThemeManager.fontScaleValue(ctx), 0.001f)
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
