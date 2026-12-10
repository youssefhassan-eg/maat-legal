package com.maat.legal

import android.content.Context
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.lessons.AccountState
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.VerifyResend
import com.maat.legal.ui.ProfileActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * شاشة الملف الشخصي للطالب اللي بريده لسه مش متأكد: زرار رابط التفعيل وحالته، وحفظ الاسم،
 * وطلب المعلم مرة واحدة.
 *
 * The account screen for a student whose address is not verified yet: the activation-link button and
 * its state, saving the name, and asking to be a teacher once.
 *
 * الشاشة كومبوز، فالحالة اللي بتتفتح بيها بتتظبط قبل ما الـrule يفتح النشاط، والضغط والقراءة
 * بيتموا من شجرة الكومبوز.
 * The screen is Compose, so the state it opens in is set before the rule launches the activity, and
 * presses and reads go through the Compose tree.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class ProfileScreenTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val fake = AdminFake(SignedInUser("u7", "s@example.com"))

    init {
        val c = ApplicationProvider.getApplicationContext<Context>()
        c.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
        fake.verified = false
        SubmissionService.backend = fake
        SubmissionService.onlineOverride = true
    }

    @get:org.junit.Rule val compose = createAndroidComposeRule<ProfileActivity>()

    private fun resend() = compose.onNodeWithTag("profile_resend_verify")
    private fun status() = compose.activity.uiState.resendStatus

    @Before fun setUp() {
        // العداد والطلب بيتموا بعد ما الشاشة تفتح، فالحالة اللي بتتظبط هنا بتحكم الضغطة بس.
        // The wait and the request happen after the screen opens, so what is set here only steers the press.
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        SubmissionService.onlineOverride = null
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun anUnverifiedAccountGetsTheButtonAndItsOwnStatusLine() {
        assertEquals("ابعتلي رابط التفعيل تاني", compose.activity.uiState.resendLabel)
        resend().assertExists()
        assertEquals("nothing said before it is pressed", "", status())
        assertEquals("حالة البريد: غير مُفعّل بعد.", compose.activity.uiState.verifiedLine)
    }

    @Test fun pressingItSendsTheLinkAndSaysSo() {
        resend().performClick()
        assertEquals(1, fake.verificationSends)
        assertEquals(
            "اتبعت رابط التفعيل على بريدك. افتح الرسالة واضغط الرابط، وبعدها ارجع للشاشة دي.",
            status()
        )
        assertTrue("the wait starts on a real send", VerifyResend.secondsToWait(ctx) > 0)
    }

    @Test fun aSecondPressInsideAMinuteWaitsInsteadOfSendingAgain() {
        resend().performClick()
        assertEquals(1, fake.verificationSends)
        resend().performClick()
        assertEquals("no second mail inside the minute", 1, fake.verificationSends)
        assertTrue("the reader is told how long to wait: " + status(),
status().startsWith("استنى "))
        assertTrue(status().contains("ثانية قبل ما تبعت تاني."))
    }

    @Test fun afterTheMinuteItSendsAgain() {
        VerifyResend.noteSent(ctx, System.currentTimeMillis() - 61_000L)
        assertEquals(0, VerifyResend.secondsToWait(ctx))
        resend().performClick()
        assertEquals(1, fake.verificationSends)
    }

    @Test fun aFailedSendSaysItFailedAndDoesNotStartTheWait() {
        fake.failVerification = true
        resend().performClick()
        assertTrue("the failure is named: " + status(), status().startsWith("تعذر إرسال رابط التفعيل"))
        assertEquals("a failure does not block the next try", 0, VerifyResend.secondsToWait(ctx))
        assertFalse(fake.verificationSent)
        // والزرار رجع يتضغط، فالمحاولة التانية ممكنة.
        // The button is pressable again, so another try is possible.
        resend().assertIsEnabled()
        fake.failVerification = false
        resend().performClick()
        assertEquals(2, fake.verificationSends)
    }

    @Test fun theWaitIsPerDeviceSoItSurvivesLeavingTheScreen() {
        VerifyResend.noteSent(ctx, System.currentTimeMillis() - 20_000L)
        resend().performClick()
        assertEquals("the wait carries over from the last send", 0, fake.verificationSends)
        assertTrue(status().startsWith("استنى "))
    }

    @Test fun profileLetsAStudentSaveANameAndAskToBeTeacherOnce() {
        compose.onNodeWithTag("profile_name_field").performTextReplacement("منى")
        compose.onNodeWithTag("profile_name_save").performScrollTo().performClick()
        assertEquals("منى", fake.savedName)
        // الشاشة أطول من الشاشة الواحدة بعد ما الخمس قيم وزرار التعديل اتضافوا، فالزرار بيتزحلق له الأول.
        // The page is taller than one screen now that the five values and the edit button are there,
        // so the button is scrolled to before it is pressed.
        compose.onNodeWithTag("profile_teacher_request").performScrollTo().performClick()
        assertTrue(
            "the request was filed: visible=" + compose.activity.uiState.teacherRequestVisible +
                " state=[" + compose.activity.uiState.teacherState + "]" +
                " online=" + SubmissionService.isOnline(ctx) +
                " backend=" + SubmissionService.backend.javaClass.simpleName,
            fake.requestFiled
        )
        // الزرار بيختفي بعد ما الطلب يتسجل، والحالة بتقول إنه مستني المدير.
        // The button goes once the request is filed, and the state line says it waits on the admin.
        compose.onNodeWithTag("profile_teacher_request").assertDoesNotExist()
        // سطر الحالة بيقول إن الطلب مستني موافقة المدير، بنص الرسالة نفسه.
        // The state line says the request waits on the admin, read from the message itself.
        compose.onNodeWithTag("profile_teacher_state")
            .assertTextEquals(compose.activity.getString(R.string.profile_teacher_sent))
    }
}

/**
 * بريد متأكد: مفيش زرار ولا سطر حالة أصلًا.
 * A verified address: no button and no status line at all.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class ProfileVerifiedTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val fake = FakeBackend(SignedInUser("u1", "s@example.com"))

    init {
        val c = ApplicationProvider.getApplicationContext<Context>()
        c.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
        fake.verified = true
        SubmissionService.backend = fake
    }

    @get:org.junit.Rule val compose = createAndroidComposeRule<ProfileActivity>()

    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun aVerifiedAccountHasNoButtonAtAll() {
        assertFalse(compose.activity.uiState.showResend)
        compose.onNodeWithTag("profile_resend_verify").assertDoesNotExist()
        compose.onNodeWithTag("profile_resend_status").assertDoesNotExist()
    }
}

/**
 * معلم معتمد: مفيش زرار طلب، والسطر بيقول معلم.
 * An approved teacher: no request button, and the line says teacher.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class ProfileTeacherTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val fake = FakeBackend(SignedInUser("u7", "s@example.com"))

    init {
        val c = ApplicationProvider.getApplicationContext<Context>()
        c.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
        Accounts.store(c, fake.user!!, AccountState(false, true, "approved"))
        SubmissionService.backend = fake
    }

    @get:org.junit.Rule val compose = createAndroidComposeRule<ProfileActivity>()

    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun approvedTeacherDoesNotSeeTheRequestButton() {
        compose.onNodeWithTag("profile_teacher_request").assertDoesNotExist()
        assertTrue(compose.activity.uiState.roleLine.contains("المعلم"))
    }
}
