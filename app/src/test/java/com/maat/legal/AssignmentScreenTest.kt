package com.maat.legal

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.NewAssignmentActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * شاشة الواجب الجديد للمعلم: العنوان وخانة الاسم وأربع أزرار اختيار وزرار الحفظ، والتحقق بيقول
 * اللي ناقص بدل ما يحفظ.
 *
 * The new-assignment screen for a teacher: the heading, the title field, four picker buttons and the
 * save button, and the check names what is missing instead of saving.
 *
 * الشاشة كومبوز، فالحالة اللي بتتفتح بيها بتتظبط قبل ما الـrule يفتح النشاط، والقراءة والضغط
 * بيتموا من شجرة الكومبوز.
 * The screen is Compose, so the state it opens in is set before the rule launches the activity, and
 * reads and presses go through the Compose tree.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class AssignmentScreenTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val fake = FakeBackend(SignedInUser("t1", TEST_ADMIN_EMAIL, "يوسف"))

    init {
        val c = ApplicationProvider.getApplicationContext<Context>()
        c.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
        SubmissionService.backend = fake
    }

    @get:org.junit.Rule val compose = createAndroidComposeRule<NewAssignmentActivity>()

    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun aTeacherGetsTheTitleFieldTheFourPickersAndTheSaveButton() {
        assertFalse("a teacher stays on the screen", compose.activity.isFinishing)
        // «تكليف جديد» في الشريط مرة واحدة، ومفيش عنوان تاني في الصفحة.
        // "New assignment" is in the bar once, and there is no second title in the page.
        // الوسم بقى في شجرة الكومبوز (المضيف الواحد)، فبنقراه من الـsemantics مش من شجرة الـViews.
        // The tag lives in the Compose tree now (the one host), so it is read from the semantics
        // instead of the View tree.
        compose.onNodeWithTag("new_heading").assertExists()
        compose.onNodeWithTag("new_title").assertExists()
        compose.onNodeWithTag("new_kind").assertExists()
        compose.onNodeWithTag("new_target").assertExists()
        compose.onNodeWithTag("new_due").assertExists()
        compose.onNodeWithTag("new_students").assertExists()
        compose.onNodeWithTag("new_save").assertExists()
        compose.onNodeWithTag("new_teacher_only").assertDoesNotExist()
    }

    @Test fun savingWithNothingChosenSaysWhatIsMissing() {
        compose.onNodeWithTag("new_title").performTextReplacement("واجب أول")
        compose.onNodeWithTag("new_save").performClick()
        // العنوان موجود، فاللي ناقص هو الدرس.
        // The title is there, so what is missing is the lesson.
        assertEquals(ctx.getString(R.string.assign_need_lesson), compose.activity.uiState.status)
    }
}

/**
 * حساب مش معلم: سطر واحد بيقول كده، ومفيش خانة ولا زرار.
 * An account that is not a teacher: one line says so, with no field and no buttons.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class AssignmentStudentTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val fake = FakeBackend(SignedInUser("u1", "s@example.com"))
    init {
        val c = ApplicationProvider.getApplicationContext<Context>()
        c.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
        SubmissionService.backend = fake
    }

    @get:org.junit.Rule val compose = createAndroidComposeRule<NewAssignmentActivity>()

    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun aStudentSeesTheTeacherOnlyLineAndNothingElse() {
        assertTrue(compose.activity.uiState.teacherOnly)
        compose.onNodeWithTag("new_teacher_only").assertExists()
        compose.onNodeWithTag("new_title").assertDoesNotExist()
        compose.onNodeWithTag("new_save").assertDoesNotExist()
    }
}
