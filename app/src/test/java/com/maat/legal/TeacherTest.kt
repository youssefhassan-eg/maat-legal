package com.maat.legal

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.TeacherActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.maat.legal.util.toArabicDigits

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class TeacherTest {

    // الدور من مستند الصلاحية في Firestore؛ الكاش بياخد نفس الإجابة قبل كل فحص.
    // The role comes from the permission document in Firestore; the cache takes the same answer before each test.
    @org.junit.Before fun seedAdminRole() {
        val c =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        c.getSharedPreferences("maat_account", android.content.Context.MODE_PRIVATE).edit()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
    }

    private lateinit var fake: FakeBackend
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val docId = "uid-1_ll-09-parties"
    @Before fun setUp() {
        SubmissionService.onlineOverride = true
        fake = FakeBackend()
        SubmissionService.backend = fake
        fake.user = SignedInUser("uid-t", TEST_ADMIN_EMAIL)
        fake.verified = true
        fake.docs[docId] = linkedMapOf(
            "userId" to "uid-1",
            "lessonId" to "ll-09-parties",
            "email" to "maryam@example.com",
            "answers" to eightRightTwoWrong(),
            "essay" to "إجابة الطالبة في الاختبار المقالي",
            "createdAt" to "TS"
        )
    }

    private fun eightRightTwoWrong(): List<Map<String, Any>> {
        val ctx =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val bank = com.maat.legal.lessons.LessonRepository.lesson(ctx, "ll-09-parties")!!.bank.take(10)
        return bank.mapIndexed { i, q ->
            val pick = if (i < 8) q.options[q.correctIndex] else q.options.first { it !=q.options[q.correctIndex] }
            mapOf("questionId" to q.id, "type" to "mcq", "question" to q.text, "chosen" to pick)
        }
    }

    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        SubmissionService.onlineOverride = null
    }

    private fun open(): TeacherActivity {
        val a = Robolectric.buildActivity(TeacherActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        return a
    }

    private fun findScroll(v: View): android.widget.ScrollView? {
        if (v is android.widget.ScrollView) return v
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findScroll(v.getChildAt(i))?.let { return it }
        return null
    }

    /**
     * صورة للشاشة. الشاشة بقت Compose وبتمرر نفسها، فبتتقاس بارتفاع معروف بدل ما تتقاس بارتفاع
     * مفتوح، والقص عند آخر الشاشة.
     */
    private fun shot(a: Activity, name: String) {
        val decor = a.window.decorView
        val w = 1080
        val h = 2400
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(android.graphics.Color.WHITE)
        decor.draw(c)
        java.io.FileOutputStream("/tmp/$name.png").use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun listsSubmissionsWithASpokenSummary() {
        val a = open()
        assertEquals(a.getString(R.string.teacher_count, (1).toArabicDigits()), a.statusText)
        val desc = a.rendered["row_$docId"].orEmpty()
        assertTrue(desc, desc.contains("maryam@example.com"))
        assertTrue(desc, desc.contains("غير مُصحّح"))
        shot(a, "teacher_list")
    }

    @Test fun detailShowsExamAndEssayInReadingOrder() {
        val a = open()
        a.openRow(docId)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val exam = a.rendered["detail_exam"].orEmpty()
        assertTrue(exam.contains("٨"))
        assertTrue(exam.contains("١٠"))
        val essay = a.rendered["detail_essay"].orEmpty()
        assertTrue(essay.contains("إجابة الطالبة"))
        val grade = a.rendered["teacher_grade_label"].orEmpty()
        assertTrue(grade.contains("درجة المقال"))
        assertTrue(a.hasSaveAction)
        shot(a, "teacher_detail")
    }

    @Test fun savingWritesOnlyTheNoteAndTheGrade() {
        val a = open()
        a.openRow(docId)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        a.typeNote("٢ إجابة جيدة، راجع المادة")
        a.typeGrade("٨٥")
        a.pressSave()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val doc = fake.docs[docId]!!
        assertEquals("٢ إجابة جيدة، راجع المادة", doc["feedback"])
        assertEquals(85, doc["essayScore"])
        assertEquals(TEST_ADMIN_EMAIL, doc["gradedBy"])
        // the student's own fields are untouched
        assertEquals(10, (doc["answers"] as List<*>).size)
        assertNull(doc["score"])
        assertEquals("إجابة الطالبة في الاختبار المقالي", doc["essay"])
        assertEquals("uid-1", doc["userId"])
        assertEquals(a.getString(R.string.teacher_saved), a.saveStatusText)
    }

    @Test fun aStudentResubmitAfterGradingOpensANewAttemptAndKeepsTheNote() {
        val a = open()
        a.openRow(docId)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        a.typeNote("ملاحظة المعلّم")
        a.typeGrade("٧٠")
        a.pressSave()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        // الطالب بيسلّم تاني بعد التصحيح: المحاولة اللي المعلم صححها مابتتلمسش، ونصها وتعليقها
        // ودرجتها بيفضلوا زي ما هما، والنص الجديد بيروح محاولة جديدة.
        // The student sends again after grading: the graded attempt is untouched, its text, note and
        // score stay as they were, and the new text opens a new attempt.
        fake.upsert(SignedInUser("uid-1", "maryam@example.com"), "ll-09-parties",
            com.maat.legal.lessons.SubmissionPayload.essay("uid-1", "ll-09-parties",
"maryam@example.com", "إجابة محدّ ثة")) { }
        val doc = fake.docs[docId]!!
        assertEquals("ملاحظة المعلّم", doc["feedback"])
        assertEquals(70, doc["essayScore"])
        assertEquals("إجابة الطالبة في الاختبار المقالي", doc["essay"])
        val second = fake.docs[com.maat.legal.lessons.SubmissionPayload.docId("uid-1", "ll-09-parties", 2)]!!
        assertEquals("إجابة محدّ ثة", second["essay"])
        assertNull(second["feedback"])
    }

    @Test fun theAttemptsOfOneStudentAreOneRowOnThePanel() {
        fake.docs[docId] = linkedMapOf(
            "userId" to "uid-1",
            "lessonId" to "ll-09-parties",
            "email" to "maryam@example.com",
            "answers" to eightRightTwoWrong(),
            "essay" to "المحاولة الأولى",
            "feedback" to "ملاحظة على الأولى",
            "essayScore" to 7,
            "gradedAt" to "TS",
            "createdAt" to "TS"
        )
        val second = docId + "_a2"
        fake.docs[second] = linkedMapOf(
            "userId" to "uid-1",
            "lessonId" to "ll-09-parties",
            "email" to "maryam@example.com",
            "answers" to eightRightTwoWrong(),
            "essay" to "المحاولة التانية",
            "createdAt" to "TS2"
        )
        val a = open()

        // صف واحد للطالب والدرس، ومكتوب فيه عدد المحاولات، واللي بيتفتح هو اللي لسه ماتصححتش.
        // One row for the student and the lesson, the attempt count is written on it, and it opens
        // the attempt that is not graded yet.
        val line = a.rendered["row_$second"].orEmpty()
        assertTrue("عدد المحاولات مكتوب", line.contains(a.getString(R.string.teacher_row_attempts, "٢")))
        assertEquals(a.getString(R.string.teacher_count, "١"), a.statusText)
        // المحاولة اللي اتصححت بتفضل مفتوحة من صف تحتها، ومكتوب إنها سابقة.
        // The graded attempt stays reachable from a row under it, labelled as an earlier one.
        val earlier = a.rendered["row_$docId"].orEmpty()
        assertTrue(
            "المحاولة السابقة ليها صف",
            earlier.contains(a.getString(R.string.teacher_row_previous_attempt, "").trim())
        )
        a.openRow(docId)
        assertTrue(
            "والنص اللي المعلم قرأه بيفتح زي ما هو",
            a.rendered["detail_essay"].orEmpty().contains("المحاولة الأولى")
        )
        a.openRow(second)

        a.openRow(second)
        assertTrue(
            "اللي بيتفتح هو النص الجديد",
            a.rendered["detail_essay"].orEmpty().contains("المحاولة التانية")
        )
    }

    @Test fun anOutOfRangeGradeIsRefused() {
        val a = open()
        a.openRow(docId)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        a.typeGrade("150")
        a.pressSave()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals(a.getString(R.string.teacher_grade_invalid), a.saveStatusText)
        assertEquals(null, fake.docs[docId]!!["feedback"])
    }

    @Test fun anUnverifiedEmailIsSaidPlainly() {
        fake.verified = false
        val a = open()
        assertEquals(a.getString(R.string.teacher_need_verified), a.statusText)
        assertFalse(a.rendered.containsKey("row_$docId"))
    }

    @Test fun refreshReallyReloadsTheAccountAndThenShowsTheList() {
        fake.verified = false
        fake.verifiedAfterReload = false
        val a = Robolectric.buildActivity(TeacherActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertFalse(a.rendered.containsKey("row_$docId"))
        a.pressRefresh()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue(a.statusText, a.statusText.startsWith("ما زال حسابك غير مفعّل"))
        val before = fake.reloads
        // The teacher clicks the activation link elsewhere; the next real reload sees it.
        fake.verifiedAfterReload = true
        a.pressRefresh()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals(before + 1, fake.reloads)
        assertTrue(a.statusText, a.statusText.startsWith("تم تفعيل حسابك"))
        assertTrue(a.rendered.containsKey("row_$docId"))
    }
}
