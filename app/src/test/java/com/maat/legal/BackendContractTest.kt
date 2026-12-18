package com.maat.legal

import com.maat.legal.lessons.Assignment
import com.maat.legal.lessons.Connection
import com.maat.legal.lessons.RemoteSubmission
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionBackend
import com.maat.legal.lessons.SubmissionRow
import com.maat.legal.lessons.TeacherMessage
import com.maat.legal.lessons.TeacherRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * عقد الباك إند: القراءة اللي مش متعملة بترجع فشل واضح بكود، مش نجاح فاضي. النجاح الفاضي كان بيخلي
 * الشاشة تقول «مفيش حاجة» وهي أصلًا مش عارفة تسأل. وميثودات الكتابة مبقاش ليها ديفولت خالص، فأي
 * باك إند لازم يعملها — وده بيتأكد وقت الترجمة مش وقت التشغيل.
 */
class BackendContractTest {

    /** باك إند مبيعملش غير الحاجات الأساسية، عشان سلوك الديفولت يبان. */
    private class BareBackend : SubmissionBackend {
        override fun currentUser(): SignedInUser? = null
        override fun signIn(email: String, password: String, done: (Result<SignedInUser>) -> Unit) = fail(done)
        override fun signUp(email: String, password: String, done: (Result<SignedInUser>) -> Unit) = fail(done)
        override fun signInWithGoogle(idToken: String, done: (Result<SignedInUser>) -> Unit) = fail(done)
        override fun signOut() {}
        override fun upsert(user: SignedInUser, lessonId: String, fields: Map<String, Any>, done: (Result<Unit>) -> Unit) = fail(done)
        override fun fetch(user: SignedInUser, lessonId: String, done: (Result<RemoteSubmission?>) -> Unit) = fail(done)
        override fun isEmailVerified(): Boolean = false
        override fun sendVerification(done: (Result<Unit>) -> Unit) = fail(done)
        override fun reloadUser(done: (Result<SignedInUser>) -> Unit) = fail(done)
        override fun listSubmissions(done: (Result<List<SubmissionRow>>) -> Unit) = fail(done)
        override fun setDisplayName(name: String, done: (Result<Unit>) -> Unit) = fail(done)
        override fun registerUser(user: SignedInUser, done: (Result<Unit>) -> Unit) = fail(done)
        override fun saveProfile(gender: String, birthdate: String, blind: String, done: (Result<Unit>) -> Unit) = fail(done)
        override fun saveStudyPlace(governorate: String, university: String, faculty: String, done: (Result<Unit>) -> Unit) = fail(done)
        override suspend fun requestTeacher(user: SignedInUser): Result<Unit> = notUsed()
        override suspend fun sendMessage(m: TeacherMessage): Result<String> = notUsed()
        override fun publishDirectoryCard(user: SignedInUser, faculty: String, university: String, done: (Result<Unit>) -> Unit) = fail(done)
        override fun publishTeacherCard(user: SignedInUser, faculty: String, done: (Result<Unit>) -> Unit) = fail(done)
        override fun removeDirectoryCard(uid: String, done: (Result<Unit>) -> Unit) = fail(done)
        override fun sendFriendRequest(fromUid: String, toUid: String, done: (Result<Unit>) -> Unit) = fail(done)
        override fun respondToConnection(id: String, accept: Boolean, done: (Result<Unit>) -> Unit) = fail(done)
        override fun setFollowing(followerUid: String, followeeUid: String, following: Boolean, done: (Result<Unit>) -> Unit) = fail(done)
        override suspend fun markMessageRead(id: String): Result<Unit> = notUsed()
        override fun adminDecide(req: TeacherRequest, approve: Boolean, adminEmail: String, lessons: List<String>, done: (Result<Unit>) -> Unit) = fail(done)
        override fun adminTeacherLessons(email: String, done: (Result<List<String>>) -> Unit) = fail(done)
        override fun adminSetTeacherLessons(email: String, lessons: List<String>, done: (Result<Unit>) -> Unit) = fail(done)
        override fun adminSetSuspended(uid: String, suspended: Boolean, done: (Result<Unit>) -> Unit) = fail(done)
        override fun adminDeleteStudent(uid: String, email: String, done: (Result<Unit>) -> Unit) = fail(done)
        override suspend fun adminGenerateCodesFor(targets: List<com.maat.legal.lessons.CodeTarget>, adminEmail: String): Result<List<com.maat.legal.lessons.AccessCode>> = notUsed()
        override suspend fun adminFindByCode(code: String): Result<com.maat.legal.lessons.UserRow> = notUsed()
        override fun watchAdminCodes(): Flow<Result<List<com.maat.legal.lessons.AccessCode>>> = flowOf(notUsed())
        override suspend fun redeemCode(code: String): Result<com.maat.legal.lessons.AccessCode> = notUsed()
        override fun adminBackfillVerified(done: (Result<Int>) -> Unit) = fail(done)
        override suspend fun resolveStudentCode(code: String): Result<String> = notUsed()
        override fun sendPasswordReset(email: String, done: (Result<Unit>) -> Unit) = fail(done)
        override fun createAssignment(a: Assignment, teacherEmail: String, done: (Result<Unit>) -> Unit) = fail(done)
        override fun deleteAssignment(id: String, done: (Result<Unit>) -> Unit) = fail(done)
        override fun markAssignmentDone(a: Assignment, user: SignedInUser, done: (Result<Unit>) -> Unit) = fail(done)
        override fun saveUserSettings(user: SignedInUser, values: Map<String, Any>, done: (Result<Unit>) -> Unit) = fail(done)
        override fun deleteLecture(id: String, done: (Result<Unit>) -> Unit) = fail(done)
        override fun submitErrorReport(fields: Map<String, Any>, done: (Result<Unit>) -> Unit) = fail(done)
        override fun saveGrade(row: SubmissionRow, note: String, essayScore: Int?, teacherEmail: String, done: (Result<Unit>) -> Unit) = fail(done)

        private fun <T> fail(done: (Result<T>) -> Unit) {
            done(Result.failure(UnsupportedOperationException("NOT_USED_HERE")))
        }

        private fun <T> notUsed(): Result<T> = Result.failure(UnsupportedOperationException("NOT_USED_HERE"))
    }

    /** بينادي قراءة مش متعملة ويتأكد إنها رجعت فشل بكود NO_BACKEND، مش نجاح فاضي. */
    private fun <T> saysNoBackend(name: String, call: ((Result<T>) -> Unit) -> Unit) {
        var answer: Result<T>? = null
        call { answer = it }
        val r = answer
        assertNotNull("$name has to answer", r)
        assertTrue("$name has to fail, not return an empty success", r!!.isFailure)
        assertEquals(
            "$name carries the NO_BACKEND code so the screen can say it",
            SubmissionBackend.NO_BACKEND,
            r.exceptionOrNull()?.message
        )
        assertNull("$name has no value on failure", r.getOrNull())
    }

    @Test fun aReadTheBackendDoesNotImplementIsAClearFailure() {
        val b = BareBackend()
        val me = SignedInUser("u", "e")
        saysNoBackend("listLectures") { done -> b.listLectures(done) }
        saysNoBackend("listAssignments") { done -> b.listAssignments(done) }
        saysNoBackend("listMyAssignments") { done -> b.listMyAssignments(me, done) }
        saysNoBackend("listMyDone") { done -> b.listMyDone(me, done) }
        saysNoBackend("listAllDone") { done -> b.listAllDone(done) }
        saysNoBackend("adminListUsers") { done -> b.adminListUsers(done) }
        saysNoBackend("adminListRequests") { done -> b.adminListRequests(done) }
        assertTrue(
            "adminListTeacherEmails carries the NO_BACKEND code so the screen can say it",
            runBlocking { b.adminListTeacherEmails() }.exceptionOrNull()?.message == SubmissionBackend.NO_BACKEND
        )
        saysNoBackend("listDirectory") { done -> b.listDirectory(done) }
        saysNoBackend("listTeachers") { done -> b.listTeachers(done) }
        saysNoBackend("listMySubmissions") { done -> b.listMySubmissions(me, done) }
        saysNoBackend("getUserSettings") { done -> b.getUserSettings(me, done) }
        saysNoBackend("fetchAccount") { done -> b.fetchAccount(me, done) }
    }

    @Test fun aWatchThatIsNotImplementedSaysSoInsteadOfStayingSilent() {
        val b = BareBackend()
        val me = SignedInUser("u", "e")
        var messages: Result<List<TeacherMessage>>? = null
        messages = runBlocking { b.watchMyMessages(me, false).first() }
        assertNotNull("the messages watch has to answer", messages)
        assertTrue("the messages watch reports the failure", messages!!.isFailure)
        assertEquals(SubmissionBackend.NO_BACKEND, messages!!.exceptionOrNull()?.message)

        var connections: Result<List<Connection>>? = null
        b.watchMyConnections("u") { connections = it }
        assertTrue("the connections watch reports the failure", connections!!.isFailure)

        var following: Result<Set<String>>? = null
        b.watchFollowing("u") { following = it }
        assertTrue("the following watch reports the failure", following!!.isFailure)
    }
}
