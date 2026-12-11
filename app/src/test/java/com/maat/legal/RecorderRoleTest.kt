package com.maat.legal

import android.content.Context
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.LecturePublisher
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.RecorderActivity
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Recording and publishing a lecture belong to the teacher account, and nothing else may do it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class RecorderRoleTest {

    // الدور بقى من مستند صلاحية في Firestore، فالكاش بيتظبط قبل كل فحص زي ما بيتظبط عند تسجيل الدخول.
    // The role now comes from a permission document in Firestore, so the cache is seeded before each test the way sign-in seeds it.
    @org.junit.Before fun seedAdminRole() {
        val c =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        c.getSharedPreferences("maat_account", android.content.Context.MODE_PRIVATE).edit()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
    }
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val student = SignedInUser("s1", "maryam@example.com", "مريم")
    private val teacher = SignedInUser("t1", TEST_ADMIN_EMAIL, "يوسف")

    @org.junit.Before fun noModelDownload() {
        // النموذج بيتنزّل في الشاشة الحقيقية بس؛ التست مابيلمسش الشبكة.
        // The model downloads on the real screen only; a test never touches the network.
        com.maat.legal.record.DenoiseModel.downloadOverride = { _, _, done -> done(false) }
    }

    @After fun tearDown() {
        com.maat.legal.record.DenoiseModel.downloadOverride = null
        SubmissionService.backend = com.maat.legal.lessons.FirebaseSubmissionBackend()
    }

    @Test fun aStudentCannotOpenTheRecorder() {
        SubmissionService.backend = LectureFake(student)
        val a = Robolectric.buildActivity(RecorderActivity::class.java).setup().get()
        assertTrue("the screen must close itself for a student", a.isFinishing)
    }

    @Test fun aTeacherOpensTheRecorderNormally() {
        SubmissionService.backend = LectureFake(teacher)
        val a = Robolectric.buildActivity(RecorderActivity::class.java).setup().get()
        assertFalse(a.isFinishing)
        assertNotNull(a.findViewById<View>(android.R.id.content))
    }

    @Test fun theRecorderRowIsOnlyInATeachersMenu() {
        SubmissionService.backend = LectureFake(student)
        val asStudent = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertFalse("no recorder row for a student", menuHas(asStudent, "تسجيل المحاضرات"))

        SubmissionService.backend = LectureFake(teacher)
        val asTeacher = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue("the teacher gets the recorder row", menuHas(asTeacher, "تسجيل المحاضرات"))
    }

    /** The menu rows as the screen builds them, by their spoken description. */
    private fun menuHas(a: android.app.Activity, label: String): Boolean {
        val box = a.findViewById<android.view.ViewGroup>(R.id.drawerItems) ?: return false
        for (i in 0 until box.childCount) {
            if (box.getChildAt(i).contentDescription?.toString()?.startsWith(label) == true) return true
        }
        return false
    }

    @Test fun publishingFromAStudentAccountIsRefusedBeforeAnyUpload() {
        val fake = LectureFake(student)
        var result: Result<com.maat.legal.lessons.Lecture>? = null
        LecturePublisher.publish(ctx, fake, "محاضرة من حساب طالب", ByteArray(1000), 60, null) { result = it }
        assertNotNull(result)
        assertTrue(result!!.isFailure)
        assertEquals(LecturePublisher.NOT_TEACHER, result!!.exceptionOrNull()?.message)
        assertTrue("nothing may be uploaded", fake.lectures.isEmpty())
        assertEquals(0, fake.publishCalls)
    }

    @Test fun publishingFromATeacherAccountGoesThrough() {
        val fake = LectureFake(teacher)
        var result: Result<com.maat.legal.lessons.Lecture>? = null
        LecturePublisher.publish(ctx, fake, "١ محاضرة", ByteArray(1000), 60, null) { result = it }
        assertTrue(result!!.isSuccess)
        assertEquals(1, fake.publishCalls)
        assertEquals(1, fake.lectures.size)
    }

    @Test fun anEmptyTitleIsRefused() {
        val fake = LectureFake(teacher)
        var result: Result<com.maat.legal.lessons.Lecture>? = null
        LecturePublisher.publish(ctx, fake, " ", ByteArray(1000), 60, null) { result = it }
        assertEquals(LecturePublisher.NO_TITLE, result!!.exceptionOrNull()?.message)
        assertEquals(0, fake.publishCalls)
    }
}
