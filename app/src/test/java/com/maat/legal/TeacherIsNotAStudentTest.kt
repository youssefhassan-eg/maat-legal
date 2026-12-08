package com.maat.legal

import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.AccountState
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.LessonGate
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.StudentProfile
import com.maat.legal.lessons.SubmissionRow
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.LegalLanguageFragment
import com.maat.legal.ui.LessonActivity
import com.maat.legal.ui.NotificationsActivity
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

/**
 * حساب المدرّس مش طالب: مابيدخلش اختبار خالص، ومابيتسجّلش له تقدّم طالب، ومابيظهرش في لستة الطلاب
 * في لوحة المتابعة، والدروس مفتوحة له للقراءة من غير قفل ولا شريط تقدّم.
 *
 * A teacher's account is not a student: no exam opens for it at all, no student progress is recorded
 * for it, it does not show in the teacher panel's students list, and the lessons stay open for it to
 * read, with no order gate and no progress bar.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class TeacherIsNotAStudentTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val me = SignedInUser("uid-teacher", "teacher@example.com", "المعلم")

    /** طقم فيه تسليمات في الذاكرة، عشان الشاشات اللي بتقرا التسليمات تتفحص. */
    /** A fake with submissions in memory, so the screens that read submissions can be checked. */
    private class TeacherFake(user: SignedInUser?) : FakeBackend(user) {
        /** لما يبقى true، قراءة مستند الحساب بتتعلّق لحد ما التست يبعتها — عشان نتحكم في لحظة وصول الدور. */
        /** When true, the account document read hangs until the test sends it, so the test owns the moment the role arrives. */
        var deferAccount = false
        var pendingAccount: ((Result<AccountState>) -> Unit)? = null
        override fun fetchAccount(user: SignedInUser, done: (Result<AccountState>) -> Unit) {
            if (deferAccount) { pendingAccount = done; return }
            super.fetchAccount(user, done)
        }
        override fun listMySubmissions(user: SignedInUser, done: (Result<List<SubmissionRow>>) -> Unit) {
            val rows = docs.filter { (_, d) -> d["userId"] == user.uid }.map { (id, d) ->
                SubmissionRow(
                    docId = id,
                    userId = d["userId"] as? String ?: "",
                    lessonId = d["lessonId"] as? String ?: "",
                    email = d["email"] as? String ?: "",
                    essay = d["essay"] as? String,
                    note = d["feedback"] as? String,
                    answers = emptyList(),
                    essayScore = (d["essayScore"] as? Number)?.toInt()
                )
            }
            done(Result.success(rows))
        }
    }

    private lateinit var fake: TeacherFake

    @Before fun setUp() {
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
        ctx.getSharedPreferences("maat_lessons", Context.MODE_PRIVATE).edit().clear().commit()
        ctx.getSharedPreferences("maat_exams", Context.MODE_PRIVATE).edit().clear().commit()
        SubmissionService.onlineOverride = true
        fake = TeacherFake(me)
        SubmissionService.backend = fake
        fake.verified = true
        // مستند الحساب اللي بيرجع من السحابة معلم معتمد، زي الكاش: الرئيسية بتعمل Accounts.sync عند
        // الفتح وبتكتب الدور من المستند، فلو المستند قال غير كده الدور بيتمسح من الكاش.
        // The account document that comes back from the cloud is an approved teacher, the same as the
        // cache: the main screen runs Accounts.sync at open and writes the role from the document, so a
        // document that said otherwise would wipe the role out of the cache.
        fake.accountState = AccountState(
            suspended = false, approvedTeacher = true, requestStatus = "approved", verified = true
        )
        // الكاش زي ما بيتكتب وقت تسجيل الدخول: حساب معلم معتمد، ومستنده موثّق.
        // The cache the way sign-in writes it: an approved teacher account, verified document.
        Accounts.store(
            ctx, me,
            AccountState(suspended = false, approvedTeacher = true, requestStatus = "approved", verified = true)
        )
    }

    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        SubmissionService.onlineOverride = null
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
        ctx.getSharedPreferences("maat_lessons", Context.MODE_PRIVATE).edit().clear().commit()
        ctx.getSharedPreferences("maat_exams", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun exam(): LessonActivity = Robolectric.buildActivity(
        LessonActivity::class.java,
        Intent(ctx, LessonActivity::class.java)
            .putExtra(LessonActivity.EXTRA_LESSON_ID, "ll-09-parties")
            .putExtra(LessonActivity.EXTRA_EXAM, true)
    ).setup().get()

    private fun reading(): LessonActivity = Robolectric.buildActivity(
        LessonActivity::class.java,
        Intent(ctx, LessonActivity::class.java).putExtra(LessonActivity.EXTRA_LESSON_ID, "ll-09-parties")
    ).setup().get()

    private fun LessonActivity.has(tag: String) = window.decorView.findViewWithTag<View>(tag) != null
    private fun LessonActivity.allText(): String {
        val sb = StringBuilder()
        fun walk(x: View) {
            if (x is TextView && x.visibility == View.VISIBLE) sb.append(x.text).append('\n').append(x.contentDescription ?: "").append('\n')
            if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i))
        }
        walk(window.decorView); return sb.toString()
    }

    private fun settle(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
    }

    private fun openMenuTab(a: android.app.Activity, label: String) {
        val box = a.findViewById<ViewGroup>(R.id.drawerItems)
        for (i in 0 until box.childCount) {
            val v = box.getChildAt(i)
            if (v.contentDescription?.toString()?.startsWith(label) == true) {
                v.performClick()
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                return
            }
        }
        throw AssertionError("no menu row for $label")
    }

    @Test
    fun aTeacherNeverGetsTheExamAndNothingIsWritten() {
        // الامتحان مابيتبنيش خالص لحساب المدرّس، والشاشة بتقول إن الاختبارات للطلاب، ومفيش أي كتابة.
        // The exam is not built at all for a teacher's account, the screen says the exams are for
        // students, and nothing is written.
        val a = exam()
        assertTrue("السطر ظاهر", a.has("exam_teacher_only"))
        assertTrue(
            "وبيقول إن الاختبارات للطلاب: " + a.allText(),
            a.allText().contains(a.getString(R.string.exam_teacher_only))
        )
        assertFalse("والسؤال مابيتبنيش", a.has("exam_o_0_0"))
        assertFalse("ولا زرار الإنهاء", a.has("exam_finish"))
        assertFalse("ولا خانة المقال", a.has("essay_input"))
        assertFalse("ولا زرار إرسال المقال", a.has("essay_send"))
        assertTrue("ومفيش أي كتابة للسحابة", fake.writes.isEmpty())
    }

    @Test
    fun aTeacherReadsEveryLessonWithoutTheOrderGate() {
        // الدرس التاسع بيتفتح للمدرّس من غير ما يكون عدّى اللي قبله، ومفيش زرار تمارين.
        // The ninth lesson opens for a teacher without passing the ones before it, and there is no
        // exercises tile.
        val a = reading()
        assertFalse("مفيش قفل على المدرّس", a.has("lesson_locked"))
        assertFalse("ومفيش سطر كود", a.has("exam_needs_code"))
        assertFalse("ومفيش زرار تمارين", a.has("open_exercises"))
        assertTrue("وسطره بيقول الاختبارات للطلاب", a.has("exam_teacher_only"))
        assertTrue("والدرس نفسه اتبنى", a.has("sentence_0_0"))
        assertTrue("ومفيش تسليم اتكتب", fake.writes.isEmpty())
    }

    @Test
    fun aTeacherIsNotAGraduateEvenWhenTheDocumentSaysSo() {
        // حساب المدرّس مش خريج حتى لو الجامعة على مستنده «خريج»، ومابيتقفلش عليه درس.
        // A teacher's account is not a graduate even when the document's university says "graduate",
        // and no lesson is locked for it.
        Accounts.store(
            ctx, me,
            AccountState(
                suspended = false, approvedTeacher = true, requestStatus = "approved",
                verified = true, university = com.maat.legal.data.Universities.GRADUATE
            )
        )
        assertFalse("المدرّس مش خريج", StudentProfile.isGraduate(ctx, me.uid, me.email))
        assertNull("ومفيش قفل على دروسه", LessonGate.blocker(ctx, me.uid, "ll-09-parties"))
        val a = reading()
        assertFalse("ومفيش سطر الخريج", a.has("lesson_graduate_none"))
        assertTrue("والدرس اتبنى", a.has("sentence_0_0"))
    }

    @Test
    fun theTeacherPanelDoesNotListTheTeacher() {
        // تسليم المدرّس نفسه (لو فيه قديم) مابيظهرش في لستة الطلاب، وتسليم الطالب بيظهر.
        // The teacher's own submission (if an old one exists) does not show in the students' list, and
        // a student's submission does.
        fake.docs["uid-teacher_ll-09-parties"] = linkedMapOf(
            "userId" to me.uid, "lessonId" to "ll-09-parties", "email" to me.email,
            "answers" to emptyList<Map<String, Any>>(), "createdAt" to "TS"
        )
        fake.docs["uid-1_ll-01-legal-language"] = linkedMapOf(
            "userId" to "uid-1", "lessonId" to "ll-01-legal-language", "email" to "student@example.com",
            "answers" to emptyList<Map<String, Any>>(), "createdAt" to "TS"
        )
        val a = Robolectric.buildActivity(TeacherActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals(
            "تسليم الطالب بس",
            a.getString(R.string.teacher_count, (1).toArabicDigits()),
            a.statusText
        )
        assertTrue(
            "وسطر الطالب موجود",
            a.rendered["row_uid-1_ll-01-legal-language"].orEmpty().contains("student@example.com")
        )
        assertNull("وسطر المدرّس مش موجود", a.rendered["row_uid-teacher_ll-09-parties"])
    }

    @Test
    fun theTeacherHasNoStudentNotices() {
        // صندوق إشعارات الطالب: المدرّس مالوش نتايج، فالصندوق بيفضل فاضي حتى لو فيه تسليم قديم باسمه.
        // The student's notices box: a teacher has no results, so the box stays empty even when an old
        // submission carries their name.
        fake.docs["uid-teacher_ll-01-legal-language"] = linkedMapOf(
            "userId" to me.uid, "lessonId" to "ll-01-legal-language", "email" to me.email,
            "answers" to emptyList<Map<String, Any>>(), "feedback" to "ملاحظة",
            "essayScore" to 100, "createdAt" to "TS"
        )
        val a = Robolectric.buildActivity(NotificationsActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue("الصندوق فاضي للمدرّس", a.uiState.rows.isEmpty())
    }

    @Test
    fun theOpenCurriculumRedrawsWhenTheRoleArrivesFromTheCloud() {
        // الدور لسه مش في الكاش (الدكتور لسه موافق عليه والتطبيق مفتوح): الشاشة بتترسم بشكل طالب، وأول
        // ما السحابة ترد بالدور الشاشة المفتوحة بتترسم تاني من غير ما التاب يتفتح من جديد.
        // The role is not in the cache yet (the doctor has just approved them and the app is open): the
        // screen draws in the student's shape, and as soon as the cloud answers with the role the open
        // screen is drawn again without the tab being opened anew.
        Accounts.store(
            ctx, me,
            AccountState(suspended = false, approvedTeacher = false, requestStatus = null, verified = true)
        )
        fake.deferAccount = true
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(600)
        openMenuTab(act, "اللغة القانونية")
        settle(400)
        val f = act.supportFragmentManager.findFragmentByTag("lessons") as LegalLanguageFragment
        assertNull("لسه طالب قبل ما الدور يوصل", f.renderedTeacherLine)
        val pending = fake.pendingAccount
        assertTrue("قراءة المستند اتعلّقت مستنية رد السحابة", pending != null)
        fake.pendingAccount = null
        fake.deferAccount = false
        pending!!.invoke(Result.success(fake.accountState))
        settle(600)
        assertEquals(
            "والشاشة المفتوحة بقت معلم أول ما الدور وصل",
            act.getString(R.string.exam_teacher_only),
            f.renderedTeacherLine
        )
    }

    @Test
    fun theCurriculumShowsTheTeacherLineInsteadOfAProgressBar() {
        // شاشة المنهج للمدرّس: سطر المدرّس بدل شريط التقدّم، وسطر ملفه بالدور والبريد من غير عدّ دروس،
        // ومفيش درس مقفول.
        // The curriculum for a teacher: the teacher's line instead of the progress bar, their profile
        // line with the role and address and no lesson count, and no locked lesson.
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(1500)
        openMenuTab(act, "اللغة القانونية")
        settle(600)
        val f = act.supportFragmentManager.findFragmentByTag("lessons") as LegalLanguageFragment
        assertEquals(
            "سطر المدرّس بدل الشريط",
            act.getString(R.string.exam_teacher_only),
            f.renderedTeacherLine
        )
        assertTrue("سطر ملفه فيه دوره: " + f.renderedProfile, f.renderedProfile.contains(act.getString(R.string.role_teacher)))
        assertTrue("وفيه بريده: " + f.renderedProfile, f.renderedProfile.contains(me.email))
        assertFalse(
            "ومفيش عدّ دروس ناجحة: " + f.renderedProfile,
            f.renderedProfile.contains(act.getString(R.string.profile_level_beginner))
        )
        val locked = act.getString(R.string.lesson_state_locked)
        assertTrue("ومفيش درس مقفول", f.renderedRows.none { it.text.contains(locked) })
        val open = act.getString(R.string.lesson_state_open)
        assertTrue("والدروس كلها متاحة", f.renderedRows.count { it.text.contains(open) } > 1)
    }
}
