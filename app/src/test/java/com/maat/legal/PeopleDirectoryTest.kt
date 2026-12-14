package com.maat.legal

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.PeopleDirectory
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.UserRow
import com.maat.legal.ui.MessagesActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * دليل الأسماء والإيميلات مقفول على المعلم: الطالب ما بيقراهوش أصلًا، والمحفوظ في الذاكرة بيتسلّم
 * للحساب اللي اتقرا له بس.
 *
 * The directory of names and addresses is closed to the teacher alone: a student never reads it, and
 * the copy kept in memory is handed only to the account it was read for.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class PeopleDirectoryTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        PeopleDirectory.clear()
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun aStudentAccountNeverReadsTheDirectory() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        c.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
        val student = SignedInUser("s1", "s@example.com", "منى")
        val fake = DirectoryFake(student)
        fake.people.add(
            UserRow(uid = "x1", email = "x@example.com", name = "حد تاني", suspended = false, lastSeenMillis = null)
        )
        PeopleDirectory.clear()
        SubmissionService.backend = fake

        val a = Robolectric.buildActivity(
            MessagesActivity::class.java,
            Intent(ctx, MessagesActivity::class.java)
        ).setup().get()
        ShadowLooper.idleMainLooper()

        // الطالب: مفيش قراءة للدليل ولا لمجموعة المعلمين، والقايمة فاضية لأن مفيش رسايل.
        // The student: no read of the directory and none of the teachers collection, and the list is
        // empty because there are no messages.
        assertEquals("the users collection is not read for a student", 0, fake.userReads)
        assertEquals("the teachers collection is not read for a student", 0, fake.teacherReads)
        assertTrue("no account rows on a student's list", a.uiState.rows.isEmpty())
    }

    @Test fun theKeptDirectoryIsNotHandedToAnotherAccount() {
        val teacher = SignedInUser("t1", TEST_ADMIN_EMAIL, "يوسف")
        val fake = DirectoryFake(teacher)
        fake.people.add(
            UserRow(uid = "s2", email = "s2@example.com", name = "طالب تاني", suspended = false, lastSeenMillis = null)
        )
        PeopleDirectory.clear()
        SubmissionService.backend = fake

        runBlocking { PeopleDirectory.load(teacher) }
        assertNotNull("the teacher's own read is kept", PeopleDirectory.cached(teacher.uid))

        // حساب تاني بقى مسجّل دخول على نفس الجهاز ونفس العملية.
        // Another account is signed in now, on the same device and the same process.
        fake.user = SignedInUser("s9", "s9@example.com", "منى")
        assertNull(
            "the kept directory is never handed to another account",
            PeopleDirectory.cached(teacher.uid)
        )
    }
}
