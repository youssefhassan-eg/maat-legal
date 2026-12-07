package com.maat.legal

import android.content.Context
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.data.SettingsStore
import com.maat.legal.data.Universities
import com.maat.legal.ui.SettingsActivity
import com.maat.legal.ui.compose.SettingsSection
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * الخريج: اختيار «خريج» جوه قايمة الجامعات، ومش بيتطلب منه جامعة ولا كلية، وبيقدر يكمل.
 * A graduate: "Graduate" is a choice inside the university list, no university and no faculty are
 * asked of them, and they can carry on.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class GraduateChoiceTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @get:org.junit.Rule val rule = createAndroidComposeRule<SettingsActivity>()

    @After fun tearDown() {
        SettingsStore.clear(ctx)
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun graduateIsAChoiceInTheUniversityList() {
        // «خريج» أول اختيار في نفس القايمة اللي فيها الجامعات.
        // "Graduate" is the first choice in the same list that holds the universities.
        assertEquals("graduate comes first", Universities.GRADUATE, Universities.choices().first())
        assertTrue("the universities are still there", Universities.choices().size > 10)
        assertTrue("graduate is recognised", Universities.isGraduate(Universities.GRADUATE))
        assertTrue("a university is not a graduate", !Universities.isGraduate("جامعة القاهرة"))
    }
    @Test fun aGraduateHasNoFacultiesAndIsNotAUniversity() {
        // مفيش كليات للخريج، وهو مش جامعة معروفة، فمفيش حاجة بتقفله.
        // A graduate has no faculties and is not a known university, so nothing blocks them.
        assertTrue("no faculties for a graduate", Universities.facultiesOf(Universities.GRADUATE).isEmpty())
        assertEquals("a graduate is not a university", null, Universities.named(Universities.GRADUATE))
    }

    @Test fun theGraduateChoiceLivesOnTheCreateAccountScreenAndTheFacultyIsFixed() {
        // «خريج» بقى اختيار في قايمة جامعات شاشة إنشاء الحساب، والكلية بقت وصف ثابت في التطبيق كله
        // — والخريج خريج حقوق برضه، فبتتكتب له.
        // "Graduate" is now a choice in the create-account screen's university list, and the faculty
        // is a fixed label for the whole app — and a graduate is a law graduate too, so it is written
        // for them as well.
        assertEquals("كلية الحقوق", ctx.getString(R.string.faculty_fixed))
        assertEquals("graduate comes first", Universities.GRADUATE, Universities.choices().first())
        assertTrue("the universities are still there", Universities.choices().size > 10)
        // ومكان الدراسة مابقاش في الإعدادات خلاص.
        // The place of study is not in the settings any more.
        rule.activity.onOpenSection(SettingsSection.GENERAL)
        rule.waitForIdle()
        rule.onNodeWithTag("settings_university").assertDoesNotExist()
        rule.onNodeWithText(ctx.getString(R.string.settings_university_heading)).assertDoesNotExist()
        rule.onNodeWithText(ctx.getString(R.string.settings_governorate_heading)).assertDoesNotExist()
    }
}
