package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.auth.FirebaseAuthException
import com.maat.legal.ui.AuthMessages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * سطر الفشل بيتبنى على كود فايربيس الحقيقي، والكود بيظهر دايمًا حتى لو مش معروف عندنا.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class AuthMessagesTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    private fun line(code: String, message: String = "detail") =
        AuthMessages.describe(ctx, FirebaseAuthException(code, message))

    @Test fun everyReasonGetsItsOwnLine() {
        val codes = listOf(
            "ERROR_WRONG_PASSWORD",
            "ERROR_INVALID_CREDENTIAL",
            "INVALID_LOGIN_CREDENTIALS",
            "ERROR_USER_NOT_FOUND",
            "ERROR_OPERATION_NOT_ALLOWED",
            "ERROR_USER_DISABLED",
            "ERROR_QUOTA_EXCEEDED",
            "ERROR_APP_NOT_AUTHORIZED",
            "ERROR_WEAK_PASSWORD",
            "ERROR_EMAIL_ALREADY_IN_USE",
            "ERROR_INVALID_EMAIL",
            "ERROR_NETWORK_REQUEST_FAILED"
        )
        val lines = codes.associateWith { line(it) }
        // التلاتة دول فايربيس بترجعهم لنفس الحالة: كلمة مرور غلط، أو حساب معمول بجوجل مفيش له كلمة.
        // These three come back for the same situation: a wrong password, or a Google account with none.
        assertEquals(
            "تلات أكواد الحساب اللي مفيش له كلمة مرور سطر واحد",
            1,
            setOf(
                lines["ERROR_WRONG_PASSWORD"],
                lines["ERROR_INVALID_CREDENTIAL"],
                lines["INVALID_LOGIN_CREDENTIALS"]
            ).size
        )
        assertEquals("كل سبب مختلف له سطر مختلف", 10, lines.values.toSet().size)
        assertFalse(
            "مفيش سطر عام بينهم",
            lines.values.any { it.startsWith(ctx.getString(R.string.auth_failed)) }
        )
    }

    @Test fun theCodeIsAlwaysOnTheLineEvenWhenWeDoNotKnowIt() {
        listOf(
            "ERROR_WRONG_PASSWORD",
            "ERROR_USER_NOT_FOUND",
            "ERROR_OPERATION_NOT_ALLOWED",
            "ERROR_USER_DISABLED",
            "ERROR_QUOTA_EXCEEDED",
            "ERROR_APP_NOT_AUTHORIZED",
            "ERROR_SOMETHING_NEW"
        ).forEach { code ->
            val text = line(code)
            assertTrue("الكود $code ظاهر على الشاشة: $text", text.contains("($code"))
        }
    }

    /**
     * الأسماء المستعارة بتتعرض بالكود القانوني، فالحالة الواحدة بتبقى سطر واحد.
     * The aliases display the canonical code, so one situation stays one line.
     */
    @Test fun theAliasCodesShowTheCanonicalCode() {
        for (code in listOf("ERROR_INVALID_CREDENTIAL", "INVALID_LOGIN_CREDENTIALS")) {
            val text = line(code)
            assertTrue("الكود القانوني ظاهر للاسم المستعار $code: $text", text.contains("(ERROR_WRONG_PASSWORD)"))
            assertEquals(text, line("ERROR_WRONG_PASSWORD"))
        }
    }

    @Test fun theNoPasswordCasePointsAtGoogle() {
        val text = line("ERROR_WRONG_PASSWORD", "The password is invalid or the user does not have a password.")
        assertEquals(
            ctx.getString(R.string.auth_password_or_google) + " (ERROR_WRONG_PASSWORD)",
            text
        )
    }

    @Test fun anUnknownCodeKeepsTheServerText() {
        val text = line("ERROR_SOMETHING_NEW", "the server said no")
        assertTrue("السطر العام الأول: $text", text.startsWith(ctx.getString(R.string.auth_failed)))
        assertTrue("ونص الاستثناء جنبه: $text", text.contains("the server said no"))
        assertTrue("والكود: $text", text.contains("ERROR_SOMETHING_NEW"))
    }

    /**
     * استثناء مش من فايربيس: القوس بياخد كود ثابت قصير، واسم النوع الخام مكانه اللوج مش الشاشة.
     * An exception that is not from Firebase: the bracket takes a short fixed code, and the raw type
     * name belongs in the log, not on the screen.
     */
    @Test fun anExceptionWithoutACodeStillGetsAFixedCode() {
        val text = AuthMessages.describe(ctx, IllegalStateException("no auth"))
        assertTrue("كود ثابت ظاهر: $text", text.contains("(" + AuthMessages.UNKNOWN))
        assertFalse("ومفيش اسم نوع خام على الشاشة: $text", text.contains("IllegalStateException"))
    }
}
