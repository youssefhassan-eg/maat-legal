package com.maat.legal

import com.maat.legal.lessons.AccessCode
import com.maat.legal.lessons.AdminCodesBackend
import com.maat.legal.lessons.CodeTarget
import com.maat.legal.lessons.MessageBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionBackend
import com.maat.legal.lessons.TeacherMessage
import com.maat.legal.lessons.UserRow
import com.maat.legal.lessons.resultOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** رسالة للاختبار. / A message for the test. */
private fun message(id: String, sentAt: Long) = TeacherMessage(
    id = id, threadId = id, fromUid = "u1", fromEmail = "u1@example.com", fromName = "",
    toUid = "u2", toEmail = "u2@example.com", lessonId = "", body = "نص", sentAt = sentAt,
    readAt = null, fromTeacher = false
)

/**
 * شكل الباك إند الجديد: `suspend` و`Flow` بيرجّعوا `Result`. الاختبارات دي بتتأكد إن القراءة اللي
 * محدش عملها بترجع فشل واضح بكوده، وإن الاستماع بيسلّم كل انباعة وبيقف لما اللي بيجمعه يتلغي، وإن
 * اللي بيتقذف جوه الدالة بيرجع `Result` — حتى `Error` — من غير ما يطلع كراش.
 *
 * The backend's new shape: `suspend` and `Flow` returning a `Result`. These tests check that a read
 * nobody implemented comes back as a clear failure with its code, that a watch delivers every
 * emission and stops when its collector is cancelled, and that whatever is thrown inside a function
 * comes back as a `Result` — an `Error` too — never as a crash.
 */
class BackendCoroutinesTest {

    private val me = SignedInUser("u1", "u1@example.com")

    /** واجهة إدارة من غير تنفيذ للقراءة، عشان سلوك الافتراضي يبان. */
    private class NoReads : AdminCodesBackend {
        override suspend fun adminGenerateCodesFor(targets: List<CodeTarget>, adminEmail: String): Result<List<AccessCode>> =
            Result.failure(IllegalStateException("not used here"))
        override suspend fun adminFindByCode(code: String): Result<UserRow> =
            Result.failure(IllegalStateException("not used here"))
        override fun watchAdminCodes(): Flow<Result<List<AccessCode>>> = emptyFlow()
    }

    /** رسايل من غير استماع، عشان افتراضي الاستماع يبان. */
    private class NoMessages : MessageBackend {
        override suspend fun sendMessage(m: TeacherMessage): Result<String> = Result.success("thread-1")
        override suspend fun markMessageRead(id: String): Result<Unit> = Result.success(Unit)
    }

    /** رسايل بتنزل رسالتين وبعدها بتفضل مفتوحة لحد ما اللي بيجمع يتلغي. */
    private class TwoMessages : MessageBackend {
        var stopped = false
        override suspend fun sendMessage(m: TeacherMessage): Result<String> = Result.success("thread-1")
        override suspend fun markMessageRead(id: String): Result<Unit> = Result.success(Unit)
        override fun watchMyMessages(user: SignedInUser, teacherInbox: Boolean): Flow<Result<List<TeacherMessage>>> = flow {
            emit(Result.success(listOf(message("m1", 1L))))
            emit(Result.success(listOf(message("m2", 2L))))
            try {
                awaitCancellation()
            } finally {
                stopped = true
            }
        }
    }

    @Test fun aReadTheBackendDoesNotImplementSaysNoBackend() = runBlocking {
        val answer = NoReads().adminListTeacherEmails()
        assertTrue(answer.isFailure)
        assertEquals(SubmissionBackend.NO_BACKEND, answer.exceptionOrNull()?.message)
    }

    @Test fun aWatchTheBackendDoesNotImplementSaysSoInsteadOfStayingSilent() = runBlocking {
        val answer = NoMessages().watchMyMessages(me, false).first()
        assertTrue(answer.isFailure)
        assertEquals(SubmissionBackend.NO_BACKEND, answer.exceptionOrNull()?.message)
    }

    @Test fun theWatchDeliversEveryEmissionAndStopsWhenTheCollectorIsCancelled() = runBlocking {
        val backend = TwoMessages()
        val seen = ArrayList<String>()
        val job = launch {
            backend.watchMyMessages(me, false).collect { result -> result.getOrNull()?.forEach { seen += it.id } }
        }
        yield()
        assertEquals(listOf("m1", "m2"), seen.toList())
        job.cancelAndJoin()
        assertTrue("the listener is cancelled, not left running", backend.stopped)
    }

    @Test fun aThrowBecomesAFailedResultInsteadOfACrash() = runBlocking {
        val answer = resultOf<Unit> { throw IllegalStateException("boom") }
        assertTrue(answer.isFailure)
        assertEquals("boom", answer.exceptionOrNull()?.message)
    }

    @Test fun anErrorIsAFailedResultTooSoTheAppDoesNotFallOver() = runBlocking {
        val answer = resultOf<Unit> { throw StackOverflowError("no room left") }
        assertTrue(answer.isFailure)
        assertTrue(answer.exceptionOrNull() is StackOverflowError)
    }

    @Test fun aCancellationIsNotTurnedIntoAFailure() = runBlocking {
        var cancelled: Throwable? = null
        try {
            resultOf<Unit> { throw CancellationException("stop") }
        } catch (c: CancellationException) {
            cancelled = c
        }
        assertNotNull(cancelled)
        assertTrue("cancellation goes back up as it is", cancelled is CancellationException)
    }
}
