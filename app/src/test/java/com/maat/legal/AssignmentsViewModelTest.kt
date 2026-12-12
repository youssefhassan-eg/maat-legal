package com.maat.legal

import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionRow
import com.maat.legal.lessons.UserRow
import com.maat.legal.ui.AssignPart
import com.maat.legal.ui.AssignmentsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * قراءة التكليفات: المدرّس بيقرا أربع حاجات والطالب اتنين، وكل جزء فشل بيوصل باسمه هو مش باسم عام.
 *
 * The assignments read: a teacher reads four things and a student two, and every failed part arrives
 * under its own name rather than a general one.
 */
class AssignmentsViewModelTest {

    private val me = SignedInUser("t1", "teacher@example.com", "د. مريم")

    private class AssignFake(user: SignedInUser?) : FakeBackend(user) {
        var usersResult: Result<List<UserRow>> = Result.success(emptyList())
        var doneResult: Result<Set<String>> = Result.success(emptySet())
        override fun listAssignments(done: (Result<List<com.maat.legal.lessons.Assignment>>) -> Unit) =
            done(Result.success(emptyList()))
        override fun listAllDone(done: (Result<Set<String>>) -> Unit) = done(doneResult)
        override fun adminListUsers(done: (Result<List<UserRow>>) -> Unit) = done(usersResult)
        override fun listSubmissions(done: (Result<List<SubmissionRow>>) -> Unit) = done(Result.success(emptyList()))
        override fun listMyAssignments(
            user: SignedInUser,
            done: (Result<List<com.maat.legal.lessons.Assignment>>) -> Unit
        ) = done(Result.success(emptyList()))
        override fun listMyDone(user: SignedInUser, done: (Result<Set<String>>) -> Unit) = done(doneResult)
    }

    @Test fun aTeachersReadLandsWithNoFailures() {
        val vm = AssignmentsViewModel(AssignFake(me))

        vm.loadTeacher()

        val state = vm.state.value
        assertFalse(state.loading)
        assertTrue(state.failedParts.isEmpty())
        assertNull(state.failureCode)
    }

    @Test fun aFailedUsersReadIsNamedAsTheUsersPart() {
        val fake = AssignFake(me)
        fake.usersResult = Result.failure(IllegalStateException("PERMISSION_DENIED"))
        val vm = AssignmentsViewModel(fake)

        vm.loadTeacher()

        assertEquals(listOf(AssignPart.USERS), vm.state.value.failedParts)
        assertEquals("PERMISSION_DENIED", vm.state.value.failureCode)
    }

    @Test fun aStudentsFailedDoneReadIsNamedAsTheDonePart() {
        val fake = AssignFake(me)
        fake.doneResult = Result.failure(IllegalStateException("NETWORK"))
        val vm = AssignmentsViewModel(fake)

        vm.loadStudent(me)

        assertEquals(listOf(AssignPart.DONE), vm.state.value.failedParts)
    }
}
