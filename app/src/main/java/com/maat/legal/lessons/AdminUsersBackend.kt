package com.maat.legal.lessons

/**
 * الإدارة: المستخدمين، وقرار طلب المعلم، والإيقاف، والحذف، والتوثيق، والجامعة.
 * Administration: users, the teacher-request decision, suspension, deletion, verification and university.
 *
 * التنفيذ الافتراضي اللي بيرجع فشل واضح جاي من [BackendBase]، فالواجهة دي بتتنفذ لوحدها.
 * The default that returns a clear failure comes from [BackendBase], so this interface stands alone.
 */
interface AdminUsersBackend : BackendBase {

    /** Admin only (enforced by the rules): every registered student. */
    fun adminListUsers(done: (Result<List<UserRow>>) -> Unit) = noBackend(done)

    /**
     * الأدمن بس، ومستمع مش قراءة مرة واحدة: كل تغيير في المجموعة بيوصل لوحده.
     * بيرجّع دالة بتفصل المستمع. الافتراضي بيقرا مرة واحدة ويسلّم، وبعدها مفيش تحديث.
     */
    fun watchAdminUsers(onData: (Result<List<UserRow>>) -> Unit): () -> Unit {
        adminListUsers(onData); return { }
    }

    /**
     * Admin only: approve (stores the email and the lessons the teacher teaches in teachers) or reject
     * a request. A teacher with no lessons is approved but sees no submissions until lessons are set.
     */
    fun adminDecide(
        req: TeacherRequest,
        approve: Boolean,
        adminEmail: String,
        lessons: List<String>,
        done: (Result<Unit>) -> Unit
    )

    /** Admin only: the lessons a teacher already has, or an empty list when none is set. */
    fun adminTeacherLessons(email: String, done: (Result<List<String>>) -> Unit)

    /** Admin only: replaces the lessons of an approved teacher. */
    fun adminSetTeacherLessons(email: String, lessons: List<String>, done: (Result<Unit>) -> Unit)

    /** Admin only: sets or clears the suspended flag on the student's users document. */
    fun adminSetSuspended(uid: String, suspended: Boolean, done: (Result<Unit>) -> Unit)

    /** Admin only: deletes the student's Firestore data and results. The Auth account is not touched. */
    fun adminDeleteStudent(uid: String, email: String, done: (Result<Unit>) -> Unit)

    /**
     * توثيق طلاب بعينهم من لوحة الإدارة: verified=true على مستنداتهم هم بس، وبيرجع عدد اللي اتوثّق.
     * Verifying particular students from the admin dashboard: verified=true onto their documents
     * alone, returning how many were verified.
     */
    fun adminVerifyStudents(uids: List<String>, done: (Result<Int>) -> Unit) = noBackend(done)

    /**
     * تغيير جامعة طالب من لوحة الإدارة، لأن الجامعة هي اللي بتحدد بادئة كوده.
     * Changing a student's university from the admin dashboard, because the university is what sets
     * his code's prefix.
     */
    fun adminSetStudentUniversity(uid: String, university: String, done: (Result<Unit>) -> Unit) = noBackend(done)

    /** يعلّم كل حساب موجود قبل النسخة دي إنه موثّق من غير كود، وبيرجع العدد. */
    fun adminBackfillVerified(done: (Result<Int>) -> Unit)
}
