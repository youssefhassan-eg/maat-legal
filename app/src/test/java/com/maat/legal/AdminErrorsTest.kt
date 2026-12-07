package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.AdminErrors
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * رفض فايربيس بيطلع على الشاشة بسبب بالنص، والرمز الحقيقي بيفضل معاه.
 *
 * A Firebase refusal reaches the screen with a reason in words, and the real code stays beside it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class AdminErrorsTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    private fun backend(verified: Boolean): AdminFake {
        val fb = AdminFake(SignedInUser("adm", "doc@example.com"))
        fb.verified = verified
        SubmissionService.backend = fb
        return fb
    }

    private fun denied() = IllegalStateException("PERMISSION_DENIED")

    @Test fun aRefusalOnAnUnverifiedEmailSaysTheEmailNeedsActivating() {
        backend(verified = false)
        val line = AdminErrors.code(ctx, denied())
        assertTrue("الرمز ظاهر: $line", line.startsWith("PERMISSION_DENIED"))
        assertTrue("والسبب بالنص: $line", line.contains(ctx.getString(R.string.rules_email_unverified)))
    }

    @Test fun aRefusalOnAVerifiedAccountNamesTheMissingPermission() {
        backend(verified = true)
        val line = AdminErrors.code(ctx, denied())
        assertTrue("الرمز ظاهر: $line", line.startsWith("PERMISSION_DENIED"))
        assertTrue("والسبب بالنص: $line", line.contains(ctx.getString(R.string.rules_role_missing)))
        assertFalse(
            "الحساب الموثّق مش بيقولوا له إن إيميله مش موثّق",
            line.contains(ctx.getString(R.string.rules_email_unverified))
        )
    }

    @Test fun anotherFailureKeepsItsCodeAndGetsNoExplanation() {
        backend(verified = false)
        assertEquals("UNAVAILABLE", AdminErrors.code(ctx, IllegalStateException("UNAVAILABLE")))
        assertEquals("RESOURCE_EXHAUSTED", AdminErrors.code(ctx, IllegalStateException("RESOURCE_EXHAUSTED")))
    }

    @Test fun theRefusalIsRecognisedFromTheCodeNotTheExceptionType() {
        assertTrue(AdminErrors.refused("PERMISSION_DENIED"))
        assertTrue(AdminErrors.refused("permission_denied"))
        assertFalse(AdminErrors.refused("UNAVAILABLE"))
        assertFalse(AdminErrors.refused("NOT_FOUND"))
    }

    @Test fun theDeniedLineTellsTheTwoCausesApart() {
        assertEquals(
            "إيميل مش موثّق",
            ctx.getString(R.string.admin_needs_verified_email),
            AdminErrors.deniedLine(ctx, verified = false)
        )
        assertEquals(
            "حساب مش أدمن",
            ctx.getString(R.string.admin_denied),
            AdminErrors.deniedLine(ctx, verified = true)
        )
    }

    @After fun tearDown() {
        SubmissionService.backend = com.maat.legal.lessons.FirebaseSubmissionBackend()
    }
}
