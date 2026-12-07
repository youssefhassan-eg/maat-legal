package com.maat.legal

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.*
import com.maat.legal.ui.AssignmentsActivity
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class AssignmentTest {

    @org.junit.Before fun seedAdminRole() {
        val c =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        c.getSharedPreferences("maat_account", android.content.Context.MODE_PRIVATE).edit()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
    }
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    @After fun tearDown() { SubmissionService.backend = FirebaseSubmissionBackend(); SubmissionService.onlineOverride = null
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit() }
    /**
     * السطر أو الزرار اللي الشاشة رسمته تحت الاسم ده. الشاشة بقت Compose، فبنقرا من اللي رسمته
     * ومن الأزرار اللي عندها بدل ما ندوّر في شجرة الـViews القديمة.
     *
     * The line or button the screen drew under this name. The screen is Compose now, so this reads
     * from what it rendered and from the buttons it holds instead of the old view tree.
     */
    private fun AssignmentsActivity.v(tag: String): View? =
        if (renderedLines.containsKey(tag) || renderedActions.containsKey(tag)) android.view.View(this) else null
    private fun AssignmentsActivity.line(tag: String): String = renderedLines[tag].orEmpty()
    private fun AssignmentsActivity.press(tag: String) { renderedActions[tag]?.onClick?.invoke() }
    private fun AssignmentsActivity.desc(tag: String): String =renderedActions[tag]?.description.orEmpty()
    private fun lessonId() = LessonGate.curriculumLessons(ctx).first { it.available }.lessonId!!

    /**
     * بيستنى لحد ما الشرط يتحقق وبيعمل idle للخيط الرئيسي في كل لفة. الشاشة بتقرا المقالات على
     * الخيط التاني، فالقراءة على طول بتلقط النسخة القديمة.
     *
     * Waits until the condition holds, idling the main looper on every turn. The screen reads its
     * articles on the other thread, so reading straight away catches the old version.
     */
    private fun waitFor(what: String, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < end) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            if (cond()) return
            Thread.sleep(20)
        }
        assertTrue(what, cond())
    }

    @Test fun teacherSeesWhoFinishedAndWhoDidNot() {
        SubmissionService.onlineOverride = true
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        val fb = AdminFake(SignedInUser("adm", TEST_ADMIN_EMAIL)); SubmissionService.backend =fb
        val lid = lessonId()
        fb.assignments += Assignment("a1", "واجب أول", Assignment.KIND_LESSON, lid, emptyList(), System.currentTimeMillis() + 86400000, listOf("u1", "u3"))
        // u1 has an exam submission for this lesson; u3 has none. AdminFake.listSubmissions returns lesson "x", so use a custom list.
        val fb2 = object : AdminFake(SignedInUser("adm", TEST_ADMIN_EMAIL)) {
            override fun listSubmissions(done: (Result<List<SubmissionRow>>) -> Unit) =
                done(Result.success(listOf(SubmissionRow("d", "u1", lid, "a@example.com", null, null, listOf(SubmittedAnswer("q", "q", "a")), null))))
        }
        fb2.assignments += fb.assignments
        SubmissionService.backend = fb2
        val a = Robolectric.buildActivity(AssignmentsActivity::class.java).setup().get()
        waitFor("the teacher's line is on screen") { a.line("assign_line_a1").contains("١ من ٢") }
        val line = a.line("assign_line_a1")
        assertTrue(line, line.contains("١ من ٢"))
        a.press("assign_details_a1")
        val d = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        val msg = d.findViewById<TextView>(android.R.id.message)!!.text.toString()
        assertTrue(msg, msg.contains("أحمد") && msg.contains("سارة"))
        assertTrue(a.desc("assign_details_a1").isNotBlank())
        assertTrue(a.desc("assign_delete_a1").isNotBlank())
    }

    @Test fun studentSeesOnlyTheirOwnAndCanMarkArticlesDone() {
        SubmissionService.onlineOverride = true
        val fb = AdminFake(SignedInUser("u1", "a@example.com")); SubmissionService.backend =fb
        fb.assignments += Assignment("a1", "قراءة", Assignment.KIND_ARTICLES, "", listOf("zz|1"), 1, listOf("u1"))
        fb.assignments += Assignment("a2", "ليس لي", Assignment.KIND_LESSON, lessonId(), emptyList(), 1, listOf("u9"))
        val a = Robolectric.buildActivity(AssignmentsActivity::class.java).setup().get()
        waitFor("the student's own line is on screen") { a.v("assign_line_a1") != null }
        assertNull(a.v("assign_line_a2"))
        assertTrue(a.line("assign_line_a1").contains("متأخر"))
        a.press("assign_done_a1")
        assertTrue("a1|u1" in fb.doneMarks)
        // السطر بيتحدث بعد ما الشاشة ترجع تقرا، فبنستنى السطر مش بنقراه على طول.
        // The line updates after the screen reads again, so we wait for the line, not read it at once.
        waitFor("the line says it is done") { a.line("assign_line_a1").contains("تم الإنجاز") }
        assertNull(a.v("assign_done_a1"))
    }
}
