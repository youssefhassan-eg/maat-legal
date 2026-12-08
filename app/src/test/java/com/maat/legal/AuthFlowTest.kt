package com.maat.legal

import android.app.DatePickerDialog
import android.content.Context
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.RadioButton
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.auth.FirebaseAuthException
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
        fake.signInFailure = null
        entered = false
        // زرار إظهار الكلمة حالة محفوظة بره الشاشة، فبتترجع مخفية قبل كل اختبار.
        // The show-password state lives outside the screen, so it is reset to hidden before each test.
        com.maat.legal.ui.PasswordToggle.set(false)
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

    @Test fun aGoogleAccountWithoutItsDetailsCannotEnterUntilTheyAreFilled() {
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
        // الأربعة لوحدهم مش كفاية: المحافظة والجامعة مطلوبين كمان.
        // The four alone are not enough: the governorate and the university are needed too.
        assertFalse("من غير المحافظة والجامعة مفيش دخول", entered)
        val said = (viewIn(prompt, "auth_message") as? TextView)?.text?.toString().orEmpty()
        assertTrue("والسبب مكتوب: " + said, said.contains("المحافظة"))

        fun v(tag: String): View? = viewIn(prompt, tag)
        fun pick(tag: String, index: Int) {
            (v(tag) as Button).performClick()
            val chooser = ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
            chooser.listView.performItemClick(null, index, chooser.listView.getItemIdAtPosition(index))
        }
        pick("auth_profile_governorate", 0)
        pick("auth_profile_university", 0)
        (v("auth_profile_save") as Button).performClick()

        assertTrue("الستة اتجمعوا فدخل", entered)
        assertEquals("النوع وتاريخ الميلاد وكفيف اتكتبوا", listOf("male", "2005-11-22", "blind"), fake.savedProfile)
        assertEquals("الاسم من جوجل اتكتب", "حساب جوجل", fake.displayName)
        assertEquals(
            "والمحافظة والجامعة والكلية اتكتبوا بنفس مسار التسجيل",
            listOf(com.maat.legal.data.Governorates.ALL[0], com.maat.legal.data.Universities.GRADUATE, ctx.getString(R.string.faculty_fixed)),
            fake.savedPlace
        )
    }

    @Test fun theSignupPlaceStartsEmptyEvenWhenTheDeviceHoldsAnOldOne() {
        // جهاز فيه محافظة وجامعة قديمة من حساب تاني: شاشة إنشاء الحساب بتبدأ فاضية، ومكان الدراسة
        // بيتكتب على مستند الحساب بس، ومخزن الجهاز مااتلمسش.
        // A device holding another account's old governorate and university: the sign-up screen starts
        // empty, the study place goes on the account document only, and the device store is untouched.
        ctx.getSharedPreferences("maat_user_settings", Context.MODE_PRIVATE).edit()
            .putString("governorate", "القاهرة")
            .putString("university", "جامعة عين شمس")
            .commit()
        fake.googleUser = SignedInUser("u-google", "g@example.com", "حساب جوجل")
        fake.accountState = AccountState(false, false, null, false, "", "", "g@example.com", "", "")
        openSignIn()
        press("auth_google")
        val prompt = latest()
        assertEquals(
            "المحافظة فاضية في الأول",
            ctx.getString(R.string.auth_pick_governorate),
            (viewIn(prompt, "auth_profile_governorate") as Button).text.toString()
        )
        assertEquals(
            "والجامعة فاضية في الأول",
            ctx.getString(R.string.auth_pick_university),
            (viewIn(prompt, "auth_profile_university") as Button).text.toString()
        )
        (viewIn(prompt, "auth_male") as RadioButton).performClick()
        pickBirthdate(2005, 10, 22)
        (viewIn(prompt, "auth_blind") as RadioButton).performClick()
        fun pick(tag: String, index: Int) {
            (viewIn(prompt, tag) as Button).performClick()
            val chooser = ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
            chooser.listView.performItemClick(null, index, chooser.listView.getItemIdAtPosition(index))
        }
        pick("auth_profile_governorate", 0)
        pick("auth_profile_university", 0)
        (viewIn(prompt, "auth_profile_save") as Button).performClick()
        assertTrue("الحساب اتفتح", entered)
        assertEquals(
            "مكان الدراسة اتكتب على مستند الحساب",
            listOf(
                com.maat.legal.data.Governorates.ALL[0],
                com.maat.legal.data.Universities.GRADUATE,
                ctx.getString(R.string.faculty_fixed)
            ),
            fake.savedPlace
        )
        assertEquals(
            "ومخزن الجهاز فضل زي ما هو",
            "جامعة عين شمس",
            ctx.getSharedPreferences("maat_user_settings", Context.MODE_PRIVATE)
                .getString("university", "")
        )
    }

    @Test fun aGoogleAccountWithAllItsDetailsEntersDirectly() {
        fake.accountState = AccountState(
            false, false, null, false, "male", "يوسف", "g@example.com", "2005-11-22", "blind",
            "القاهرة", "جامعة القاهرة"
        )
        openSignIn()
        press("auth_google")
        assertTrue("مستند كامل بيدخل على طول", entered)
        assertNull("مفيش شاشة تكميل", view("auth_profile_save"))
    }

    /**
     * الفحص بيتكرر في كل دخول جوجل: حساب ناقص المحافظة مايدخلش، وبعد التكميل بيدخل، والدخول التاني
     * بيعدي على طول من غير شاشة.
     *
     * The check runs on every Google sign-in: an account missing the governorate does not enter, after
     * completing it does, and the next sign-in goes straight through with no screen.
     */
    @Test fun aGoogleAccountWithoutTheGovernorateIsStoppedAndTheNextSignInPasses() {
        fake.googleUser = SignedInUser("u-google", "g@example.com", "حساب جوجل")
        // الاسم والنوع وتاريخ الميلاد وكفيف موجودين، والمحافظة والجامعة ناقصين.
        // The name, gender, birthdate and blind or sighted are there; the governorate and university are not.
        fake.accountState = AccountState(
            false, false, null, false, "male", "حساب جوجل", "g@example.com", "2005-11-22", "blind"
        )
        openSignIn()
        press("auth_google")
        assertFalse("ناقص المحافظة ميفتحش التطبيق", entered)
        assertNotNull("وشاشة التكميل ظهرت", view("auth_profile_save"))

        val screen = latest()
        fun v(tag: String): View? = screen.window?.decorView?.findViewWithTag(tag)
        fun pick(tag: String, index: Int) {
            (v(tag) as Button).performClick()
            val chooser = ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
            chooser.listView.performItemClick(null, index, chooser.listView.getItemIdAtPosition(index))
        }
        pick("auth_profile_governorate", 0)
        pick("auth_profile_university", 0)
        (v("auth_profile_save") as Button).performClick()
        assertTrue("بعد التكميل دخل", entered)

        // الدخول التاني: المستند بقى كامل، فبيعدي على طول.
        // The second sign-in: the document is complete now, so it goes straight through.
        fake.accountState = fake.accountState.copy(
            governorate = com.maat.legal.data.Governorates.ALL[0],
            university = com.maat.legal.data.Universities.GRADUATE
        )
        // الخروج الأول: نافذة الدخول بتفتح بس لما مفيش حساب داخل، والتست بيدخل تاني عشان يشوف إن
        // الحساب المكمّل بيعدي على طول من غير شاشة تكميل.
        // Sign out first: the sign-in window opens only when no account is in, and the test signs in
        // again to see that the completed account goes straight through with no completion screen.
        fake.signOut()
        entered = false
        openSignIn()
        press("auth_google")
        assertTrue("الدخول التاني عدّى", entered)
        assertNull("من غير شاشة تكميل", view("auth_profile_save"))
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

    @Test fun theSignInFieldsAcceptAutofillFromThePasswordManager() {
        openSignIn()
        val email = view("auth_email") as EditText
        val pass = view("auth_password") as EditText
        assertEquals("خانة البريد مسموح فيها الملء", View.IMPORTANT_FOR_AUTOFILL_YES, email.importantForAutofill)
        assertEquals("خانة الكلمة مسموح فيها الملء", View.IMPORTANT_FOR_AUTOFILL_YES, pass.importantForAutofill)
        assertTrue(
            "النظام عارف إنها بريد: " + email.autofillHints?.toList(),
            email.autofillHints?.contains(View.AUTOFILL_HINT_EMAIL_ADDRESS) == true
        )
        assertTrue(
            "النظام عارف إنها كلمة مرور: " + pass.autofillHints?.toList(),
            pass.autofillHints?.contains(View.AUTOFILL_HINT_PASSWORD) == true
        )
        // الملء بيكتب في الخانتين زي المستخدم بالظبط، والدخول بيمشي بالقيم اللي اتملت.
        // Autofill writes into the two fields exactly as the person would, and sign-in goes with them.
        email.setText("s@example.com")
        pass.setText("secret123")
        press("auth_login_button")
        assertEquals("الدخول اتبعت بالبريد اللي اتملى", "u-s@example.com", fake.user?.uid)
        assertTrue("دخل بعد الملء", entered)
    }

    @Test fun theRegistrationFieldsAcceptAutofillToo() {
        openSignIn()
        press("auth_register_open")
        val name = view("auth_name") as EditText
        val email = view("auth_email") as EditText
        val pass = view("auth_password") as EditText
        assertTrue(
            "الاسم بيتقبل الملء كاسم: " + name.autofillHints?.toList(),
            name.autofillHints?.contains(View.AUTOFILL_HINT_NAME) == true
        )
        assertTrue(
            "البريد بيتقبل الملء: " + email.autofillHints?.toList(),
            email.autofillHints?.contains(View.AUTOFILL_HINT_EMAIL_ADDRESS) == true
        )
        assertTrue(
            "الكلمة بتتقبل الملء: " + pass.autofillHints?.toList(),
            pass.autofillHints?.contains(View.AUTOFILL_HINT_PASSWORD) == true
        )
        assertEquals("كل خانات التسجيل مسموح فيها الملء", View.IMPORTANT_FOR_AUTOFILL_YES, pass.importantForAutofill)
    }

    @Test fun aFailedSignInShowsTheRealCodeAndTheReason() {
        fake.signInFailure = FirebaseAuthException(
            "ERROR_WRONG_PASSWORD",
            "The password is invalid or the user does not have a password."
        )
        openSignIn()
        type("auth_email", "s@example.com")
        type("auth_password", "typed-by-hand")
        press("auth_login_button")
        val m = message()
        assertTrue("الكود الحقيقي ظاهر: $m", m.contains("ERROR_WRONG_PASSWORD"))
        assertTrue("وبيقول إن الحساب ممكن يكون معمول بجوجل: $m", m.contains("جوجل"))
        assertFalse("ومش دخل", entered)
    }

    @Test fun anUnknownCodeStillReachesTheScreenWithItsText() {
        fake.signInFailure = FirebaseAuthException("ERROR_SOMETHING_NEW", "the server said no")
        openSignIn()
        type("auth_email", "s@example.com")
        type("auth_password", "x")
        press("auth_login_button")
        val m = message()
        assertTrue("الكود الغريب ظاهر زي ما هو: $m", m.contains("ERROR_SOMETHING_NEW"))
        assertTrue("ونص الاستثناء جنبه: $m", m.contains("the server said no"))
    }

    @Test fun signingInWithAStudentCodeFindsItsAddressFirst() {
        openSignIn()
        type("auth_email", "MAAT-AAAA-2222")
        type("auth_password", "secret123")
        press("auth_login_button")
        assertEquals("الكود اتحوّل لإيميل صاحبه قبل الدخول", "u-s@example.com", fake.user?.uid)
        assertTrue("ودخل", entered)
    }

    @Test fun theFieldTakesAnAddressWithoutLookingAnythingUp() {
        openSignIn()
        type("auth_email", "n@example.com")
        type("auth_password", "secret123")
        press("auth_login_button")
        assertEquals("الإيميل دخل زي ما هو", "u-n@example.com", fake.user?.uid)
        assertTrue("ودخل", entered)
    }

    @Test fun anUnknownStudentCodeSaysSoWithItsCode() {
        openSignIn()
        type("auth_email", "MAAT-ZZZZ-9999")
        type("auth_password", "secret123")
        press("auth_login_button")
        val m = message()
        // النص بقى «مفيش كود» مش «مفيش كود طالب»، لأن الكود ممكن يكون كود مدرّس.
        // The line now says "no code", not "no student code", because a code can be a teacher's.
        assertTrue("بيقول مفيش كود بالرقم ده: $m", m.contains("مفيش كود بالرقم ده"))
        assertTrue("وبكوده الحقيقي: $m", m.contains("CODE_NOT_FOUND"))
        assertFalse("ومش دخل", entered)
    }

    @Test fun forgotPasswordSendsTheResetToTheTypedAddress() {
        openSignIn()
        press("auth_forgot")
        val dlg = latest() as androidx.appcompat.app.AlertDialog
        (view("auth_reset_email") as EditText).setText("s@example.com")
        dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick()
        assertEquals("الرابط اتبعت على البريد المكتوب", "s@example.com", fake.resetSent)
        assertFalse("والنافذة قفلت بعد الإرسال", dlg.isShowing)
    }

    @Test fun aMissingAddressInTheResetWindowKeepsItOpen() {
        openSignIn()
        press("auth_forgot")
        val dlg = latest() as androidx.appcompat.app.AlertDialog
        (view("auth_reset_email") as EditText).setText("")
        dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick()
        assertNull("مفيش رابط اتبعت", fake.resetSent)
        assertTrue("والنافذة لسه مفتوحة", dlg.isShowing)
    }

    @Test fun thePasswordStartsHiddenAndTheButtonFlipsItOnBothScreens() {
        openSignIn()
        val pass = view("auth_password") as EditText
        val toggle = view("auth_password_toggle") as Button
        // الوصف بيقول الزرار هيعمل إيه: وهو مخفي، ضغطه هيظهر الكلمة.
        // The description says what the button will do: while hidden, pressing it shows the password.
        assertEquals("الكلمة مخفية في الأول", "إظهار كلمة المرور", toggle.text.toString())
        assertTrue(
            "ونوع الخانة مخفي",
            pass.inputType == (InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        )
        toggle.performClick()
        assertEquals("الزرار بقى بيقول إخفاء", "إخفاء كلمة المرور", toggle.text.toString())
        assertTrue(
            "ونوع الخانة بقى ظاهر",
            pass.inputType == (InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)
        )
        // الشاشة بتتبني تاني: الحالة مش بتتنسى.
        // The screen is built again: the state is not forgotten.
        openSignIn()
        assertEquals(
            "الحالة فضلت زي ما هي بعد إعادة البناء",
            "إخفاء كلمة المرور",
            (view("auth_password_toggle") as Button).text.toString()
        )
        // ونفس الزرار في شاشة التسجيل، وبيبدّل نفس الحالة.
        // The same button is on the registration screen, and it flips the same state.
        press("auth_register_open")
        val reg = view("auth_password_toggle") as Button
        assertEquals("زرار التسجيل بيقول الحالة الحالية", "إخفاء كلمة المرور", reg.text.toString())
        reg.performClick()
        assertEquals("والضغط بيرجّعها مخفية", "إظهار كلمة المرور", reg.text.toString())
    }
}
