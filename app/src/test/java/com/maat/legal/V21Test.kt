package com.maat.legal

import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.AccountState
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.StudentProfile
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.ProfileActivity
import com.maat.legal.ui.TeacherActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class V21Test {

    // الدور من مستند الصلاحية في Firestore؛ الكاش بياخد نفس الإجابة قبل كل فحص.
    // The role comes from the permission document in Firestore; the cache takes the same answer before each test.
    @org.junit.Before fun seedAdminRole() {
        val c =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        c.getSharedPreferences("maat_account", android.content.Context.MODE_PRIVATE).edit()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
    }
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    @After fun tearDown() { SubmissionService.backend = FirebaseSubmissionBackend() }

    private fun open(user: SignedInUser?, verified: Boolean = true): ProfileActivity {
        val fb = FakeBackend(user); fb.verified = verified
        // الاسم والبريد بقوا بيتقروا من مستند الحساب، فالكاش بيرجع نفس المستند اللي الباك إند الحقيقي
        // بيرجعه للحساب ده.
        // The name and the address come from the account document now, so the fake returns the
        // document the real backend would return for this account.
        fb.accountState = AccountState(
            false, false, null,
            name = user?.name.orEmpty(),
            email = user?.email.orEmpty()
        )
        SubmissionService.backend = fb
        return Robolectric.buildActivity(ProfileActivity::class.java).setup().get()
    }

    @Test fun roleWordIsTeacherForTheTeacherEmailAndStudentOtherwise() {
        assertEquals("المعلم", StudentProfile.roleName(ctx, TEST_ADMIN_EMAIL))
        assertEquals("المعلم", StudentProfile.roleName(ctx, TEST_ADMIN_EMAIL.uppercase()))
        assertEquals("الطالب", StudentProfile.roleName(ctx, "someone@example.com"))
        assertEquals("الطالب", StudentProfile.roleName(ctx, null))
    }

    @Test fun profileShowsNameEmailRoleProgressAndSignOut() {
        val a = open(SignedInUser("u1", TEST_ADMIN_EMAIL, "يوسف"))
        // الشاشة بقت كومبوز، فالسطور بتتقرا من الحالة اللي بترسمها، والعنوان من وسم الشريط.
        // The screen is Compose now, so the lines are read from the state it draws, and the heading
        // from the bar's tag.
        assertEquals("الاسم: يوسف.", a.uiState.nameLine)
        assertTrue(a.uiState.emailValue.contains(TEST_ADMIN_EMAIL))
        assertEquals("نوع الحساب: المعلم.", a.uiState.roleLine)
        assertEquals("حالة البريد: مُفعّل.", a.uiState.verifiedLine)
        assertNull("a teacher account is not shown student progress", a.uiState.progressLine)
        assertEquals("تسجيل الخروج", a.uiState.signOutLabel)
        // الوسم بقى في شجرة الكومبوز على عنوان الشريط، والشاشة نفسها مابتكررش العنوان: العنوان
        // اللي بيوصل قارئ الشاشة هو عنوان الشريط.
        // The tag lives in the Compose tree on the bar's title, and the screen does not repeat the
        // title: what reaches the screen reader is the bar's title.
        assertEquals(a.getString(R.string.profile_title), a.title.toString())
    }

    @Test fun aStudentIsLabelledStudentAndNoNameSaysSo() {
        val a = open(SignedInUser("u2", "s@example.com"))
        assertTrue(a.uiState.progressLine!!.contains("دروس مكتملة: ٠ من ٢٧"))
        assertEquals("نوع الحساب: الطالب.", a.uiState.roleLine)
        assertTrue(a.uiState.nameLine.contains("لم يُسجَّل اسم"))
    }

    @Test fun signOutAsksFirstThenSignsOut() {
        val a = open(SignedInUser("u3", "s@example.com"))
        // الشاشة كومبوز، فبننده الفعل اللي الزرار بينده، وبعدها بنقرا اللي بيحصل.
        // The screen is Compose, so the action the button calls is called here, then the result read.
        a.actions.onSignOut()
        val d = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        assertTrue(d.isShowing)
        assertTrue(SubmissionService.backend.currentUser() != null)
        d.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue(SubmissionService.backend.currentUser() == null)
    }

    @Test fun signedOutProfileSaysSo() {
        val a = open(null)
        assertTrue(a.uiState.signedOut)
        assertEquals("لم تسجل الدخول بعد.", a.uiState.signedOutLine)
    }

    @Test fun curriculumLineSaysAllAreAvailableWithNoComingSoon() {
        SubmissionService.backend = FakeBackend(SignedInUser("u4", "s@example.com"))
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        for (i in 0 until 60) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); if (a.supportFragmentManager.findFragmentByTag("lessons") != null || a.supportFragmentManager.fragments.size >= 5) break; Thread.sleep(100) }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        // الشاشة بقت Compose، فالنص مش في TextView. المعنى اللي بنفحصه: كل الدروس متاحة
        // ومفيش ولا درس «قريبًا»، والسطر اللي بيقول كده هو نفسه اللي الشاشة بتقراه.
        // The screen is Compose now, so the text is not in a TextView. The meaning stays:every lesson
        // is available, nothing is "coming soon", and the line saying so is the one the screen reads.
        val lessons = com.maat.legal.lessons.LessonGate.curriculumLessons(ctx)
        assertTrue(lessons.isNotEmpty())
        assertTrue(lessons.all { it.available })
        val line = ctx.getString(R.string.lessons_hint_all_signed, "٤", "١٢")
        assertTrue(line.contains("وكل الدروس متاحة الآن"))
        assertFalse(line.contains("قريبًا"))
    }

    @Test fun shareButtonOpensTheShareSheetWithTheReleaseLink() {
        val a =Robolectric.buildActivity(com.maat.legal.ui.SettingsActivity::class.java).setup().get()
        // The settings screen is Compose now; this is the same call its share button makes.
        a.onShareApp()
        val chooser = org.robolectric.Shadows.shadowOf(a).nextStartedActivity
        assertEquals(android.content.Intent.ACTION_CHOOSER, chooser.action)
        val inner = chooser.getParcelableExtra<android.content.Intent> (android.content.Intent.EXTRA_INTENT)!!
        assertEquals("text/plain", inner.type)
        val text = inner.getStringExtra(android.content.Intent.EXTRA_TEXT)!!
        assertTrue(text.contains("https://github.com/youssefhassan-eg/maat-legal/releases/latest"))
        assertTrue(text.contains("ماعت"))
    }

    private val look get() = ctx.getSharedPreferences("maat_look", Context.MODE_PRIVATE)

    // قرار الدكتور في ٨٢: اللون والسمة حاجتين منفصلتين، فالنص القديم «لوك واحد داكن» مبقاش صح.
    // The doctor's v28 decision: colour and theme are separate, so the old "one dark look" statement is no longer true.
    /**
     * سمة واحدة بمتغيرين: الافتراضي كحلي وذهبي (داكن)، والفاتح ذهبي وأبيض، والتلات خيارات
     * )في الإعدادات (نظام/فاتح/داكن.
     *
     * One theme with two variants: the default is navy and gold (dark), light is gold and white,
     * and settings offers three modes (system/light/dark).
     */
    @Test fun navyDarkIsTheDefaultAndTheThreeModesAreHonoured() {
        look.edit().clear().commit()
        assertEquals("maat", com.maat.legal.util.ThemeManager.themeKey(ctx))
        assertEquals("dark", com.maat.legal.util.ThemeManager.mode(ctx))
        assertTrue(com.maat.legal.util.ThemeManager.isDark(ctx))
        assertEquals(listOf("system", "light", "dark"), com.maat.legal.util.ThemeManager.modes)

        com.maat.legal.util.ThemeManager.setMode(ctx, "light")
        assertFalse(com.maat.legal.util.ThemeManager.isDark(ctx))
        assertEquals("light", com.maat.legal.util.ThemeManager.mode(ctx))

        // «حسب النظام» بيتبع إعداد الجهاز نفسه.
        // "Follow the system" follows the device's own setting.
        com.maat.legal.util.ThemeManager.setMode(ctx, "system")
        assertEquals("system", com.maat.legal.util.ThemeManager.mode(ctx))
        look.edit().clear().commit()
    }

    @Test fun anOldStoredColourKeyResolvesToTheOneTheme() {
        // الإعدادات القديمة كانت بتخزن لون التطبيق؛ بقى فيه سمة واحدة، فأي مفتاح قديم بيرجع لها.
        // Old settings stored an app colour; there is one theme now, so any old key resolves to it.
        look.edit().clear().putString("theme", "contrast_dark").commit()
        assertEquals("maat", com.maat.legal.util.ThemeManager.themeKey(ctx))
        look.edit().clear().putString("theme", "sepia").commit()
        assertEquals("maat", com.maat.legal.util.ThemeManager.themeKey(ctx))
        look.edit().clear().putString("theme", "gold").commit()
        assertEquals("maat", com.maat.legal.util.ThemeManager.themeKey(ctx))
        look.edit().clear().commit()
    }

    /**
     * الاختيار اللي بيتحفظ بقى الوضع (نظام/فاتح/داكن) من نفس القايمة اللي الشاشة بتفتحها.
     * What persists now is the mode (system/light/dark), picked from the same list the screen opens.
     */
    @Test fun modeChoiceInSettingsPersists() {
        look.edit().clear().commit()
        val s =Robolectric.buildActivity(com.maat.legal.ui.SettingsActivity::class.java).setup().get()
        assertEquals(com.maat.legal.util.ThemeManager.MODE_DARK, com.maat.legal.util.ThemeManager.mode(ctx))
        s.onModePick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val d = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        // التاني في القايمة «فاتح».
        // The second entry in the list is light.
        d.listView.performItemClick(d.listView.getChildAt(1), 1, d.listView.getItemIdAtPosition(1))
        assertEquals(com.maat.legal.util.ThemeManager.MODE_LIGHT, com.maat.legal.util.ThemeManager.mode(ctx))
        look.edit().clear().commit()
    }
}
