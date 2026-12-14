package com.maat.legal

import android.os.Looper
import com.maat.legal.lessons.AccessCode
import com.maat.legal.lessons.AccessCodeBackend
import com.maat.legal.lessons.AdminCodesBackend
import com.maat.legal.lessons.BackendBridge
import com.maat.legal.lessons.CodeTarget
import com.maat.legal.lessons.MessageBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionBackend
import com.maat.legal.lessons.TeacherMessage
import com.maat.legal.lessons.UserRow
import com.maat.legal.lessons.resultOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** رسالة للاختبار. / A message for the test. */
private fun message(id: String, sentAt: Long) = TeacherMessage(
    id = id, threadId = id, fromUid = "u1", fromEmail = "u1@example.com", fromName = "",
    toUid = "u2", toEmail = "u2@example.com", lessonId = "", body = "نص", sentAt = sentAt,
    readAt = null, fromTeacher = false
)

/**
 * الجسور بين شكلين الباك إند: الشكل الجديد (دوال `suspend` و`Flow` بترجّع `Result`) والشكل القديم
 * اللي بياخد `done` واللي الشاشات لسه بتنادي بيه. الاختبارات دي بتتأكد إن الاتجاهين بينقلوا النتيجة
 * زي ما هي — نجاح وفشل بكوده — وإن الاستماع بيقف في الاتجاهين، وإن التنفيذ اللي لسه بالشكل القديم
 * بيفضل بيجاوب الشكل الجديد.
 *
 * The bridges between the backend's two shapes: the new one (`suspend` and `Flow` calls returning a
 * `Result`) and the old one that takes `done`, which the screens still call. These tests check that
 * both directions carry the answer exactly as it is — a success and a failure with its code — that a
 * watch stops in both directions, and that an implementation still on the old shape keeps answering
 * the new one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackendCoroutinesTest {

    private val me = SignedInUser("u1", "u1@example.com")

    /** بينفّذ اللي اتجدول على المين ثريد، وهو الخيط اللي الجسر بيشتغل عليه زي فايربيس. */
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    /** تنفيذ لسه بالشكل القديم بس: الشكل الجديد بيوصله من الافتراضي. */
    private class OldShapeCodes : AccessCodeBackend {
        var asked = ""
        override fun redeemCode(code: String, done: (Result<AccessCode>) -> Unit) {
            asked = code
            done(Result.success(AccessCode(code, AccessCode.TYPE_STUDENT)))
        }
        override fun resolveStudentCode(code: String, done: (Result<String>) -> Unit) =
            done(Result.failure(IllegalStateException(AccessCode.NOT_FOUND)))
        override fun requestTeacher(user: SignedInUser, done: (Result<Unit>) -> Unit) = done(Result.success(Unit))
    }

    /** تنفيذ بقى بالشكل الجديد، والجسر القديم هو اللي بيسلّم النتيجة للشاشة. */
    private class NewShapeCodes(private val answer: Result<AccessCode>) : AccessCodeBackend {
        override suspend fun redeemCode(code: String): Result<AccessCode> = answer
        override fun redeemCode(code: String, done: (Result<AccessCode>) -> Unit) =
            BackendBridge.call(done) { redeemCode(code) }
        override fun resolveStudentCode(code: String, done: (Result<String>) -> Unit) = done(Result.success(""))
        override fun requestTeacher(user: SignedInUser, done: (Result<Unit>) -> Unit) = done(Result.success(Unit))
    }

    /** واجهة إدارة من غير تنفيذ للقراءة، عشان سلوك الافتراضي يبان. */
    private class NoReads : AdminCodesBackend {
        override fun adminGenerateCodesFor(targets: List<CodeTarget>, adminEmail: String, done: (Result<List<AccessCode>>) -> Unit) =
            done(Result.failure(IllegalStateException("not used here")))
        override fun adminFindByCode(code: String, done: (Result<UserRow>) -> Unit) =
            done(Result.failure(IllegalStateException("not used here")))
        override fun watchAdminCodes(onData: (Result<List<AccessCode>>) -> Unit): () -> Unit {
            onData(Result.failure(IllegalStateException("not used here")))
            return { }
        }
    }

    /** رسايل لسه بالشكل القديم بس، ومعاها رسايل جاهزة. */
    private class OldShapeMessages(private val messages: List<TeacherMessage>) : MessageBackend {
        var stopped = false
        override fun sendMessage(m: TeacherMessage, done: (Result<String>) -> Unit) = done(Result.success("thread-1"))
        override fun markMessageRead(id: String, done: (Result<Unit>) -> Unit) = done(Result.success(Unit))
        override fun watchMyMessages(
            user: SignedInUser,
            teacherInbox: Boolean,
            onData: (Result<List<TeacherMessage>>) -> Unit
        ): () -> Unit {
            onData(Result.success(messages))
            return { stopped = true }
        }
    }

    /** رسايل من غير استماع، عشان افتراضي الاستماع يبان. */
    private class NoMessages : MessageBackend {
        override fun sendMessage(m: TeacherMessage, done: (Result<String>) -> Unit) = done(Result.success("thread-1"))
        override fun markMessageRead(id: String, done: (Result<Unit>) -> Unit) = done(Result.success(Unit))
    }

    /** رسايل بالشكل الجديد: بتنزل رسالتين وبعدها بتفضل مفتوحة لحد ما الشاشة تقفل الاستماع. */
    private class NewShapeMessages : MessageBackend {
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
        override fun sendMessage(m: TeacherMessage, done: (Result<String>) -> Unit) =
            BackendBridge.call(done) { sendMessage(m) }
        override fun markMessageRead(id: String, done: (Result<Unit>) -> Unit) =
            BackendBridge.call(done) { markMessageRead(id) }
        override fun watchMyMessages(
            user: SignedInUser,
            teacherInbox: Boolean,
            onData: (Result<List<TeacherMessage>>) -> Unit
        ): () -> Unit = BackendBridge.watch(onData, watchMyMessages(user, teacherInbox))
    }

    @Test fun theNewSuspendCallReachesAnImplementationThatStillAnswersTheOldWay() = runBlocking {
        val backend = OldShapeCodes()
        val answer = backend.redeemCode("10000000000001")
        assertEquals("10000000000001", answer.getOrNull()?.code)
        assertEquals("10000000000001", backend.asked)
    }

    @Test fun aSuspendAnswerArrivesOnTheOldCallback() {
        val backend = NewShapeCodes(Result.success(AccessCode("10000000000001", AccessCode.TYPE_STUDENT)))
        var answer: Result<AccessCode>? = null
        backend.redeemCode("10000000000001") { answer = it }
        idle()
        assertEquals("10000000000001", answer?.getOrNull()?.code)
    }

    @Test fun aFailureKeepsItsCodeOnTheOldCallback() {
        val backend = NewShapeCodes(Result.failure(IllegalStateException(AccessCode.USED)))
        var answer: Result<AccessCode>? = null
        backend.redeemCode("10000000000001") { answer = it }
        idle()
        assertEquals(AccessCode.USED, answer?.exceptionOrNull()?.message)
    }

    @Test fun aWriteAnswersThroughTheOldCallback() {
        var answer: Result<String>? = null
        NewShapeMessages().sendMessage(message("m1", 1L)) { answer = it }
        idle()
        assertEquals("thread-1", answer?.getOrNull())
    }

    @Test fun aReadTheBackendDoesNotImplementSaysNoBackendInBothShapes() = runBlocking {
        var old: Result<Set<String>>? = null
        NoReads().adminListTeacherEmails { old = it }
        assertEquals(SubmissionBackend.NO_BACKEND, old?.exceptionOrNull()?.message)
        val fresh = NoReads().adminListTeacherEmails()
        assertTrue(fresh.isFailure)
        assertEquals(SubmissionBackend.NO_BACKEND, fresh.exceptionOrNull()?.message)
    }

    @Test fun aWatchTheBackendDoesNotImplementSaysSoInsteadOfStayingSilent() = runBlocking {
        var old: Result<List<TeacherMessage>>? = null
        NoMessages().watchMyMessages(me, false) { old = it }
        assertEquals(SubmissionBackend.NO_BACKEND, old?.exceptionOrNull()?.message)
        val fresh = NoMessages().watchMyMessages(me, false).first()
        assertTrue(fresh.isFailure)
        assertEquals(SubmissionBackend.NO_BACKEND, fresh.exceptionOrNull()?.message)
    }

    @Test fun theFlowReachesAnImplementationThatStillAnswersTheOldWay() = runBlocking {
        val backend = OldShapeMessages(listOf(message("m1", 1L)))
        val answer = backend.watchMyMessages(me, false).first()
        assertEquals(listOf("m1"), answer.getOrNull()?.map { it.id })
        assertTrue("the listener is detached when the collector stops", backend.stopped)
    }

    @Test fun theWatchBridgeDeliversEveryEmissionAndStopsWhenAsked() {
        val backend = NewShapeMessages()
        val seen = ArrayList<String>()
        val stop = backend.watchMyMessages(me, false) { result -> result.getOrNull()?.forEach { seen += it.id } }
        idle()
        assertEquals(listOf("m1", "m2"), seen.toList())
        stop()
        idle()
        assertTrue("the listener is cancelled, not left running", backend.stopped)
        assertEquals(2, seen.size)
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
