package com.maat.legal

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.LessonRepository
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionRow
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.SubmittedAnswer
import com.maat.legal.ui.StudentFileActivity
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** The admin taps a student's name and hears that student's own numbers, in sentences. */@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class StudentFileTest {

    // الدور بقى من مستند صلاحية في Firestore، فالكاش بيتظبط قبل كل فحص زي ما بيتظبط عند تسجيل الدخول.
    // The role now comes from a permission document in Firestore, so the cache is seeded before each test the way sign-in seeds it.
    @org.junit.Before fun seedAdminRole() {
        val c =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        c.getSharedPreferences("maat_account", android.content.Context.MODE_PRIVATE).edit()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
    }
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val admin = SignedInUser("a1", TEST_ADMIN_EMAIL, "يوسف")
    private val lessonId = "ll-09-parties"

    @After fun tearDown() { SubmissionService.backend =com.maat.legal.lessons.FirebaseSubmissionBackend() }
    private fun open(): Activity {
        val intent = Intent(ctx, StudentFileActivity::class.java)
            .putExtra(StudentFileActivity.EXTRA_UID, "u1")
            .putExtra(StudentFileActivity.EXTRA_NAME, "مريم")
            .putExtra(StudentFileActivity.EXTRA_EMAIL, "m@example.com")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return Robolectric.buildActivity(StudentFileActivity::class.java, intent).setup().get()
    }

    /**
     * السطر اللي الشاشة بترسمه تحت الاسم ده. الشاشة بقت Compose، فالسطور بتتقرا من اللي الشاشة
     * رسمته فعلًا بدل ما يتدور عليها في شجرة الـViews القديمة.
     */
    private fun tagged(a: Activity, tag: String): String {
        val file = a as? com.maat.legal.ui.StudentFileActivity ?: return ""
        return file.rendered[tag].orEmpty()
    }

    private fun backend(submissions: List<SubmissionRow>, done: Set<String> = emptySet()) =
        object : AdminFake(admin) {
            override fun listSubmissions(cb: (Result<List<SubmissionRow>>) -> Unit) =cb(Result.success(submissions))
            override fun listAllDone(cb: (Result<Set<String>>) -> Unit) =cb(Result.success(done))
        }

    @Test fun theTeachersScreenShowsTheStudentsOwnNumbers() {
        val bank = LessonRepository.lesson(ctx, lessonId)!!.bank
        val q = bank.first()
        val row = SubmissionRow("u1_$lessonId", "u1", lessonId, "m@example.com", null, null, listOf(
            SubmittedAnswer(q.id, "", q.options[q.correctIndex]),
            SubmittedAnswer(q.id, "", "غلط")
        ), null, 1_700_000_000_000L, null)
        SubmissionService.backend = backend(listOf(row), setOf("as1|u1"))
        val a = open()
        ShadowLooper.idleMainLooper()
        assertTrue(tagged(a, "sf_exams").contains("١"))
        assertTrue(tagged(a, "sf_questions").contains("١ من ٢"))
        assertTrue("the average must be spoken with how many exams it came from", tagged(a,
"sf_average").contains("٥٠"))
        assertTrue(tagged(a, "sf_assignments").contains("١"))
        assertTrue(tagged(a, "sf_last").contains("٢٠٢٣") || tagged(a,
"sf_last").contains("٢٠٢٤"))
        assertTrue(tagged(a, "sf_lesson_$lessonId").contains(LessonRepository.lesson(ctx, lessonId)!!.title))
    }

    @Test fun aStudentWithNoActivityIsToldSoInsteadOfSeeingZeroes() {
        SubmissionService.backend = backend(emptyList())
        val a = open()
        ShadowLooper.idleMainLooper()
        assertTrue(tagged(a, "student_file_no_data").isNotBlank())
        assertEquals("", tagged(a, "sf_average"))
    }

    @Test fun aStudentAccountCannotOpenTheScreen() {
        SubmissionService.backend = AdminFake(SignedInUser("s1", "maryam@example.com", "مريم"))
        val a = open()
        assertTrue(tagged(a, "student_file_denied").isNotBlank())
        assertEquals("", tagged(a, "sf_exams"))
        // الطالب اللي بيدخل ملف حد تاني ما بيشوفش زرار رسالة، لأن مفيش ملف أصلًا.
        // A student who opens someone else's file sees no message button, because there is no file.
        assertEquals("", (a as com.maat.legal.ui.StudentFileActivity).messageLabel.value)
    }

    /**
     * ملف الطالب فيه زرار «أرسل رسالة»: اسمه ووصفه اللي قارئ الشاشة بيقوله، وبيفتح محادثة مع الطالب
     * ده بالذات مش صندوق المعلمين.
     * The student's file carries a "send a message" button: its text and the description the screen
     * reader says, and it opens a conversation with this student, not the teachers' inbox.
     */
    @Test fun theFileOffersAConversationWithTheStudentHimself() {
        SubmissionService.backend = backend(emptyList())
        val a = open() as com.maat.legal.ui.StudentFileActivity
        ShadowLooper.idleMainLooper()
        assertEquals(ctx.getString(R.string.contacts_message), a.messageLabel.value)
        assertTrue(
            "وصف الزرار بيقول الرسالة بتروح لمين: ${a.messageHint.value}",
            a.messageHint.value.contains("مريم")
        )
        a.openMessage()
        val started = org.robolectric.Shadows.shadowOf(a).nextStartedActivity
        assertEquals(
            com.maat.legal.ui.MessagesActivity::class.java.name,
            started.component?.className
        )
        assertEquals("u1", started.getStringExtra(com.maat.legal.ui.MessagesActivity.EXTRA_TO_UID))
        assertEquals("m@example.com", started.getStringExtra(com.maat.legal.ui.MessagesActivity.EXTRA_TO_EMAIL))
    }
}
