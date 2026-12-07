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

    /**
     * قسم الشكل: سمة واحدة (الوضع: نظام/فاتح/داكن) وحجم الخط واسم الخط ووزنه.
     * ملف التصميم شال صف «لون التطبيق» لأن بقى فيه سمة واحدة بمتغيرين.
     *
     * The look section: one theme (the mode: system/light/dark), the text size, the font name and
     * its weight. The design file dropped the app-colour row because one theme with two variants
     * replaced the two colour themes.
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
}
