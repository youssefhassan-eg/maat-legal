package com.maat.legal

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.lessons.AccessCode
import com.maat.legal.lessons.AccountState
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.AccessCodeActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * شاشة كود الحساب: الكود الصالح بيثبت الحساب ويسجّل نوعه، والمستعمل والمش موجود بيترفضوا بكودهم،
 * والكود المولَّد من غير حروف بتتلغبط في النطق.
 *
 * The account-code screen: a valid code verifies the account and records its type, a used one and a
 * missing one are refused with their codes, and a generated code carries no characters that are
 * confusing to hear.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class AccessCodeTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val me = SignedInUser("s1", "s@example.com", "منى")
    private val fake = FakeBackend(me)

    init {
        // كل اختبار بيبدأ بحساب لسه مش موثّق، زي حساب جديد.
        // Every test starts with an account that is not verified yet, the way a new one is.
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
        Accounts.store(
            ctx, me,
            AccountState(suspended = false, approvedTeacher = false, requestStatus = null, verified = false)
        )
        SubmissionService.backend = fake
    }

    @get:org.junit.Rule
    val compose = createAndroidComposeRule<AccessCodeActivity>()

    @After
    fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun type(code: String) {
        compose.onNodeWithTag("code_field").performTextReplacement(code)
        compose.onNodeWithTag("code_submit").performClick()
    }

    @Test
    fun aStudentCodeVerifiesTheAccountAndRecordsItsType() {
        type("MAAT-AAAA-2222")
        assertEquals("the code the screen sent", "MAAT-AAAA-2222", fake.redeemed)
        val line = compose.activity.rendered["code_status"].orEmpty()
        assertTrue("the screen says it was accepted: " + line, line.contains("اتحقق"))
        assertFalse("the account is no longer waiting for a code", line.contains("مش موثّق"))
    }

    @Test
    fun theStatusLineIsDrawnOnScreenNotOnlyKeptInTheState() {
        type("MAAT-AAAA-2222")
        val line = compose.activity.rendered["code_status"].orEmpty()
        assertTrue("the activity recorded the line: " + line, line.isNotBlank())
        // السطر اللي الحالة بتحمله لازم يكون مرسوم على الشاشة، مش محفوظ في الكائن وبس.
        // The line the state holds has to be drawn on the screen, not only kept in the object.
        compose.waitForIdle()
        compose.onNodeWithText(line).assertExists()
    }

    @Test
    fun aUsedCodeIsRefusedWithItsCode() {
        type("MAAT-CCCC-4444")
        val line = compose.activity.rendered["code_status"].orEmpty()
        assertTrue("it says the code was used: " + line, line.contains("مستعمل"))
        assertTrue("and it carries the code a developer can search: " + line, line.contains(AccessCode.USED))
        assertNull("nothing was redeemed", fake.redeemed)
    }

    @Test
    fun aCodeThatDoesNotExistIsRefusedWithItsCode() {
        type("MAAT-ZZZZ-9999")
        val line = compose.activity.rendered["code_status"].orEmpty()
        assertTrue("it says the code does not exist: " + line, line.contains("مش موجود"))
        assertTrue("and it carries the code a developer can search: " + line, line.contains(AccessCode.NOT_FOUND))
    }

    @Test
    fun anEmptyCodeSaysSoAndAsksNothingFromTheCloud() {
        compose.onNodeWithTag("code_submit").performClick()
        val line = compose.activity.rendered["code_status"].orEmpty()
        assertEquals("no code, no cloud call", "مفيش كود مكتوب.", line)
        assertNull("nothing was redeemed", fake.redeemed)
    }

    @Test
    fun aGeneratedCodeIsFourteenDigitsStartingWithTheUniversityCode() {
        // كود الطالب ١٤ رقم: أول ٣ أرقام كود الجامعة، والباقي عشوائي، وأرقام بس من غير أي رموز.
        // A student code is 14 digits: the first three are the university code, the rest are random,
        // and they are digits only with no symbols at all.
        val backend = FirebaseSubmissionBackend()
        val made = (1..50).map { backend.newCode("جامعة القاهرة") }
        val thisYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        made.forEach { code ->
            assertEquals("fourteen characters: " + code, 14, code.length)
            assertTrue("digits only: " + code, code.all { it in '0'..'9' })
            assertTrue("it opens with Cairo's code: " + code, code.startsWith("102"))
            // الأربعة اللي بعدهم سنة الإصدار: رقم سنة صحيح، وهو السنة اللي اتولد فيها الكود.
            // The next four are the issue year: a real year, and the year the code was made in.
            val year = code.substring(3, 7).toInt()
            assertTrue("a real year: " + code, year in 2000..2100)
            assertEquals("the issue year: " + code, thisYear, year)
            assertFalse("no separators and no address: " + code, code.any { it == '-' || it == ' ' || it == '@' })
        }
        assertEquals("fifty codes, fifty different ones", 50, made.toSet().size)
        // الجامعة اللي مش في اللستة، والخريج، بياخدوا ١٠٠.
        // A university that is not in the list, and the graduate, take 100.
        val unknown = backend.newCode("جامعة مش موجودة")
        assertTrue("unknown university: " + unknown, unknown.startsWith("100"))
        val graduate = backend.newCode(com.maat.legal.data.Universities.GRADUATE)
        assertTrue("a graduate: " + graduate, graduate.startsWith("100"))
        // السنة اللي بتتبعت بتتكتب في مكانها بالظبط، مش سنة الساعة.
        // The year that is passed is written in its place, not the clock's year.
        val fixed = backend.newCode("جامعة القاهرة", 2026)
        assertEquals("the year goes right after the university: " + fixed, "2026", fixed.substring(3, 7))
        assertEquals("and the whole shape is fixed: " + fixed, 14, fixed.length)
    }

    @Test
    fun everyUniversityHasItsOwnThreeDigitCode() {
        // كل جامعة في التطبيق ليها ٣ أرقام ثابتة، ومفيش رقمين لنفس الجامعة، والقاهرة ١٠٢.
        // Every university in the app has its own fixed three digits, no two share a number, and
        // Cairo is 102.
        val all = com.maat.legal.data.Universities.ALL.map { it.name }
        val codes = all.map { com.maat.legal.data.Universities.codeOf(it) }
        assertTrue("three digits each: " + codes, codes.all { it.length == 3 && it.all { ch -> ch in '0'..'9' } })
        assertEquals("no two universities share a code", all.size, codes.toSet().size)
        assertFalse("none of them takes the other-code 100", codes.contains(com.maat.legal.data.Universities.CODE_OTHER))
        assertEquals("Cairo is 102", "102", com.maat.legal.data.Universities.codeOf("جامعة القاهرة"))
        assertEquals("anything else is 100", "100", com.maat.legal.data.Universities.codeOf("جامعة مش موجودة"))
        assertEquals("and so is a graduate", "100", com.maat.legal.data.Universities.codeOf(com.maat.legal.data.Universities.GRADUATE))
    }
}
