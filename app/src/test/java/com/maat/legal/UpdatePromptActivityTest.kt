package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.ui.UpdateActivity
import com.maat.legal.ui.UpdatePromptActivity
import com.maat.legal.update.ReleaseInfo
import com.maat.legal.update.UpdateCenter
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * شاشة سؤال التحديث: «لا» بتقفل الشاشة كلها ومابتوديش لأي مكان، و«نعم» بتفتح شاشة التنزيل بنفس
 * الإصدار، والملاحظات بتوصل للشاشة من غير رقم البناء.
 *
 * The update question screen: "no" closes the whole screen and leads nowhere, "yes" opens the download
 * screen on the same release, and the notes reach the screen without the build number.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class UpdatePromptActivityTest {

    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Before fun setUp() {
        UpdateCenter.reset()
    }

    @After fun tearDown() {
        UpdateCenter.reset()
    }

    /** إصدار أحدث برقم بناء داخلي ٤٩ ورقم نسخة ١.٢: اللي بيتقال للمستخدم ١.٢ بس. */
    /** A newer release with internal build 49 and version name 1.2: the user is told 1.2 only. */
    private fun info(notes: String = "## الجديد\n\n- **إصلاح في الترقية:** بيحمي بياناتك القديمة.") =
        ReleaseInfo(49, "v49", "https://example.invalid/maat.apk", notes, 4L, displayVersion = "1.2")

    private fun open(
        notes: String = "## الجديد\n\n- **إصلاح في الترقية:** بيحمي بياناتك القديمة."
    ): ActivityController<UpdatePromptActivity> {
        val controller = Robolectric
            .buildActivity(UpdatePromptActivity::class.java, UpdatePromptActivity.intent(ctx, info(notes)))
            .setup()
        ShadowLooper.idleMainLooper()
        return controller
    }

    @Test fun noClosesTheWholeScreenAndLeadsNowhere() {
        val a = open().get()
        a.decline()
        ShadowLooper.idleMainLooper()
        assertTrue("شاشة السؤال لازم تقفل / the question screen must close", a.isFinishing)
        assertNull("«لا» مابتفتحش أي شاشة، ولا الإعدادات", shadowOf(a).nextStartedActivity)
        assertTrue("مفيش سؤال تاني في نفس الفتحة", UpdateCenter.promptDeclined)
    }

    @Test fun yesOpensTheDownloadScreenOnTheSameRelease() {
        val a = open().get()
        a.accept()
        ShadowLooper.idleMainLooper()
        val next = shadowOf(a).nextStartedActivity
        assertNotNull("«نعم» لازم تفتح شاشة التنزيل", next)
        assertEquals(UpdateActivity::class.java.name, next.component?.className)
        // نفس الإصدار بيتنقل: رقم النسخة اللي بيتقال، ومش رقم البناء.
        val passed = UpdateActivity.infoFrom(next)
        assertNotNull("شاشة التنزيل لازم تلاقي الإصدار", passed)
        assertEquals("1.2", passed!!.displayVersion)
        assertTrue("الشاشة بتقفل بعد ما شاشة التنزيل تفتح", a.isFinishing)
    }

    @Test fun oneAnswerOnly() {
        val a = open().get()
        a.accept()
        a.decline()
        ShadowLooper.idleMainLooper()
        assertFalse("«نعم» ثم «لا» مابيقلبوش القرار", UpdateCenter.promptDeclined)
    }

    @Test fun theNotesReachTheScreenAndTheBuildNumberDoesNot() {
        val a = open().get()
        val ui = a.ui
        assertTrue(ui.notes.toString(), ui.notes.contains("الجديد"))
        assertTrue(
            ui.notes.toString(),
            ui.notes.contains("إصلاح في الترقية: بيحمي بياناتك القديمة.")
        )
        val texts = listOf(ui.heading, ui.versionText, ui.question, ui.notesHeading) + ui.notes
        for (text in texts) {
            assertFalse("رقم البناء ظهر في: $text", text.contains("49") || text.contains("٤٩"))
        }
        assertTrue("رقم النسخة بيتقال", ui.versionText.contains("1.2") || ui.versionText.contains("١.٢"))
        assertNull("مفيش رسالة نقص والملاحظات موجودة", ui.notesUnavailable)
    }

    @Test fun aReleaseWithNoNotesStillAsks() {
        val a = open("").get()
        assertTrue("مفيش ملاحظات", a.ui.notes.isEmpty())
        assertEquals(ctx.getString(R.string.update_notes_unavailable), a.ui.notesUnavailable)
        assertEquals(ctx.getString(R.string.update_notes_heading), a.ui.notesHeading)
    }

    @Test fun theQuestionNeverPointsAtTheSettingsScreen() {
        val a = open().get()
        val texts = listOf(a.ui.heading, a.ui.versionText, a.ui.question, a.ui.notesHeading) +
            a.ui.notes + listOfNotNull(a.ui.notesUnavailable)
        for (text in texts) {
            assertFalse("الشاشة بتذكر الإعدادات: $text", text.contains("الإعدادات"))
        }
    }
}
