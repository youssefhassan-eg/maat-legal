package com.maat.legal

import android.content.Context
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.ProfileActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * سطر كود الحساب في الملف الشخصي: بيظهر للطالب ومش للمعلم، وبيقول إنه هو اللي الدخول بيحصل بيه،
 * والحساب القديم من غير كود بيقول حالته بنفس كلام شاشة «كود الحساب».
 *
 * The account code line in the profile: shown to a student and not to a teacher, saying it is what
 * the person signs in with, and an old account with no code says its state in the access-code
 * screen's own words.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class ProfileCodeLineTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val fake = AdminFake(SignedInUser("u7", "s@example.com"))

    init {
        val c = ApplicationProvider.getApplicationContext<Context>()
        c.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
        fake.verified = true
        SubmissionService.backend = fake
        SubmissionService.onlineOverride = true
        // الحساب موثّق بكود طالب، والكود في الكاش اللي شاشة كود الحساب بتقرا منه.
        // The account is verified by a student code, with the code in the cache the access-code
        // screen reads from.
        c.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit()
            .putBoolean("verified_u7", true)
            .putString("code_u7", "100123")
            .putString("code_type_u7", "student")
            .apply()
    }

    @get:org.junit.Rule val compose = createAndroidComposeRule<ProfileActivity>()

    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        SubmissionService.onlineOverride = null
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun theProfileShowsTheCodeAndSaysWhatItIsFor() {
        val line = compose.activity.uiState.codeLine
        assertTrue("السطر فيه الكود / the line carries the code: $line", line.contains("100123"))
        assertTrue(
            "والسطر بيقول إنه هو اللي الدخول بيه / the line says what the code is for: $line",
            line.contains("بتدخل بيه")
        )
        compose.onNodeWithTag("profile_code").assertExists()
    }

    @Test fun theTypeWordIsSaidOnceBecauseTheCodeCarriesIt() {
        // الكود الحقيقي آخره كلمة النوع، فالسطر مايعيدهاش تاني، والأرقام بتتعرض زي ما هي متخزنة.
        // A real code ends with the type word, so the line does not say it a second time, and the
        // digits read as stored.
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit()
            .putString("code_u7", "10220265995167student")
            .putString("code_type_u7", "student")
            .apply()
        compose.activity.recreate()
        val line = compose.activity.uiState.codeLine
        assertEquals(
            "كلمة النوع بتتقال مرة واحدة / the type word is said once: $line",
            1,
            line.split("student").size - 1
        )
        assertTrue(
            "الكود بيتعرض زي ما هو متخزن / the code reads as stored: $line",
            line.contains("10220265995167student")
        )
    }

    @Test fun anOldAccountWithoutACodeSaysItsStateInTheCodeScreenWords() {
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit()
            .remove("code_u7").apply()
        // الشاشة بتتفتح من جديد بالكاش الجديد، زي ما بتتفتح بعد أي رجوع للملف.
        // The screen is opened again on the new cache, the way it opens after any return to it.
        compose.activity.recreate()
        assertEquals(
            ctx.getString(R.string.code_state_legacy),
            compose.activity.uiState.codeLine
        )
    }
}
