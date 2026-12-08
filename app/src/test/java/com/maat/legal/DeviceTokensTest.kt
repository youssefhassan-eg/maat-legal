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
    fun theFieldsAreTheThreeTheWorkerReads() {
        val fields = DeviceTokens.fields("tok-1")
        assertEquals(setOf("token", "platform", "updatedAt"), fields.keys)
        assertEquals("tok-1", fields["token"])
        assertEquals("android", fields["platform"])
        assertEquals(DeviceTokens.PLATFORM, fields["platform"])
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
}
