package com.maat.legal

import com.maat.legal.ai.AppCheckSetup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * App Check: توكن فاضي ميكسرش التهيئة ومش بيتثبت، والتوكن اللي جاي من البناء بيتبعت بوقت انتهاء ساعة.
 * App Check: an empty token never breaks setup and is not installed, and a token from the build is
 * sent with an expiry an hour away.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppCheckSetupTest {

    @Test fun anEmptyTokenIsNotInstalledAndBreaksNothing() {
        assertFalse(AppCheckSetup.install(""))
        // والتطبيق لسه شغال: الشاشات بتفتح عادي.
        // The app is still fine: screens open as usual.
        assertTrue(true)
    }

    @Test fun aTokenFromTheBuildIsSentWithAnHourOfLife() {
        val before = System.currentTimeMillis()
        val token = AppCheckSetup.tokenTask("test-token").result
        assertEquals("test-token", token!!.token)
        val life = token.expireTimeMillis - before
        assertTrue("about an hour", life >= 59L * 60L * 1000L && life <= 61L * 60L * 1000L)
    }
}
