package com.maat.legal.lessons

import com.google.android.gms.tasks.Task

/**
 * الباك إند اللي التطبيق بيشوفه: كل واجهة ضيقة بتتفوّض لتنفيذها في [FirebaseBackendParts]، فالكود
 * اللي بينادي الباك إند ما اتغيرش ولا سطر. اللي بيحتاج جزء بس يفضل يعتمد على واجهته الضيقة.
 *
 * The backend the app sees: every narrow interface is delegated to its implementation in
 * [FirebaseBackendParts], so no caller changed a line. A caller that needs one area keeps depending
 * on its narrow interface alone.
 *
 * الملف ده مش فيه منطق: أي دالة هنا بتفوّض. اللي بيلاقي نفسه محتاج يضيف شرط لفايرستور، مكانه
 * التنفيذ اللي الواجهة بتاعته بتغطي الحالة دي.
 *
 * This file holds no logic: every function here delegates. Whoever needs to add a Firestore
 * condition belongs in the implementation whose interface covers that case.
 */
class FirebaseSubmissionBackend(
    private val parts: FirebaseBackendParts = FirebaseBackendParts()
) : SubmissionBackend,
    SessionBackend by parts.session,
    ProfileBackend by parts.profile,
    AccessCodeBackend by parts.accessCodes,
    SubmissionStore by parts.submissions,
    LessonsBackend by parts.lessons,
    AssignmentsBackend by parts.assignments,
    MessageBackend by parts.messages,
    DirectoryBackend by parts.directory,
    ConnectionBackend by parts.connections,
    AdminUsersBackend by parts.adminUsers,
    AdminCodesBackend by parts.adminCodes,
    AdminMonitorBackend by parts.adminMonitor {

    /**
     * [BackendBase.noBackend] بتوصل من كل الواجهات الضيقة، فالتفويض بيسيبها بلا مالك. التطبيق كله
     * بيعرض نفس كود الفشل مهما كانت الواجهة، فأي تنفيذ بيأدي الغرض — وبناخد أول واحد.
     *
     * [BackendBase.noBackend] arrives through every narrow interface, so delegation leaves it without
     * an owner. The whole app shows the same failure code whichever interface it came through, so any
     * implementation serves; the first one is taken.
     */
    override fun <T> noBackend(done: (Result<T>) -> Unit) = parts.session.noBackend(done)

    // ---------------------------------------------------------------------------------------------
    // AdminMonitorBackend بيورث SubmissionStore (التسليمات اللي بيلاقيها في المراقبة هي نفسها)،
    // فالتسليمات بتيجي من تنفيذين. الاتنين نفس الكائن، والتفويض تحت بيقول كده صريح.
    // AdminMonitorBackend extends SubmissionStore (the submissions it watches are the same ones), so
    // the submission calls arrive from two implementations. Both are the same object, and the
    // delegation below says so out loud.
    // ---------------------------------------------------------------------------------------------

    override fun upsert(user: SignedInUser, lessonId: String, fields: Map<String, Any>, done: (Result<Unit>) -> Unit) =
        parts.submissions.upsert(user, lessonId, fields, done)

    override fun fetch(user: SignedInUser, lessonId: String, done: (Result<RemoteSubmission?>) -> Unit) =
        parts.submissions.fetch(user, lessonId, done)

    override fun listMySubmissions(user: SignedInUser, done: (Result<List<SubmissionRow>>) -> Unit) =
        parts.submissions.listMySubmissions(user, done)

    override fun listSubmissions(done: (Result<List<SubmissionRow>>) -> Unit) = parts.submissions.listSubmissions(done)

    override fun saveGrade(
        row: SubmissionRow,
        note: String,
        essayScore: Int?,
        teacherEmail: String,
        done: (Result<Unit>) -> Unit
    ) = parts.submissions.saveGrade(row, note, essayScore, teacherEmail, done)

    // ---------------------------------------------------------------------------------------------
    // اللي تحت ده للاختبارات: بيفوّض لنفس الأماكن اللي التطبيق بيستدعيها، مش نسخة تانية من المنطق.
    // What follows is for the tests: it delegates to the same places the app calls, not a second
    // copy of the logic.
    // ---------------------------------------------------------------------------------------------

    internal fun chunkReadFailure(t: Task<*>): Throwable? = parts.lessons.chunkReadFailure(t)

    internal fun deleteLectureFlow(
        readChunks: ((Result<List<String>>) -> Unit) -> Unit,
        deleteChunks: (List<String>, (Result<Unit>) -> Unit) -> Unit,
        deleteDoc: ((Result<Unit>) -> Unit) -> Unit,
        done: (Result<Unit>) -> Unit
    ) = parts.lessons.deleteLectureFlow(readChunks, deleteChunks, deleteDoc, done)

    internal fun cleanCode(code: String): String = CodeFormats.cleanCode(code)

    internal fun newCode(
        university: String = "",
        year: Int = CodeFormats.currentYear(),
        random: java.util.Random = java.security.SecureRandom()
    ): String = CodeFormats.newCode(university, year, random)

    internal fun newGraduateCode(
        university: String = "",
        year: Int = CodeFormats.currentYear(),
        random: java.util.Random = java.security.SecureRandom()
    ): String = CodeFormats.newGraduateCode(university, year, random)

    internal fun newTeacherCode(
        year: Int = CodeFormats.currentYear(),
        random: java.util.Random = java.security.SecureRandom()
    ): String = CodeFormats.newTeacherCode(year, random)

    internal fun digitsFor(university: String, year: Int, random: java.util.Random): String =
        CodeFormats.digitsFor(university, year, random)

    internal fun teacherDigitsFor(year: Int, random: java.util.Random): String =
        CodeFormats.teacherDigitsFor(year, random)

    internal fun currentYear(): Int = CodeFormats.currentYear()

    internal fun codeCandidates(code: String): List<String>? = CodeFormats.codeCandidates(code)

    companion object {
        /** نفس الكود اللي في [BackendBase]، معاد تصديره هنا عشان `SubmissionBackend.NO_BACKEND` يفضل شغال. */
        const val NO_BACKEND = BackendBase.NO_BACKEND
        const val GOOGLE_NO_TOKEN = BackendBase.GOOGLE_NO_TOKEN
    }
}
