package com.maat.legal

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.Button
import android.widget.TextView
import com.maat.legal.ui.SettingsActivity
import com.maat.legal.update.ReleaseInfo
import com.maat.legal.update.UpdateCenter
import com.maat.legal.update.UpdateChecker
import com.maat.legal.util.toArabicDigits
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class UpdateTest {
    // الشاشة بقت Compose، فالفحص بيقرا اللي الشاشة بترسمه زي ما TalkBack بيشوفه.
    // The screen is Compose now, so the test reads what the screen draws, the way TalkBack sees it.
    @get:Rule val rule = createAndroidComposeRule<SettingsActivity>()


    /** الحالة عايشة في UpdateCenter، فكل اختبار بيبدأ من الأول. / The state lives in UpdateCenter, so each test starts clean. */
    @Before fun setUp() {
        UpdateCenter.reset()
        // زيه زي UpdateActivityTest: التنزيل الافتراضي وهمي بيكمّلش، فمفيش تست بيلمس الشبكة ولا
        // بيسيب خيط حقيقي يرجّع نتيجة بعد ما يخلص. التست اللي عايز التنزيل يخلص بيحط الوهمي بتاعه.
        // The same rule as UpdateActivityTest: the default download is a fake that never completes,
        // so no test touches the network or leaves a real thread answering after it ends. A test that
        // needs a finished download sets its own fake.
        UpdateCenter.downloaderOverride = { _, _, _, _, _ -> }
    }

    @After fun tearDown() {
        UpdateCenter.stopObserving()
        UpdateChecker.sourceOverride = null
        UpdateCenter.downloaderOverride = null
        UpdateCenter.reset()
    }

    private fun shot(a: Activity, name: String) {
        val decor = a.window.decorView
        val w = 1080
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val sv = findScroll(decor)
        val target: View = sv?.getChildAt(0) ?: decor
        target.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        target.layout(0, 0, w, target.measuredHeight)
        val h = target.measuredHeight
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(android.graphics.Color.WHITE)
        target.draw(c)
        java.io.FileOutputStream("/tmp/$name.png").use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun findScroll(v: View): android.widget.ScrollView? {
        if (v is android.widget.ScrollView) return v
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findScroll(v.getChildAt(i))?.let { return it }
        return null
    }

    private val release = """{"tag_name":"v18","body":"إصلاح الإرسال","assets":[{"name":"notes.txt","browser_download_url":"https://example.invalid/n.txt","size":1}, {"name":"maat-v18.apk","browser_download_url":"https://example.invalid/maat-v18.apk","size":11809369}]}"""

    @Test fun readsTheApkAssetAndItsVersion() {
        val info = UpdateChecker.parse(release)!!
        assertEquals(18, info.versionCode)
        assertEquals("v18", info.tag)
        assertEquals("https://example.invalid/maat-v18.apk", info.apkUrl)
        assertEquals(11809369L, info.sizeBytes)
        assertEquals("إصلاح الإرسال", info.notes)
    }

    @Test fun rejectsAReleaseWithNoApkOrNoVersionNumber() {
        assertNull(UpdateChecker.parse("""{"tag_name":"v18","assets":[{"name":"a.txt","browser_download_url":"https://example.invalid/a"}]}"""))
        assertNull(UpdateChecker.parse("""{"tag_name":"release","assets":[{"name":"a.apk","browser_download_url":"https://example.invalid/a.apk"}]}"""))
        assertNull(UpdateChecker.parse("not json"))
    }

    @Test fun aTagWithLettersStillReadsItsNumber() {
        // تاج فيه حروف أو نقطة بيتقرا رقمه، ومش بيرجع «مفيش تحديث» بالسكوت.
        // A tag with letters or a dot still reads its number, instead of quietly saying "no update".
        assertEquals(29, UpdateChecker.tagVersionCode("v29"))
        assertEquals(29, UpdateChecker.tagVersionCode("29"))
        assertEquals(29, UpdateChecker.tagVersionCode("29.1"))
        assertEquals(30, UpdateChecker.tagVersionCode("v30-beta"))
        assertEquals(31, UpdateChecker.tagVersionCode(" V31 "))
        assertNull(UpdateChecker.tagVersionCode("release"))
        assertNull(UpdateChecker.tagVersionCode(""))
        // والتاج الغلط بيوصل كفشل واضح، مش نجاح فاضي.
        // A bad tag comes back as a clear failure, not an empty success.
        val bad = UpdateChecker.parseResult("""{"tag_name":"release","assets":[]}""")
        assertTrue(bad.isFailure)
        // ومفيش APK معناه نجاح بـnull: مفيش حاجة تتنزّل، ومش خطأ.
        // No APK means success with null: nothing to install, and not an error.
        val noApk = UpdateChecker.parseResult("""{"tag_name":"v18","assets":[]}""")
        assertTrue(noApk.isSuccess)
        assertNull(noApk.getOrNull())
        // والرد المش JSON فشل كمان.
        // A non-JSON answer is a failure too.
        assertTrue(UpdateChecker.parseResult("not json").isFailure)
    }

    @Test fun newerMeansAHigherVersionCodeOnly() {
        assertTrue(UpdateChecker.isNewer(ReleaseInfo(18, "v18", "u", "", 1), 17))
        assertTrue(!UpdateChecker.isNewer(ReleaseInfo(17, "v17", "u", "", 1), 17))
        assertTrue(!UpdateChecker.isNewer(null, 17))
    }

    private fun s(id: Int, vararg args: Any) = rule.activity.getString(id, *args)

    private fun check() {
        rule.onNodeWithText(s(R.string.update_check)).performClick()
        rule.waitForIdle()
    }

    @Test fun settingsSaysYouAreOnTheLatestVersion() {
        UpdateChecker.sourceOverride = { Result.success(ReleaseInfo(BuildConfig.VERSION_CODE, "v", "https://example.invalid/maat.apk", "", 1, displayVersion = "1.2")) }
        check()
        rule.onNodeWithText(s(R.string.update_none, BuildConfig.VERSION_NAME)).assertExists()
        // مفيش صف تنزيل لما مفيش نسخة أحدث.
        // There is no download row when there is no newer version.
        rule.onNodeWithText(s(R.string.update_download, "1.2".toArabicDigits())).assertDoesNotExist()
    }

    /**
     * الدكتور (١٨ ديسمبر): «لما الشخص بيحدّث من الإعدادات، الشاشة مابتظهرش». فالفحص اللي بيلاقي نسخة
     * أحدث بيفتح شاشة التحديث الكاملة، ومفيش زرار تنزيل ولا نسبة جوه الإعدادات.
     *
     * The doctor (18 December): updating from the settings did not show the screen. So a check that
     * finds a newer version opens the full update screen, with no download button and no percentage
     * inside the settings.
     */
    @Test fun theNewerVersionOpensTheUpdateScreenInsteadOfADownloadButton() {
        UpdateChecker.sourceOverride = { Result.success(ReleaseInfo(BuildConfig.VERSION_CODE +1, "v", "https://example.invalid/maat.apk", "", 11809369, displayVersion = "1.2")) }
        check()
        rule.onNodeWithText(s(R.string.update_available, "1.2".toArabicDigits())).assertExists()
        // مفيش زرار تنزيل ولا نسبة في الإعدادات.
        rule.onNodeWithText(s(R.string.update_download, "1.2".toArabicDigits())).assertDoesNotExist()
        rule.onNodeWithText(s(R.string.update_downloading, (0).toArabicDigits())).assertDoesNotExist()
        // ورقم البناء مابيتقالش في الشاشة.
        // And the build number is not said on the screen.
        rule.onNodeWithText((BuildConfig.VERSION_CODE + 1).toArabicDigits(), substring = true).assertDoesNotExist()
        // والشاشة الكاملة هي اللي اتفتحت.
        val started = org.robolectric.Shadows.shadowOf(rule.activity).nextStartedActivity
        assertEquals(
            "الفحص بيفتح شاشة التحديث الكاملة",
            com.maat.legal.ui.UpdateActivity::class.java.name,
            started?.component?.className
        )
    }

    /**
     * التنزيل بقى في شاشة التحديث، فالإعدادات بتقول إنه شغال بجملة ثابتة من غير نسبة ولا عدّاد —
     * وده اللي الدكتور رفضه: «بيبقى في شريط في الإعدادات بيعد بس». وإعادة الشاشة (تغيير خط أو ثيم)
     * مابتضيّعش الجملة، والفحص مابيرجعش يشتغل من نفسه.
     *
     * The download lives on the update screen now, so the settings say it is running in one steady line
     * with no percentage and no counter — which is what the doctor rejected. A rebuilt screen (a font
     * or theme change) keeps that line, and the check does not restart by itself.
     */
    @Test fun theSettingsSaysTheDownloadIsRunningWithoutCounting() {
        var progress: ((Int) -> Unit)? = null
        UpdateCenter.downloaderOverride = { _, _, _, onProgress, _ -> progress = onProgress }
        val info = ReleaseInfo(BuildConfig.VERSION_CODE + 1, "v", "https://example.invalid/maat.apk", "", 1, displayVersion = "1.2")
        UpdateChecker.sourceOverride = { Result.success(info) }
        check()
        // الشاشة الكاملة هي اللي بتنزّل، والتنزيل بيمشي وهو بعيد عن الإعدادات.
        UpdateCenter.download(rule.activity, info)
        progress?.invoke(40)
        rule.waitForIdle()
        rule.onNodeWithText(s(R.string.update_downloading_start)).assertExists()
        rule.onNodeWithText(s(R.string.update_downloading, (40).toArabicDigits())).assertDoesNotExist()
        rule.onNodeWithText(s(R.string.update_percent, (40).toArabicDigits())).assertDoesNotExist()

        // الشاشة بتتعاد زي ما بيحصل مع تغيير الخط، والجملة الثابتة بتفضل.
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        rule.onNodeWithText(s(R.string.update_downloading_start)).assertExists()
        rule.onNodeWithText(s(R.string.update_checking)).assertDoesNotExist()
    }

    @Test fun aFailedCheckSaysWhy() {
        UpdateChecker.sourceOverride = { Result.failure(IllegalStateException("HTTP 404")) }
        check()
        rule.onNodeWithText(s(R.string.update_failed) + " (HTTP 404)", substring =true).assertExists()
    }
}
