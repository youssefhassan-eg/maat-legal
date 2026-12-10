package com.maat.legal

import com.maat.legal.update.UpdateChecker
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * اختيار الأصل حسب معمارية الجهاز.
 *
 * الريلز فيها نسخة لكل معمارية، والكود القديم كان بياخد أول أصل .apk في الترتيب لكل حد، فالتليفون
 * الـ٣٢ بت كان بينزّل نسخة arm64 وأندرويد يرفضها («التطبيق غير متوافق مع هاتفك»). التستات دي بتغطي
 * الجهاز اللي بيدعم arm64 بس، واللي بيدعم v7a بس، واللي بيدعم الاتنين، واللي مالوش تطابق، وحالة إن
 * الأصل المطلوب مش موجود على الريلز.
 *
 * Picking the asset by the device's ABI. The release carries one APK per ABI, and the old code took
 * the first .apk in the list for everybody, so a 32-bit phone downloaded the arm64 build and Android
 * refused it. These cover an arm64-only device, a v7a-only device, a device that supports both, a
 * device with no match, and a release that lacks the asset the device wants.
 */
// Robolectric بيشغّل org.json الحقيقي. من غيره كلاسّات أندرويد في تستات الوحدة مقطوعة (not mocked)،
// فـJSONObject بيرمي استثناء وكل تست بيرجع «مفيش تحديث».
// Robolectric brings the real org.json. Without it the Android classes are stubbed out ("not mocked")
// in unit tests, so JSONObject throws and every case reads as "no update".
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AbiAssetTest {

    private val arm64Url = "https://example.test/app-arm64-v8a-release.apk"
    private val v7aUrl = "https://example.test/app-armeabi-v7a-release.apk"

    /** ريلز فيها النسختين، والـsha256 مكتوب قبلهم زي ما جيت هاب بيرجّعهم. */
    private fun release(both: Boolean = true): String {
        val arm64 = if (both) """{"name":"app-arm64-v8a-release.apk","browser_download_url":"$arm64Url","size":100,"digest":"sha256:aa"}""" else ""
        val v7a = """{"name":"app-armeabi-v7a-release.apk","browser_download_url":"$v7aUrl","size":90,"digest":"sha256:bb"}"""
        val assets = if (both) "$arm64,$v7a" else v7a
        return """{"tag_name":"v36","body":"notes","assets":[
            {"name":"app-arm64-v8a-release.apk.sha256","browser_download_url":"https://example.test/x.sha256","size":10},
            $assets]}"""
    }

    @After fun tearDown() { UpdateChecker.abisOverride = null }

    @Test fun aSixtyFourBitPhoneGetsTheArm64Build() {
        UpdateChecker.abisOverride = { listOf("arm64-v8a", "armeabi-v7a") }
        val info = UpdateChecker.parse(release())
        assertNotNull("the release carries an APK", info)
        assertEquals(arm64Url, info!!.apkUrl)
    }

    @Test fun aThirtyTwoBitPhoneGetsTheV7aBuildEvenThoughArm64ComesFirstInTheList() {
        UpdateChecker.abisOverride = { listOf("armeabi-v7a") }
        val info = UpdateChecker.parse(release())
        assertNotNull(info)
        assertEquals("a 32-bit phone must not be handed the arm64 build", v7aUrl, info!!.apkUrl)
    }

    @Test fun aPhoneThatSupportsBothTakesTheFirstOneItLists() {
        UpdateChecker.abisOverride = { listOf("arm64-v8a", "armeabi-v7a") }
        val info = UpdateChecker.parse(release())
        assertNotNull(info)
        assertEquals(arm64Url, info!!.apkUrl)
    }

    @Test fun aPhoneWithNoMatchingAbiStillGetsAnApk() {
        UpdateChecker.abisOverride = { listOf("x86_64", "x86") }
        val info = UpdateChecker.parse(release())
        assertNotNull("no match falls back to the first APK, it does not fail", info)
        assertEquals(arm64Url, info!!.apkUrl)
    }

    @Test fun aReleaseWithoutTheWantedAssetFallsToTheNextOneTheDeviceSupports() {
        UpdateChecker.abisOverride = { listOf("arm64-v8a", "armeabi-v7a") }
        val info = UpdateChecker.parse(release(both = false))
        assertNotNull(info)
        assertEquals("the release only has v7a, so v7a is what installs", v7aUrl, info!!.apkUrl)
    }

    @Test fun aReleaseWithNoApkAtAllIsNoUpdate() {
        UpdateChecker.abisOverride = { listOf("arm64-v8a") }
        val info = UpdateChecker.parse(
            """{"tag_name":"v37","assets":[{"name":"notes.txt","browser_download_url":"https://example.test/n.txt"}]}"""
        )
        assertEquals(null, info)
    }
}
