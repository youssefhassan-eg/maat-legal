package com.maat.legal

import android.app.DatePickerDialog
import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.RadioButton
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.AccountState
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.AuthGoogle
import com.maat.legal.ui.AuthPrompt
import com.maat.legal.ui.ProfileActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper

/**
 * شاشة الدخول وشاشة إنشاء الحساب مفصولتين، والدخول بجوجل، والخطوة اللي بتكمّل بيانات حساب جوجل
 * قبل ما التطبيق يفتح، والخمس قيم اللي بيشوفها المستخدم في الملف الشخصي.
 *
 * The sign-in screen and the account-creation screen are separate, plus Google sign-in, the step that
 * completes a Google account's details before the app opens, and the five values the person sees on
 * the account page.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class AuthFlowTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val fake = FakeBackend(null)

    /** دخل التطبيق فعلًا ولا لسه على شاشة الدخول. / Whether the app opened, or the person is still on the sign-in screen. */
    private var entered = false

    @Before fun setUp() {
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
        fake.user = null
        fake.accountState = AccountState(false, false, null)
        entered = false
        SubmissionService.backend = fake
        SubmissionService.onlineOverride = true
        // جوجل من غير خدمات جوجل: المشغّل بيرجع توكن على طول، والمسار اللي بعده هو اللي بيتجرب.
        // Google without Google's services: the launcher returns a token straight away, and the path
        // after it is what is exercised.
        AuthGoogle.launcher = { _, done -> done(Result.success("google-id-token")) }
    }

    @After fun tearDown() {
        AuthGoogle.launcher = null
        SubmissionService.backend = FirebaseSubmissionBackend()
        SubmissionService.onlineOverride = null
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    /** بيفتح شاشة الدخول على نشاط فاضي. / Opens the sign-in screen on a bare activity. */
    private fun openSignIn(): AppCompatActivity {
        val a = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()
        AuthPrompt.require(a) { entered = true }
        return a
    }

    private fun latest(): android.app.Dialog = ShadowDialog.getLatestDialog()

    /** العنصر بالوسم في نافذة بعينها. / The view with this tag in a given window. */
    private fun viewIn(dlg: android.app.Dialog, tag: String): View? =
        dlg.window?.decorView?.findViewWithTag(tag)

    /** العنصر بالوسم في النافذة اللي على الشاشة. / The view with this tag in the window on screen. */
    private fun view(tag: String): View? = latest().window?.decorView?.findViewWithTag(tag)

    private fun message(): String = (view("auth_message") as? TextView)?.text?.toString().orEmpty()

    private fun press(tag: String) { (view(tag) as Button).performClick() }

    private fun type(tag: String, text: String) { (view(tag) as EditText).setText(text) }

    /** بيختار تاريخ الميلاد من منتقي التاريخ اللي فتحه الزرار. / Picks the birthdate from the picker the button opened. */
    private fun pickBirthdate(year: Int, month: Int, day: Int) {
        press("auth_birthdate")
        val picker = ShadowDialog.getLatestDialog() as DatePickerDialog
        picker.datePicker.updateDate(year, month, day)
        picker.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick()
        // زرار النافذة بيبعت رسالة للمنتقي بدل ما ينادي المستمع على طول، فالرسالة بتتنفذ لما اللوبي يلف.
        // A dialog button posts a message to the picker instead of calling the listener directly, so
        // the message runs when the looper idles.
        ShadowLooper.idleMainLooper()
    }

    @Test fun theSignInScreenAsksForTheAddressAndThePasswordOnly() {
        openSignIn()
        assertNotNull("خانة البريد موجودة", view("auth_email"))
        assertNotNull("خانة كلمة المرور موجودة", view("auth_password"))
        assertNotNull("زرار الدخول موجود", view("auth_login_button"))
        assertNull("مفيش خانة اسم في الدخول", view("auth_name"))
        assertNull("مفيش نوع في الدخول", view("auth_gender"))
        assertNull("مفيش تاريخ ميلاد في الدخول", view("auth_birthdate"))
        assertNull("مفيش إبصار في الدخول", view("auth_sight"))
        assertEquals("فاصل «أو» مكتوب", "أو", (view("auth_or") as TextView).text.toString())
        assertNotNull("زرار جوجل تحت «أو»", view("auth_google"))
        assertNotNull("زرار إنشاء حساب", view("auth_register_open"))
    }

    @Test fun theCreateAccountButtonOpensItsOwnScreenAndBackReturnsToSignIn() {
        openSignIn()
        press("auth_register_open")
        assertNotNull("الاسم في شاشة التسجيل", view("auth_name"))
        assertNotNull("النوع في شاشة التسجيل", view("auth_gender"))
        assertNotNull("تاريخ الميلاد في شاشة التسجيل", view("auth_birthdate"))
        assertNotNull("الإبصار في شاشة التسجيل", view("auth_sight"))
        assertNotNull("زرار إنشاء الحساب", view("auth_create_account"))
        // المحافظة والجامعة في شاشة التسجيل، والكلية نص ثابت مش اختيار.
        // The governorate and the university are on the registration screen, and the faculty is fixed
        // text, not a choice.
        assertNotNull("اختيار المحافظة في التسجيل", view("auth_governorate"))
        assertNotNull("اختيار الجامعة في التسجيل", view("auth_university"))
        assertEquals(
            "الكلية نص ثابت",
            "الكلية: كلية الحقوق",
            (view("auth_faculty") as TextView).text.toString()
        )
        assertNull("زرار الدخول مش في شاشة التسجيل", view("auth_login_button"))
        press("auth_back_to_login")
        assertNotNull("رجع لشاشة الدخول", view("auth_login_button"))
        assertNull("خانات التسجيل اختفت", view("auth_name"))
    }

    @Test fun signingInNeedsOnlyTheAddressAndThePassword() {
        openSignIn()
        type("auth_email", "s@example.com")
        type("auth_password", "secret1")
        press("auth_login_button")
        assertTrue("دخل التطبيق بالبريد وكلمة المرور", entered)
        assertEquals("s@example.com", fake.user?.email)
    }

    @Test fun aGoogleAccountWithoutTheFourCannotEnterUntilTheyAreFilled() {
        fake.googleUser = SignedInUser("u-google", "g@example.com", "حساب جوجل")
        fake.accountState = AccountState(false, false, null, false, "", "", "g@example.com", "", "")
        openSignIn()
        press("auth_google")
        // شاشة التكميل هي آخر نافذة دلوقتي؛ بنمسكها في إيدنا لأن منتقي التاريخ بعد كده بيفتح نافذة
        // تانية وgetLatestDialog بيرجّعها هي.
        // The completion prompt is the latest window now; it is held here because the date picker
        // opens another window after it and getLatestDialog returns that one instead.
        val prompt = latest()
        assertFalse("حساب ناقص ميفتحش التطبيق", entered)
        assertEquals("التوكن وصل الباك إند", "google-id-token", fake.googleToken)
        assertNotNull("شاشة تكميل البيانات ظهرت", viewIn(prompt, "auth_profile_save"))
        assertNull("مفيش خانة بريد في شاشة التكميل", viewIn(prompt, "auth_email"))

        (viewIn(prompt, "auth_profile_save") as Button).performClick()
        assertFalse("لسه ناقص، فمفيش دخول", entered)
        assertTrue("السبب مكتوب: " + message(), message().contains("لازم"))

        (viewIn(prompt, "auth_male") as RadioButton).performClick()
        pickBirthdate(2005, 10, 22)
        (viewIn(prompt, "auth_blind") as RadioButton).performClick()
        (viewIn(prompt, "auth_profile_save") as Button).performClick()

        assertTrue(
            "الأربعة اتجمعوا فدخل: " + ((viewIn(prompt, "auth_message") as? TextView)?.text ?: ""),
            entered
        )
        assertEquals("النوع وتاريخ الميلاد وكفيف اتكتبوا", listOf("male", "2005-11-22", "blind"), fake.savedProfile)
        assertEquals("الاسم من جوجل اتكتب", "حساب جوجل", fake.displayName)
    }

    @Test fun aGoogleAccountThatAlreadyHasTheFourEntersDirectly() {
        fake.accountState = AccountState(false, false, null, false, "male", "يوسف", "g@example.com", "2005-11-22", "blind")
        openSignIn()
        press("auth_google")
        assertTrue("مستند كامل بيدخل على طول", entered)
        assertNull("مفيش شاشة تكميل", view("auth_profile_save"))
    }

    @Test fun aFailedGoogleSignInSaysTheReasonAndDoesNotEnter() {
        AuthGoogle.launcher = { _, done -> done(Result.failure(RuntimeException("boom"))) }
        openSignIn()
        press("auth_google")
        assertFalse("فشل جوجل ميفتحش التطبيق", entered)
        assertNotNull("الشاشة زي ما هي", view("auth_login_button"))
        assertTrue("السبب الحقيقي مكتوب: " + message(), message().contains("RuntimeException"))
        assertTrue("وبيقول إن الدخول بجوجل تعذر: " + message(), message().contains("تعذر الدخول بجوجل"))
    }

    @Test fun theAccountPageShowsTheFiveValuesWithTheirLabels() {
        fake.user = SignedInUser("u1", "s@example.com", "يوسف")
        fake.accountState = AccountState(false, false, null, false, "male", "يوسف", "s@example.com", "2005-11-22", "blind")
        val a = Robolectric.buildActivity(ProfileActivity::class.java).setup().get()
        val st = a.uiState
        assertEquals("الاسم بعنوانه", "الاسم: يوسف.", st.nameLine)
        assertTrue("البريد بعنوانه: " + st.emailValue, st.emailValue.contains("s@example.com"))
        assertEquals("النوع بعنوانه", "النوع: ذكر", st.details[0].line)
        // التاريخ بيتعرض بأرقام الواجهة (عربية أو لاتينية حسب اللغة)، فالمهم العنوان والأرقام.
        // The date shows in the interface's digits (Arabic or Western by language), so what matters
        // is the label and that the digits are there.
        assertTrue(
            "تاريخ الميلاد بعنوانه: " + st.details[1].line,
            st.details[1].line.startsWith("تاريخ الميلاد: ") && st.details[1].line.any { it.isDigit() }
        )
        assertEquals("الإبصار بعنوانه", "الإبصار: كفيف", st.details[2].line)
        assertEquals(
            "كل سطر ليه وسمه",
            listOf("profile_gender", "profile_birthdate", "profile_sight"),
            st.details.map { it.tag }
        )
    }

    @Test fun aMissingValueSaysItIsNotSetInsteadOfDisappearing() {
        fake.user = SignedInUser("u2", "e@example.com")
        fake.accountState = AccountState(false, false, null)
        val a = Robolectric.buildActivity(ProfileActivity::class.java).setup().get()
        val st = a.uiState
        assertEquals("مفيش سطر مخفي", 3, st.details.size)
        assertTrue("كل قيمة ناقصة بتقول مش محدد: " + st.details.map { it.line }, st.details.all { it.line.endsWith("مش محدد") })
        assertEquals("الاسم الناقص بيتقال برضه", "الاسم: لم يُسجَّل اسم في هذا الحساب.", st.nameLine)
    }
}
