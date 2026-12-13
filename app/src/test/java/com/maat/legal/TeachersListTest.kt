package com.maat.legal

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.TeacherCard
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.failureCode
import com.maat.legal.ui.MessagesActivity
import com.maat.legal.ui.TeachersActivity
import com.maat.legal.ui.compose.maatColors
import com.maat.legal.ui.compose.teacherCardFill
import com.maat.legal.util.ThemeManager
import com.maat.legal.util.toArabicDigits
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/** الدليل زي السحابة، وكروت المعلمين زي ما المعلم نفسه بيبعتها. */
/** The directory as the cloud has it, with the teacher cards a teacher publishes. */
class TeachersFake(user: SignedInUser?) : FakeBackend(user) {
    var cards: List<TeacherCard> = emptyList()
    var failure: Throwable? = null
    var reads = 0
    override fun listTeachers(done: (Result<List<TeacherCard>>) -> Unit) {
        reads++
        val f = failure
        done(if (f != null) Result.failure(f) else Result.success(cards))
    }
}

/**
 * قايمة المعلمين عند الطالب: كل المعلمين بالاسم، والكلية تحت الاسم، والكلية الفاضية بتقول حالتها،
 * والضغط على الاسم بيفتح محادثة مع صاحب الاسم نفسه، وفشل القراءة بيتقال بكوده.
 *
 * The teachers list for a student: every teacher by name, the faculty under the name, an empty
 * faculty saying its own state, picking a name opening a conversation with that person, and a failed
 * read said with its code.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class TeachersListTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val fake = TeachersFake(SignedInUser("s1", "student@example.com", "يوسف"))

    init {
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
        // طالب عادي، مش معلم: القايمة دي للطالب.
        // An ordinary student, not a teacher: this list is the student's.
        fake.cards = listOf(
            TeacherCard("t1", "أ. أحمد", "حقوق"),
            TeacherCard("t2", "د. مريم", "اقتصاد وعلوم سياسية")
        )
        SubmissionService.backend = fake
        SubmissionService.onlineOverride = true
    }

    @get:org.junit.Rule val compose = createAndroidComposeRule<TeachersActivity>()

    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        SubmissionService.onlineOverride = null
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun everyTeacherIsListedByNameWithTheirFacultyUnderIt() {
        val rows = compose.activity.uiState.rows
        assertEquals(2, rows.size)
        val first = rows.first { it.uid == "t1" }
        assertEquals("أ. أحمد", first.name)
        assertEquals("الكلية تحت الاسم / the faculty is under the name", "حقوق", first.line)
        assertTrue(
            "الجملة اللي بتتقال فيها إن الضغط بيفتح محادثة / the spoken line says a tap opens a conversation: ${first.spoken}",
            first.spoken.contains(ctx.getString(R.string.teachers_open_hint))
        )
        compose.onNodeWithTag("teacher_row_0").assertExists()
    }

    /**
     * البند العاشر: في الفاتح كان الاسم على الخلفية على طول، مفيش كارت. الكارت لازم يتشوف على الصفحة
     * الفاتحة، وعدد الكروت قد عدد المعلمين، والحشو والزوايا والمسافة زي الكحلي لأنهم نفس الكود.
     *
     * Item ten: in the light version the name sat straight on the background with no card. The card has
     * to be visible on the light page, one per teacher, with the navy version's padding, corners and
     * spacing because they are the same code.
     */
    @Test fun everyTeacherSitsInACardYouCanSeeOnTheLightPage() {
        val wasMode = ThemeManager.mode(ctx)
        val wasColour = ThemeManager.colourKey(ctx)
        try {
            ThemeManager.setMode(ctx, ThemeManager.MODE_LIGHT)
            ThemeManager.setColour(ctx, ThemeManager.COLOUR_GOLD)
            // سياق بسمة النسخة الفاتحة نفسها، زي ما الشاشة بتاخدها في BaseActivity.
            // A context on the light version's own theme, the way a screen takes it in BaseActivity.
            val light = maatColors(
                androidx.appcompat.view.ContextThemeWrapper(ctx, ThemeManager.theme(ctx).style)
            )
            assertFalse("النسخة الفاتحة / the light version", light.isDark)
            val fill = teacherCardFill(light)
            val gap = Math.abs(fill.red - light.bg.red) +
                Math.abs(fill.green - light.bg.green) +
                Math.abs(fill.blue - light.bg.blue)
            assertTrue(
                String.format("كارت بلون الصفحة نفسه، مش بيتشوف / the card is the page colour: %.2f", gap),
                gap > 0.12f
            )
            // الكحلي زي ما هو: الكارت لسه لون السمة.
            // Navy stays as it was: the card is still the theme's card colour.
            ThemeManager.setMode(ctx, ThemeManager.MODE_DARK)
            val dark = maatColors(
                androidx.appcompat.view.ContextThemeWrapper(ctx, ThemeManager.theme(ctx).style)
            )
            assertEquals(dark.card, teacherCardFill(dark))
        } finally {
            ThemeManager.setMode(ctx, wasMode)
            ThemeManager.setColour(ctx, wasColour)
        }
        val rows = compose.activity.uiState.rows
        assertEquals(2, rows.size)
        for (i in rows.indices) compose.onNodeWithTag("teacher_row_$i").assertExists()
    }

    @Test fun theStatusLineSaysHowManyTeachersThereAre() {
        // الرقم بيتكتب بأرقام الواجهة زي باقي الشاشات، فالاختبار بيبني نفس السطر بنفس الطريقة.
        // The number is written in the interface's digits like the other screens, so the test builds
        // the same line the same way.
        assertEquals(
            ctx.getString(R.string.teachers_count, 2.toArabicDigits()),
            compose.activity.uiState.status
        )
    }

    @Test fun aTeacherWithNoFacultySaysSoInsteadOfHidingTheLine() {
        fake.cards = listOf(TeacherCard("t3", "أ. سامي", ""))
        compose.activity.recreate()
        val row = compose.activity.uiState.rows.single()
        assertEquals(ctx.getString(R.string.teachers_no_faculty), row.line)
    }

    @Test fun pickingANameOpensTheConversationWithThatTeacher() {
        compose.onNodeWithTag("teacher_row_0").performClick()
        val started = Shadows.shadowOf(compose.activity).nextStartedActivity
        assertEquals(MessagesActivity::class.java.name, started.component?.className)
        val rows = compose.activity.uiState.rows
        val first = rows.first()
        assertEquals(first.uid, started.getStringExtra(MessagesActivity.EXTRA_TO_UID))
        assertEquals(first.name, started.getStringExtra(MessagesActivity.EXTRA_TO_NAME))
    }

    @Test fun aFailedReadIsSaidWithItsCodeAndTheListStaysEmpty() {
        fake.failure = IllegalStateException("denied")
        fake.cards = emptyList()
        compose.activity.recreate()
        assertTrue(compose.activity.uiState.rows.isEmpty())
        assertEquals(
            ctx.getString(R.string.contacts_load_failed, failureCode(IllegalStateException("denied"))),
            compose.activity.uiState.status
        )
        compose.onNodeWithTag("teachers_empty").assertExists()
    }

    @Test fun theAccountNeverListsItself() {
        fake.cards = listOf(
            TeacherCard("s1", "يوسف", "حقوق"),
            TeacherCard("t1", "أ. أحمد", "حقوق")
        )
        compose.activity.recreate()
        assertFalse(
            "الحساب نفسه مايتعرضش في القايمة / the account itself is not listed",
            compose.activity.uiState.rows.any { it.uid == "s1" }
        )
    }
}
