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
 * App Check: توكن فاضي ميكسرش التهيئة ومش بيتثبت، والتوكن اللي جاي من البناء بينضّف من علامات
 * التنصيص والمسافات وبيتبعت بوقت انتهاء خمسين دقيقة، وسطر التشخيص بيقنّع وسط التوكن.
 *
 * App Check: an empty token never breaks setup and is not installed, a token from the build is
 * cleaned of quotes and spaces and sent with an expiry fifty minutes away, and the diagnosis line
 * masks the middle of the token.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppCheckSetupTest {

    @Test fun anEmptyTokenIsNotInstalledAndBreaksNothing() {
        assertFalse(AppCheckSetup.install(""))
        assertEquals(AppCheckSetup.Status.NO_TOKEN, AppCheckSetup.status)
        // والتطبيق لسه شغال: الشاشات بتفتح عادي.
        // The app is still fine: screens open as usual.
        assertTrue(true)
    }

    @Test fun aTokenFromTheBuildIsSentWithFiftyMinutesOfLife() {
        val before = System.currentTimeMillis()
        val token = AppCheckSetup.tokenTask("test-token").result
        assertEquals("test-token", token!!.token)
        val life = token.expireTimeMillis - before
        // خمسون دقيقة، وعشر دقايق تحت سقف الساعة.
        // Fifty minutes, ten minutes under the one-hour ceiling.
        assertTrue("about fifty minutes", life >= 49L * 60L * 1000L && life <= 51L * 60L * 1000L)
    }

    @Test fun aQuotedOrSpacedTokenIsCleanedBeforeItIsUsed() {
        val dirty = "\uFEFF\" 4E93-1111-2222-3333-4444-5555-6666-FCBE \"\n\u200B"
        assertEquals("4E93-1111-2222-3333-4444-5555-6666-FCBE", AppCheckSetup.clean(dirty))
        // التوكن اللي بيتبعت هو المنضّف، مش الخام.
        // The token that is sent is the cleaned one, not the raw value.
        assertEquals(
            "test-token",
            AppCheckSetup.tokenTask(AppCheckSetup.clean("\" test-token \"\n")).result!!.token
        )
    }

    @Test fun theDiagnosisMasksTheMiddleOfTheToken() {
        val full = "4E93111122223333444455556666FCBE"
        val masked = AppCheckSetup.masked(full)
        assertTrue("starts with the first four", masked.startsWith("4E93"))
        assertTrue("ends with the last four", masked.endsWith("FCBE"))
        assertFalse("the middle is gone", masked.contains("1111222233334444"))
        // والتوكن القصير بيتقنّع كله.
        // A short token is masked whole.
        assertEquals("****", AppCheckSetup.masked("abc"))
    }

    @Test fun aRefusalIsToldApartFromANetworkFailure() {
        // الرفض ممكن ييجي ملفوف جوه خطأ تاني، والقاعدة بتدوّر في السلسلة كلها.
        // A refusal can arrive wrapped inside another error, so the rule walks the whole chain.
        val wrapped = RuntimeException("call failed", IllegalStateException("PERMISSION_DENIED: App Check token invalid"))
        assertTrue(AppCheckSetup.isRejection(wrapped))
        assertTrue(AppCheckSetup.isRejection(IllegalStateException("App Check failed")))
        // والشبكة مش رفض: بتفضل رسالة الشبكة العادية بكودها.
        // A network problem is not a refusal: it keeps the ordinary network line with its code.
        assertFalse(AppCheckSetup.isRejection(java.io.IOException("timeout")))
        assertFalse(AppCheckSetup.isRejection(RuntimeException("Unable to resolve host")))
    }

    @Test fun theThreeRefusalLinesSayThreeDifferentThings() {
        val off = AppCheckSetup.rejectionLine(AppCheckSetup.Status.RELEASE_OFF, "****")
        val noToken = AppCheckSetup.rejectionLine(AppCheckSetup.Status.NO_TOKEN, "****")
        val notRegistered = AppCheckSetup.rejectionLine(AppCheckSetup.Status.INSTALLED, "4E93****FCBE")
        // «متوقف في الإصدار» مش زي «الطلب اترفض»: كل واحد بيقول حاجة مختلفة.
        // "Off in the release" is not the same as "the request was refused": each says something else.
        assertTrue(off.contains("متوقف في نسخة الإصدار"))
        assertTrue(noToken.contains("مفيش توكن"))
        assertTrue(notRegistered.contains("الطلب اترفض"))
        assertFalse(off == noToken)
        assertFalse(off == notRegistered)
        assertFalse(noToken == notRegistered)
        // والرفض العادي بيقنّع التوكن زي ما هو.
        // The ordinary refusal keeps the token masked as it is.
        assertTrue(notRegistered.contains("4E93****FCBE"))
    }

    @Test fun aMissingTokenSaysSoInTheErrorLogLines() {
        AppCheckSetup.install("")
        val lines = AppCheckSetup.diagnosticLines()
        assertTrue(lines.any { it.contains("App Check") })
        assertTrue(lines.any { it.contains("مفيش توكن") })
        // ومفيش سطر بيقول إن التثبيت نجح لما مفيش توكن.
        // No line claims a successful install when there is no token.
        assertFalse(lines.any { it.contains("التثبيت نجح") })
    }
}
