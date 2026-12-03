package com.maat.legal

import android.content.Intent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.*
import com.maat.legal.ui.LessonActivity
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class FakeBackend(var user: SignedInUser? = null) : SubmissionBackend {
    val docs = HashMap<String, MutableMap<String, Any>>()
    val writes = ArrayList<Map<String, Any>>()
    var failWrites = false
    override fun currentUser() = user
    override fun signIn(email: String, password: String, done: (Result<SignedInUser>) -> Unit) { user = SignedInUser("u-" + email, email); done(Result.success(user!!)) }
    override fun signUp(email: String, password: String, done: (Result<SignedInUser>) -> Unit) = signIn(email, password, done)
    override fun signOut() { user = null }
    override fun upsert(user: SignedInUser, lessonId: String, fields: Map<String, Any>, done: (Result<Unit>) -> Unit) {
        if (failWrites) return done(Result.failure(RuntimeException("x")))
        writes.add(fields)
        val d = docs.getOrPut(SubmissionPayload.docId(user.uid, lessonId)) { linkedMapOf<String, Any>("createdAt" to "TS") }
        d.putAll(fields); done(Result.success(Unit))
    }
    override fun fetch(user: SignedInUser, lessonId: String, done: (Result<RemoteSubmission?>) -> Unit) {
        val d = docs[SubmissionPayload.docId(user.uid, lessonId)]
        done(Result.success(d?.let { RemoteSubmission(it["essay"] as? String, it["feedback"] as? String) }))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class LessonTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private lateinit var fake: FakeBackend
    private val me = SignedInUser("uid-1", "s@x.com")

    @Before fun setUp() {
        SubmissionService.onlineOverride = false
        fake = FakeBackend()
        SubmissionService.backend = fake
        ctx.getSharedPreferences("maat_lessons", 0).edit().clear().apply()
        ctx.getSharedPreferences("maat_exams", 0).edit().clear().apply()
    }

    private fun open(): LessonActivity =
        Robolectric.buildActivity(LessonActivity::class.java, Intent(ctx, LessonActivity::class.java).putExtra(LessonActivity.EXTRA_LESSON_ID, "ll-09-parties")).setup().get()

    private fun <T : View> LessonActivity.v(tag: String): T = window.decorView.findViewWithTag<T>(tag)
    private fun LessonActivity.has(tag: String) = window.decorView.findViewWithTag<View>(tag) != null
    private fun LessonActivity.allText(): String {
        val sb = StringBuilder()
        fun walk(x: View) { if (x is TextView && x.visibility == View.VISIBLE) sb.append(x.text).append('\n').append(x.contentDescription ?: "").append('\n'); if (x is android.view.ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i)) }
        walk(window.decorView); return sb.toString()
    }
    private fun bank40(): List<BankQuestion> = (0 until 40).map { i ->
        if (i % 2 == 0) BankQuestion("m$i", false, "q$i", listOf("a$i", "b$i", "c$i", "d$i"), i % 4, "e$i")
        else BankQuestion("t$i", true, "q$i", listOf("صح", "خطأ"), i % 2, "e$i")
    }

    // ---------- content

    @Test fun curriculumHasTwelveLessonsAndOnlyLessonNineIsOpen() {
        val all = LessonRepository.curriculum(ctx).flatMap { it.lessons }
        assertEquals(12, all.size)
        assertEquals(listOf("ll-09-parties"), all.mapNotNull { it.lessonId })
    }

    @Test fun lessonContentMatchesTheSource() {
        val l = LessonRepository.lesson(ctx, "ll-09-parties")!!
        assertEquals("الدرس التاسع: أطراف الدعوى، من يخاصم من؟", l.title)
        assertEquals(5, l.sections.size); assertEquals(5, l.essay.rubric.size)
        assertEquals(40, l.bank.size)
        assertEquals(40, l.bank.map { it.id }.toSet().size)
        assertEquals(25, l.bank.count { !it.isTrueFalse }); assertEquals(15, l.bank.count { it.isTrueFalse })
        assertTrue(l.bank.filter { !it.isTrueFalse }.all { it.options.size == 4 })
        assertTrue(l.bank.all { it.explanation.isNotBlank() && it.correctIndex in it.options.indices })
    }

    @Test fun realBankGivesEachStudentTheirOwnTenQuestions() {
        val bank = LessonRepository.lesson(ctx, "ll-09-parties")!!.bank
        val e1 = ExamBuilder.build(bank, "student-one", "ll-09-parties")
        val e2 = ExamBuilder.build(bank, "student-two", "ll-09-parties")
        assertEquals(10, e1.size); assertEquals(10, e2.size)
        assertEquals(e1, ExamBuilder.build(bank, "student-one", "ll-09-parties"))
        assertNotEquals(e1.map { it.q.id }, e2.map { it.q.id })
        val overlap = e1.map { it.q.id }.toSet().intersect(e2.map { it.q.id }.toSet()).size
        assertTrue("overlap $overlap", overlap < 10)
    }

    // ---------- exam drawing

    @Test fun examDrawsTheConstantFromTheBankDeterministically() {
        val b = bank40()
        val a1 = ExamBuilder.build(b, "uidA", "L"); val a2 = ExamBuilder.build(b, "uidA", "L")
        assertEquals(ExamBuilder.EXAM_SIZE, a1.size)
        assertEquals(a1, a2)
        assertEquals(a1.size, a1.map { it.q.id }.toSet().size)
        assertEquals(5, ExamBuilder.build(b, "uidA", "L", 5).size)
        assertEquals(8, ExamBuilder.build(b.take(8), "uidA", "L").size)
        val others = (1..8).map { ExamBuilder.build(b, "uid$it", "L") }
        assertTrue(others.all { it != a1 })
        assertTrue(others.map { o -> o.map { it.q.id } }.toSet().size > 6)
        assertNotEquals(ExamBuilder.build(b, "uidA", "L2"), a1)
        for (e in a1) {
            assertEquals(e.q.options.indices.toSet(), e.order.toSet())
            if (e.q.isTrueFalse) assertEquals(listOf(0, 1), e.order)
        }
        assertTrue(a1.any { !it.q.isTrueFalse && it.order != it.q.options.indices.toList() })
    }

    @Test fun payloads() {
        val recs = listOf(AnswerRecord("m0", "mcq", "q", "a", "b", false), AnswerRecord("t1", "true_false", "q", "صح", "صح", true))
        val ex = SubmissionPayload.exam("uid", "L", "a@b.c", recs)
        assertEquals(setOf("userId", "lessonId", "email", "answers", "score", "total"), ex.keys)
        assertEquals(1, ex["score"]); assertEquals(2, ex["total"]); assertEquals("uid", ex["userId"])
        assertEquals(setOf("questionId", "type", "question", "chosen", "correctAnswer", "correct"), (ex["answers"] as List<*>)[0].let { (it as Map<*, *>).keys })
        assertEquals(setOf("userId", "lessonId", "email", "essay"), SubmissionPayload.essay("uid", "L", "a@b.c", "t").keys)
        assertEquals("uid_L", SubmissionPayload.docId("uid", "L"))
    }

    // ---------- gate

    @Test fun lessonNeedsSignIn() {
        val a = open()
        assertTrue(a.has("gate_heading"))
        assertFalse(a.has("lesson_title")); assertFalse(a.has("exam_q_0")); assertFalse(a.has("essay_input"))
        SubmissionService.onlineOverride = true
        a.v<Button>("gate_button").performClick()
        val d = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        d.findViewById<EditText>(android.R.id.content)
        val root = d.window!!.decorView
        root.findViewWithTag<EditText>("auth_email").setText("t@x.com")
        root.findViewWithTag<EditText>("auth_password").setText("secret1")
        d.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue(a.has("lesson_title")); assertFalse(a.has("gate_heading")); assertTrue(a.has("exam_q_0"))
    }

    @Test fun signOutReturnsToTheGate() {
        fake.user = me
        val a = open()
        assertTrue(a.has("exam_q_0"))
        a.v<Button>("account_button").performClick()
        assertTrue(a.has("gate_heading")); assertFalse(a.has("exam_q_0"))
    }

    // ---------- exam behaviour

    private fun answerAll(a: LessonActivity, n: Int = ExamBuilder.EXAM_SIZE) { for (i in 0 until n) a.v<Button>("exam_o_${i}_0").performClick() }

    @Test fun answerLocksOnFirstTapAndRevealsNothing() {
        fake.user = me
        val a = open()
        val n = ExamBuilder.build(LessonRepository.lesson(ctx, "ll-09-parties")!!.bank, me.uid, "ll-09-parties").size
        a.v<Button>("exam_o_0_0").performClick()
        val opts = (0 until 4).mapNotNull { a.window.decorView.findViewWithTag<Button>("exam_o_0_$it") }
        assertTrue(opts.all { !it.isEnabled })
        assertTrue(opts[0].isSelected); assertTrue(opts.drop(1).none { it.isSelected })
        assertTrue(opts[0].contentDescription.toString().contains("مقفلة"))
        val st = a.v<TextView>("exam_status")
        assertTrue(st.text.contains("قفل") && st.text.contains("لا يمكن تغييرها"))
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, st.accessibilityLiveRegion)
        // a second tap on another option changes nothing
        val store = ExamStore(ctx, me.uid, "ll-09-parties")
        val first = store.answers().toMap()
        (opts.getOrNull(1) ?: opts[0]).performClick()
        assertEquals(first, store.answers())
        val t = a.allText()
        assertFalse(t.contains("إجابة صحيحة")); assertFalse(t.contains("إجابة خاطئة")); assertFalse(t.contains("الإجابة الصحيحة")); assertFalse(t.contains("الشرح:"))
        assertTrue(n >= 1)
    }

    @Test fun lockSurvivesLeavingTheScreen() {
        fake.user = me
        val a = open()
        a.v<Button>("exam_o_0_1").performClick()
        val b = open()
        assertFalse(b.v<Button>("exam_o_0_1").isEnabled)
        assertTrue(b.v<Button>("exam_o_0_1").isSelected)
        assertFalse(b.v<Button>("exam_o_0_0").isEnabled)
        assertTrue(b.v<TextView>("exam_status").text.contains("أجبت عن"))
    }

    @Test fun cannotFinishUntilEveryQuestionIsAnswered() {
        fake.user = me
        val a = open()
        a.v<Button>("exam_o_0_0").performClick()
        a.v<Button>("exam_finish").performClick()
        assertTrue(a.v<TextView>("exam_status").text.contains("لم تنته"))
        assertFalse(a.has("summary_heading"))
    }

    @Test fun resultAppearsOnlyAfterTheLastQuestionAndIsWritten() {
        SubmissionService.onlineOverride = true
        fake.user = me
        val a = open()
        answerAll(a)
        assertTrue(a.v<TextView>("exam_status").text.contains("اضغط إنهاء"))
        assertFalse(a.allText().contains("الإجابة الصحيحة"))
        a.v<Button>("exam_finish").performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val bank = LessonRepository.lesson(ctx, "ll-09-parties")!!.bank
        val exam = ExamBuilder.build(bank, me.uid, "ll-09-parties")
        val expected = exam.count { it.q.correctIndex == it.order[0] }
        assertEquals("درجتك: ${com.maat.legal.util.toArabicDigitsOf(expected)} من ${com.maat.legal.util.toArabicDigitsOf(exam.size)}", a.v<TextView>("summary_score").text.toString())
        for (i in exam.indices) for (t in listOf("sum_h_$i", "sum_q_$i", "sum_a_$i", "sum_c_$i", "sum_e_$i")) assertTrue(t, a.v<View>(t).isFocusable)
        assertTrue(androidx.core.view.ViewCompat.isAccessibilityHeading(a.v<View>("sum_h_0")))
        assertTrue(androidx.core.view.ViewCompat.isAccessibilityHeading(a.v<View>("summary_heading")))
        assertTrue(a.allText().contains("الإجابة الصحيحة"))
        assertFalse(a.has("exam_o_0_0"))
        // one document, userId is the uid, createdAt added once
        assertEquals(1, fake.docs.size)
        val doc = fake.docs[SubmissionPayload.docId(me.uid, "ll-09-parties")]!!
        assertEquals(setOf("userId", "lessonId", "email", "answers", "score", "total", "createdAt"), doc.keys)
        assertEquals(me.uid, doc["userId"]); assertEquals(expected, doc["score"]); assertEquals(exam.size, doc["total"])
        assertEquals(a.getString(R.string.exam_sync_done), a.v<TextView>("exam_sync").text.toString())
    }

    @Test fun offlineFinishKeepsResultAndSendsLater() {
        fake.user = me
        val a = open()
        answerAll(a)
        a.v<Button>("exam_finish").performClick()
        assertTrue(fake.docs.isEmpty())
        assertEquals(a.getString(R.string.exam_sync_offline), a.v<TextView>("exam_sync").text.toString())
        assertTrue(a.has("summary_score"))
        SubmissionService.onlineOverride = true
        val b = open()
        a.v<Button>("exam_resend").performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals(1, fake.docs.size)
        assertTrue(b.has("summary_score"))
    }

    @Test fun failedWriteSaysSoAndKeepsResult() {
        SubmissionService.onlineOverride = true
        fake.user = me; fake.failWrites = true
        val a = open()
        answerAll(a); a.v<Button>("exam_finish").performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val failedText = a.v<TextView>("exam_sync").text.toString()
        assertTrue(failedText.startsWith(a.getString(R.string.exam_sync_failed)))
        assertTrue(failedText, failedText.contains("(x)"))
        assertTrue(a.has("summary_score"))
    }

    // ---------- essay and feedback

    @Test fun everyExerciseElementIsFocusableAndTouchTargetsAre56dp() {
        fake.user = me
        val a = open()
        for (t in listOf("exam_q_0", "exam_rules", "essay_prompt", "section_0", "lesson_title")) assertTrue(t, a.v<View>(t).isFocusable)
        assertTrue(a.v<Button>("exam_o_0_0").minHeight >= (56 * a.resources.displayMetrics.density).toInt())
        assertTrue(androidx.core.view.ViewCompat.isAccessibilityHeading(a.v<View>("section_0")))
    }

    @Test fun essayModelAnswerNeedsAnAnswerFirst() {
        fake.user = me
        val a = open()
        a.v<Button>("essay_show_model").performClick()
        assertEquals(View.GONE, a.v<View>("model_box").visibility)
        a.v<EditText>("essay_input").setText("إجابتي")
        a.v<Button>("essay_show_model").performClick()
        assertEquals(View.VISIBLE, a.v<View>("model_box").visibility)
        assertEquals(5, (0 until 5).count { a.has("rubric_$it") })
    }

    @Test fun essayGoesIntoTheSameDocument() {
        fake.user = me
        val a = open()
        a.v<EditText>("essay_input").setText("إجابتي")
        a.v<Button>("essay_send").performClick()
        assertEquals(a.getString(R.string.send_need_network), a.v<TextView>("send_status").text.toString())
        assertTrue(fake.docs.isEmpty())
        SubmissionService.onlineOverride = true
        a.v<Button>("essay_send").performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals(1, fake.docs.size)
        assertEquals("إجابتي", fake.docs.values.first()["essay"])
        assertEquals(me.uid, fake.docs.values.first()["userId"])
        assertEquals(a.getString(R.string.send_done), a.v<TextView>("send_status").text.toString())
    }

    @Test fun teacherNoteShowsNextToTheAnswer() {
        SubmissionService.onlineOverride = true
        fake.user = me
        fake.docs[SubmissionPayload.docId(me.uid, "ll-09-parties")] = linkedMapOf("essay" to "نص الطالب", "feedback" to "أحسنت")
        val a = open()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals(View.VISIBLE, a.v<View>("feedback_box").visibility)
        assertTrue(a.v<TextView>("feedback_essay").text.contains("نص الطالب"))
        assertTrue(a.v<TextView>("feedback_note").text.contains("أحسنت"))
    }

    @Test fun draftIsKeptOnTheDevice() {
        fake.user = me
        val a = open()
        a.v<EditText>("essay_input").setText("مسودتي")
        a.v<Button>("essay_show_model").performClick()
        assertEquals("مسودتي", open().v<EditText>("essay_input").text.toString())
    }
}
