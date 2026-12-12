package com.maat.legal

import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionRow
import com.maat.legal.lessons.UserRow
import com.maat.legal.ui.StudentFileViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * قراءة ملف الطالب: الثلاث قراءات بترجع في الحالة، وفشل التسليمات هو اللي بيوقف الملف، ولفّ الشاشة
 * على نفس الطالب مش بيعيد القراءة.
 *
 * Reading the student's file: the three reads land in the state, a failed submissions read is what
 * stops the file, and reopening the same student does not read again.
 */
class StudentFileViewModelTest {

    private val me = SignedInUser("t1", "teacher@example.com", "د. مريم")

    private class FileFake(user: SignedInUser?) : FakeBackend(user) {
        var subsResult: Result<List<SubmissionRow>> = Result.success(emptyList())
        var doneResult: Result<Set<String>> = Result.success(emptySet())
        var reads = 0
        override fun listSubmissions(done: (Result<List<SubmissionRow>>) -> Unit) {
            reads++
            done(subsResult)
        }
        override fun listAllDone(done: (Result<Set<String>>) -> Unit) = done(doneResult)
        override fun adminListUsers(done: (Result<List<UserRow>>) -> Unit) = done(Result.success(emptyList()))
    }

    private fun row(id: String) = SubmissionRow(
        docId = id,
        userId = "s1",
        lessonId = "l-$id",
        email = "student@example.com",
        essay = null,
        note = null,
        answers = emptyList(),
        essayScore = null,
        createdAtMillis = 1_000L
    )

    @Test fun theThreeReadsLandInTheState() {
        val fake = FileFake(me)
        fake.subsResult = Result.success(listOf(row("a"), row("b")))
        fake.doneResult = Result.success(setOf("x"))
        val vm = StudentFileViewModel(fake)

        vm.load("s1")

        val state = vm.state.value
        assertFalse(state.loading)
        assertNull(state.failure)
        assertEquals(listOf("a", "b"), state.submissions.map { it.docId })
        assertEquals(setOf("x"), state.done)
    }

    @Test fun aFailedSubmissionsReadStopsTheFileWithItsCode() {
        val fake = FileFake(me)
        fake.subsResult = Result.failure(IllegalStateException("PERMISSION_DENIED"))
        val vm = StudentFileViewModel(fake)

        vm.load("s1")

        assertEquals("PERMISSION_DENIED", vm.state.value.failure)
        assertTrue(vm.state.value.submissions.isEmpty())
    }

    @Test fun theSameStudentIsReadOnce() {
        val fake = FileFake(me)
        val vm = StudentFileViewModel(fake)

        vm.load("s1")
        vm.load("s1")

        assertEquals(1, fake.reads)
    }
}
