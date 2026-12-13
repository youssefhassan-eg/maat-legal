package com.maat.legal

import com.maat.legal.calls.DeviceTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * توكن الجهاز: المسار اللي الـWorker بيدوّر فيه، والحقول اللي بيقراها، وإن التسجيل مابيحاولش من غير
 * حساب، وإن آخر توكن بيتحفظ عشان يتمسح عند الخروج.
 *
 * The device token: the path the Worker looks in, the fields it reads, that registering does nothing
 * without an account, and that the last token is kept so sign-out can delete it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DeviceTokensTest {

    private fun context() = org.robolectric.RuntimeEnvironment.getApplication()

    @Test
    fun theDocumentSitsUnderTheUserWithTheTokenAsItsName() {
        assertEquals("users/uid-9/devices/tok-1", DeviceTokens.docPath("uid-9", "tok-1"))
    }

    @Test
    fun theFieldsAreTheOnesTheWorkerReadsPlusTheAppVersion() {
        val fields = DeviceTokens.fields("tok-1")
        assertEquals(setOf("token", "platform", "versionCode", "versionName", "updatedAt"), fields.keys)
        assertEquals("tok-1", fields["token"])
        assertEquals("android", fields["platform"])
        assertEquals(DeviceTokens.PLATFORM, fields["platform"])
        // النسخة جاية من البناء نفسه، مش مكتوبة بإيد. / The version comes from the build, not typed by hand.
        assertEquals(com.maat.legal.BuildConfig.VERSION_CODE, fields["versionCode"])
        assertEquals(com.maat.legal.BuildConfig.VERSION_NAME, fields["versionName"])
    }

    @Test
    fun registeringWithNoAccountDoesNothingAndSaysSo() {
        var answer: Boolean? = null
        DeviceTokens.sync(context()) { answer = it }
        assertEquals("no account means no token is written", false, answer)
    }

    @Test
    fun signingOutWithNoAccountDoesNothingAndSaysSo() {
        var answer: Boolean? = null
        DeviceTokens.forget(context()) { answer = it }
        assertEquals(false, answer)
    }

    @Test
    fun theLastTokenIsKeptForSignOut() {
        DeviceTokens.remember(context(), "tok-7")
        assertEquals("tok-7", DeviceTokens.lastToken(context()))
    }

    @Test
    fun aRotatedTokenWithNoAccountIsNotWritten() {
        DeviceTokens.onNewToken(context(), "tok-9")
        assertTrue("nothing crashed and nothing was kept", DeviceTokens.lastToken(context()) != "tok-9")
        assertFalse(DeviceTokens.lastToken(context()) == "tok-9")
    }

    @Test
    fun aRefusedWriteIsTriedTwiceAndThenRecorded() {
        val tries = java.util.concurrent.atomic.AtomicInteger(0)
        DeviceTokens.writeOverride = { _, _, done -> tries.incrementAndGet(); done(false) }
        try {
            var answer: Boolean? = null
            DeviceTokens.writeAndRecord(context(), "uid-9", "tok-9") { answer = it }
            assertEquals("الكتابة بتتعاد مرة / the write is tried twice", 2, tries.get())
            assertEquals("وبعدها بتقول فشل / then it reports the failure", false, answer)
            assertTrue(
                "الفشل بيتسجل في سجل الأخطاء / the failure is written into the error log",
                com.maat.legal.util.ErrorLog.recent(context()).any { it.contains("device_token") }
            )
        } finally {
            DeviceTokens.writeOverride = null
        }
    }

    @Test
    fun aSecondTryThatWorksKeepsTheTokenAndRecordsNothing() {
        val tries = java.util.concurrent.atomic.AtomicInteger(0)
        DeviceTokens.writeOverride = { _, _, done ->
            done(tries.incrementAndGet() > 1)
        }
        try {
            var answer: Boolean? = null
            DeviceTokens.writeAndRecord(context(), "uid-9", "tok-9") { answer = it }
            assertEquals(2, tries.get())
            assertEquals("المحاولة التانية نجحت / the second try worked", true, answer)
            assertFalse(
                "ومفيش فشل بيتسجل / and no failure is recorded",
                com.maat.legal.util.ErrorLog.recent(context()).any { it.contains("device_token") }
            )
        } finally {
            DeviceTokens.writeOverride = null
        }
    }
}
