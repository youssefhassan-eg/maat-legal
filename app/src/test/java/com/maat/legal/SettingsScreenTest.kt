package com.maat.legal

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.data.SettingsStore
import com.maat.legal.data.UserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * إعدادات ٨٢: قائمة أقسام، وقسمين زي ما الدكتور طلب — عام وتخصيص شكل التطبيق.
 * Settings after v28: a list of sections, and the doctor's two sections — general and the look.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SettingsScreenTest {
    @get:Rule val rule = createAndroidComposeRule<com.maat.legal.ui.SettingsActivity>()

    private fun s(id: Int) = rule.activity.getString(id)

    @Test fun theScreenOffersTheTwoSectionsAndTheAppActions() {
        rule.onNodeWithText(s(R.string.settings_section_general)).assertExists()
        rule.onNodeWithText(s(R.string.settings_section_look)).assertExists()
        // الشاشة بتتقفل بسهم الشريط العلوي، مش بزرار تاني في الآخر.
        // The screen is left by the top bar's arrow alone; no second close button at the bottom.
        rule.onNodeWithText(s(R.string.settings_close)).assertDoesNotExist()
        // أعمال التطبيق فضلت على الشاشة الأولى: التحديث والمشاركة وسجل الأخطاء والتواصل.
        rule.onNodeWithText(s(R.string.update_check)).assertExists()
        rule.onNodeWithText(s(R.string.share_app)).assertExists()
        rule.onNodeWithText(s(R.string.err_button)).assertExists()
        rule.onNodeWithText(s(R.string.dev_contact)).assertExists()
    }

    @Test fun generalHoldsLanguageGovernorateUniversityAndSave() {
        rule.onNodeWithText(s(R.string.settings_section_general)).performClick()
        rule.onNodeWithText(s(R.string.settings_language_ar)).assertExists()
        rule.onNodeWithText(s(R.string.settings_language_en)).assertExists()
        // اللغتان المطلوبتان: عربي وإنجليزي، والفرنسي اتشال بقرار الدكتور.
        // The two languages asked for: Arabic and English; French was removed by the doctor's decision.
        rule.onNodeWithText(s(R.string.settings_language_en)).assertExists()
        assertEquals(
            "only two languages are offered",
            2,
            com.maat.legal.data.UserSettings.LANGUAGES.size
        )
        // المحافظة والجامعة انتقلوا لشاشة إنشاء الحساب، والكلية وصف ثابت للتطبيق كله، فمفيش
        // اختيار مكان دراسة هنا خلاص.
        // The governorate and the university moved to the create-account screen, and the faculty is a
        // fixed label for the whole app, so there is no place-of-study choice here any more.
        rule.onNodeWithText(s(R.string.settings_governorate_heading)).assertDoesNotExist()
        rule.onNodeWithText(s(R.string.settings_university_heading)).assertDoesNotExist()
        rule.onNodeWithText(s(R.string.settings_faculty_heading)).assertDoesNotExist()
        rule.onNodeWithText(s(R.string.settings_save)).assertExists()
        // الرجوع موجود، ومفيش إعدادات الشكل هنا.
        rule.onNodeWithText(s(R.string.settings_back)).assertExists()
        rule.onNodeWithText(s(R.string.settings_font_family_heading)).assertDoesNotExist()
    }

    @Test fun savingTheGeneralSectionSaysItWasSavedAndStoresIt() {
        SettingsStore.clear(rule.activity)
        rule.onNodeWithText(s(R.string.settings_section_general)).performClick()
        rule.onNodeWithText(s(R.string.settings_language_en)).performScrollTo().performClick()
        rule.onNodeWithText(s(R.string.settings_save)).performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText(s(R.string.settings_saved)).assertExists()
        assertEquals(UserSettings.EN, SettingsStore.load(rule.activity).language)
    }

    @Test fun savingTheGeneralSectionDoesNotWriteTheStudyPlaceOnTheAccount() {
        // «حفظ» بيكتب الشكل واللغة بس. المحافظة والجامعة بيتكتبوا على مستند الحساب من شاشة إنشاء
        // الحساب أو تعديل الملف، بعد ما الطالب يختارهم بنفسه.
        // Saving writes the look and the language only. The governorate and the university go onto
        // the account document from the create-account or profile-edit screens, once the student
        // picks them.
        val before = com.maat.legal.lessons.SubmissionService.backend
        val fake = com.maat.legal.FakeBackend(
            com.maat.legal.lessons.SignedInUser("u1", "s@example.com")
        )
        try {
            com.maat.legal.lessons.SubmissionService.backend = fake
            SettingsStore.clear(rule.activity)
            rule.onNodeWithText(s(R.string.settings_section_general)).performClick()
            rule.onNodeWithText(s(R.string.settings_save)).performScrollTo().performClick()
            rule.waitForIdle()
            assertNull("مفيش مكان دراسة اتكتب على مستند الحساب", fake.savedPlace)
        } finally {
            com.maat.legal.lessons.SubmissionService.backend = before
        }
    }

    /**
     * جهاز فيه قيم قديمة من حساب تاني وحساب جديد ناقص مكان الدراسة: «حفظ» مابيكتبش مكان دراسة لا
     * على مستند الحساب ولا على الجهاز، وقيم الجهاز القديمة مابتتلمسش أصلًا.
     * A device holding another account's old values and a new account with no study place: "Save"
     * writes no study place, neither on the account document nor on the device, and the device's old
     * values are not touched at all.
     */
    @Test fun savingOnAnAccountWithNoPlaceWritesNoStudyPlace() {
        val before = com.maat.legal.lessons.SubmissionService.backend
        val fake = RecordingBackend(com.maat.legal.lessons.SignedInUser("u1", "s@example.com"), emptyMap())
        try {
            com.maat.legal.lessons.SubmissionService.backend = fake
            putOldDevicePlace("القاهرة", "جامعة عين شمس", s(R.string.faculty_fixed))
            rule.onNodeWithText(s(R.string.settings_section_general)).performClick()
            rule.onNodeWithText(s(R.string.settings_save)).performScrollTo().performClick()
            rule.waitForIdle()
            val saved = fake.savedSettings.orEmpty()
            assertFalse("مفيش محافظة في اللي اتحفظ", saved.containsKey("governorate"))
            assertFalse("مفيش جامعة في اللي اتحفظ", saved.containsKey("university"))
            assertFalse("مفيش كلية في اللي اتحفظ", saved.containsKey("faculty"))
            assertNull("مفيش مكان دراسة اتكتب على مستند الحساب", fake.savedPlace)
            assertEquals(
                "قيم الجهاز القديمة مااتلمستش من الشاشة دي",
                "جامعة عين شمس",
                devicePlace("university")
            )
        } finally {
            com.maat.legal.lessons.SubmissionService.backend = before
        }
    }

    /**
     * حساب جامعته ومحافظته مختلفين عن اللي على الجهاز: اللي بيتعرض هو بتاع الحساب، والجهاز بيفضل
     * زي ما هو، ومكان الدراسة مابيتكتبش من الشاشة دي.
     * An account whose university and governorate differ from the device's: what shows is the
     * account's, the device stays as it was, and the study place is not written from this screen.
     */
    @Test fun theAccountsPlaceIsWhatTheScreenShows() {
        val before = com.maat.legal.lessons.SubmissionService.backend
        val cloud = mapOf<String, Any>(
            "governorate" to "الجيزة",
            "university" to "جامعة القاهرة",
            "faculty" to s(R.string.faculty_fixed)
        )
        val fake = RecordingBackend(com.maat.legal.lessons.SignedInUser("u1", "s@example.com"), cloud)
        try {
            com.maat.legal.lessons.SubmissionService.backend = fake
            putOldDevicePlace("القاهرة", "جامعة عين شمس", s(R.string.faculty_fixed))
            rule.activityRule.scenario.recreate()
            rule.waitForIdle()
            rule.activityRule.scenario.onActivity { activity ->
                assertEquals(
                    "الجامعة اللي بتتعرض هي بتاعة الحساب",
                    "جامعة القاهرة",
                    activity.state.university
                )
                assertEquals(
                    "المحافظة اللي بتتعرض هي بتاعة الحساب",
                    "الجيزة",
                    activity.state.governorate
                )
            }
            assertEquals(
                "قيم الجهاز زي ما هي",
                "جامعة عين شمس",
                devicePlace("university")
            )
            // والحفظ بعد كده مايغيّرش مكان الدراسة اللي الحساب شايفه ولا يكتبه.
            // And a save after that changes neither the place the account shows nor writes it.
            rule.onNodeWithText(s(R.string.settings_section_general)).performClick()
            rule.onNodeWithText(s(R.string.settings_save)).performScrollTo().performClick()
            rule.waitForIdle()
            assertFalse("مفيش جامعة في اللي اتحفظ", fake.savedSettings.orEmpty().containsKey("university"))
            rule.activityRule.scenario.onActivity { activity ->
                assertEquals(
                    "الجامعة اللي بتتعرض فضلت بتاعة الحساب",
                    "جامعة القاهرة",
                    activity.state.university
                )
            }
        } finally {
            com.maat.legal.lessons.SubmissionService.backend = before
        }
    }

    /**
     * قسم الشكل: سمة واحدة (الوضع: نظام/فاتح/داكن) وحجم الخط واسم الخط ووزنه.
     * ملف التصميم شال صف «لون التطبيق» لأن بقى فيه سمة واحدة بمتغيرين.
     */
    @Test fun theLookSectionHasEveryAppearanceControl() {
        rule.onNodeWithText(s(R.string.settings_section_look)).performClick()
        // صف «لون التطبيق» اتشال من الواجهة والكود، وبقى فيه خيارين سمة بس.
        // The app-colour row is gone from the screen and the code, and there are only two themes.
        rule.onNodeWithText(s(R.string.theme_color_label)).assertDoesNotExist()
        rule.onNodeWithTag("theme_option_light").assertExists()
        rule.onNodeWithTag("theme_option_navy").assertExists()
        rule.onNodeWithText(s(R.string.settings_theme_heading)).assertExists()
        rule.onNodeWithText(s(R.string.settings_font_heading)).assertExists()
        rule.onNodeWithText(s(R.string.settings_font_family_heading)).assertExists()
        rule.onNodeWithText(s(R.string.settings_font_weight_heading)).assertExists()
        rule.onNodeWithText(s(R.string.settings_back)).assertExists()
        // إعدادات عامة مش هنا.
        rule.onNodeWithText(s(R.string.settings_governorate_heading)).assertDoesNotExist()
    }

    /**
     * بيحط مكان دراسة قديم على مخزن الجهاز، زي ما نسخة قديمة من التطبيق كانت بتسيبه.
     * Puts an old study place in the device store, the way an older app version used to leave it.
     */
    private fun putOldDevicePlace(governorate: String, university: String, faculty: String) {
        rule.activity.getSharedPreferences("maat_user_settings", android.content.Context.MODE_PRIVATE)
            .edit()
            .putString("governorate", governorate)
            .putString("university", university)
            .putString("faculty", faculty)
            .commit()
    }

    /**
     * الدكتور (١٨ ديسمبر): «لما الشخص بيحدّث من الإعدادات، الشاشة مابتظهرش، بيبقى في شريط في الإعدادات
     * بيعد بس». فزرار التحقق بقى يفتح شاشة التحديث الكاملة بالعداد وسؤال التثبيت، ومفيش نسبة في
     * الإعدادات.
     *
     * The doctor (18 December): updating from the settings showed a bar counting inside the settings
     * instead of the screen. So the check button now opens the full update screen with its counter and
     * install question, and no percentage is drawn in the settings.
     */
    @Test fun theCheckButtonOpensTheFullUpdateScreenInsteadOfCountingInTheSettings() {
        val code = BuildConfig.VERSION_CODE + 1
        com.maat.legal.update.UpdateCenter.reset()
        com.maat.legal.update.UpdateChecker.sourceOverride = {
            Result.success(
                com.maat.legal.update.ReleaseInfo(
                    code, "v" + code, "https://example.invalid/maat.apk", "", 1L, displayVersion = "1.9"
                )
            )
        }
        try {
            rule.onNodeWithText(s(R.string.update_check)).performClick()
            rule.waitForIdle()
            val started = org.robolectric.Shadows.shadowOf(rule.activity).nextStartedActivity
            assertEquals(
                "زرار التحقق بيفتح شاشة التحديث الكاملة",
                com.maat.legal.ui.UpdateActivity::class.java.name,
                started?.component?.className
            )
            // ومفيش عدّاد ولا نسبة في الإعدادات.
            rule.onNodeWithText("٪", substring = true).assertDoesNotExist()
            rule.onNodeWithText("بالمئة", substring = true).assertDoesNotExist()
        } finally {
            com.maat.legal.update.UpdateChecker.sourceOverride = null
            com.maat.legal.update.UpdateCenter.reset()
        }
    }

    /** القيمة اللي على مخزن الجهاز للمفتاح ده. / The value the device store holds for this key. */
    private fun devicePlace(key: String): String =
        rule.activity.getSharedPreferences("maat_user_settings", android.content.Context.MODE_PRIVATE)
            .getString(key, "").orEmpty()

    /**
     * باك-إند بيسجّل اللي بيتكتب على مستند الحساب، وبيرجّع إعدادات سحابية جاهزة عند القراءة.
     * A backend that records what is written to the account document and returns given cloud
     * settings when they are read.
     */
    private class RecordingBackend(
        user: com.maat.legal.lessons.SignedInUser,
        private val cloud: Map<String, Any>
    ) : com.maat.legal.FakeBackend(user) {
        var savedSettings: Map<String, Any>? = null

        override fun getUserSettings(
            user: com.maat.legal.lessons.SignedInUser,
            done: (Result<Map<String, Any>?>) -> Unit
        ) {
            done(Result.success(cloud))
        }

        override fun saveUserSettings(
            user: com.maat.legal.lessons.SignedInUser,
            values: Map<String, Any>,
            done: (Result<Unit>) -> Unit
        ) {
            savedSettings = values
            done(Result.success(Unit))
        }
    }
}
