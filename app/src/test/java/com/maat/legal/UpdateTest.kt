package com.maat.legal

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.Button
import android.widget.TextView
import com.maat.legal.ui.SettingsActivity
import com.maat.legal.update.ReleaseInfo
import com.maat.legal.update.UpdateChecker
import com.maat.legal.util.toArabicDigitsOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
class UpdateTest {

    @After fun tearDown() { UpdateChecker.sourceOverride = null }

    private fun shot(a: Activity, name: String) {
        val decor = a.window.decorView
        val w = 1080
        val h = 2200
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        java.io.FileOutputStream("/tmp/$name.png").use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val release = """{"tag_name":"v18","body":"إصلاح الإرسال","assets":[{"name":"notes.txt","browser_download_url":"https://example.invalid/n.txt","size":1},{"name":"maat-v18.apk","browser_download_url":"https://example.invalid/maat-v18.apk","size":11809369}]}"""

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

    @Test fun newerMeansAHigherVersionCodeOnly() {
        assertTrue(UpdateChecker.isNewer(ReleaseInfo(18, "v18", "u", "", 1), 17))
        assertTrue(!UpdateChecker.isNewer(ReleaseInfo(17, "v17", "u", "", 1), 17))
        assertTrue(!UpdateChecker.isNewer(null, 17))
    }

    @Test fun settingsSaysYouAreOnTheLatestVersion() {
        UpdateChecker.sourceOverride = { Result.success(ReleaseInfo(17, "v17", "https://example.invalid/maat-v17.apk", "", 1)) }
        val a = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        a.findViewById<Button>(R.id.updateCheck).performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals(a.getString(R.string.update_none, toArabicDigitsOf(17)), a.findViewById<TextView>(R.id.updateStatus).text.toString())
        assertEquals(View.GONE, a.findViewById<Button>(R.id.updateInstall).visibility)
        shot(a, "settings_update_latest")
    }

    @Test fun settingsOffersTheNewerVersionWithADownloadButton() {
        UpdateChecker.sourceOverride = { Result.success(ReleaseInfo(18, "v18", "https://example.invalid/maat-v18.apk", "", 11809369)) }
        val a = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        a.findViewById<Button>(R.id.updateCheck).performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val install = a.findViewById<Button>(R.id.updateInstall)
        assertEquals(View.VISIBLE, install.visibility)
        assertTrue(a.findViewById<TextView>(R.id.updateStatus).text.toString().contains("١٨"))
        assertTrue(install.text.toString().contains("١٨"))
        assertTrue(install.isFocusable)
        shot(a, "settings_update_available")
    }

    @Test fun aFailedCheckSaysWhy() {
        UpdateChecker.sourceOverride = { Result.failure(IllegalStateException("HTTP 404")) }
        val a = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        a.findViewById<Button>(R.id.updateCheck).performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val text = a.findViewById<TextView>(R.id.updateStatus).text.toString()
        assertTrue(text, text.contains("HTTP 404"))
        assertTrue(text, text.startsWith(a.getString(R.string.update_failed)))
    }
}
