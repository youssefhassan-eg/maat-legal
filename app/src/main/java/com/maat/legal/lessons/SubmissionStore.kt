package com.maat.legal.lessons

/**
 * التسليمات: رفع تسليم الطالب، وجلبه، وقوايم التسليمات للمعلم، والتصحيح.
 * Submissions: writing a student's submission, reading it back, the teacher's lists and grading.
 *
 * التنفيذ الافتراضي اللي بيرجع فشل واضح جاي من [BackendBase]، فالواجهة دي بتتنفذ لوحدها.
 * The default that returns a clear failure comes from [BackendBase], so this interface stands alone.
 */
interface SubmissionStore : BackendBase {

    /** Merges [fields] into the student's document; adds createdAt only when the document does not exist yet. */
    fun upsert(user: SignedInUser, lessonId: String, fields: Map<String, Any>, done:(Result<Unit>) -> Unit)

    /** The student's document for the lesson, or null when none. */
    fun fetch(user: SignedInUser, lessonId: String, done: (Result<RemoteSubmission?>) -> Unit)

    /** Every submission. Only a teacher account is allowed to read these by the security rules. */
    /**
     * تسليمات المستخدم نفسه بس، ومعاها ملاحظة المعلم والدرجة — دي مادة صندوق إشعارات الطالب.
     * The user's own submissions, with the teacher's note and the essay grade: the material the
     * student's notifications page shows.
     */
    fun listMySubmissions(user: SignedInUser, done: (Result<List<SubmissionRow>>) -> Unit) = noBackend(done)

    fun listSubmissions(done: (Result<List<SubmissionRow>>) -> Unit)

    /** Writes the teacher note and the essay grade (never an exam score) with merge, so nothing else on the document changes. */
    fun saveGrade(row: SubmissionRow, note: String, essayScore: Int?, teacherEmail: String, done: (Result<Unit>) -> Unit)
}
