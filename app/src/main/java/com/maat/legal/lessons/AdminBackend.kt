package com.maat.legal.lessons

/**
 * لوحة الإدارة: المستخدمين، وطلبات المعلمين، والأكواد، والتوثيق، وتقارير الأخطاء.
 * The admin dashboard: users, teacher requests, codes, verification and error reports.
 *
 * وبيورث [SubmissionStore] كمان لأن مستمع التسليمات بيرجّع قراءة التسليمات زي ما هي.
 * It also inherits [SubmissionStore], because the submissions listener hands back that same read.
 *
 * التنفيذ الافتراضي اللي بيرجع فشل واضح جاي من [BackendBase]، فالواجهة دي بتتنفذ لوحدها.
 * The default that returns a clear failure comes from [BackendBase], so this interface stands alone.
 */
interface AdminBackend : BackendBase, SubmissionStore {

    /** Admin only (enforced by the rules): every registered student. */
    fun adminListUsers(done: (Result<List<UserRow>>) -> Unit) = noBackend(done)

    /**
     * الأدمن بس، ومستمع مش قراءة مرة واحدة: كل تغيير في المجموعة بيوصل لوحده.
     * بيرجّع دالة بتفصل المستمع. الافتراضي بيقرا مرة واحدة ويسلّم، وبعدها مفيش تحديث.
     */
    fun watchAdminUsers(onData: (Result<List<UserRow>>) -> Unit): () -> Unit {
        adminListUsers(onData); return { }
    }

    fun watchAdminSubmissions(onData: (Result<List<SubmissionRow>>) -> Unit): () -> Unit {
        listSubmissions(onData); return { }
    }

    fun watchAdminRequests(onData: (Result<List<TeacherRequest>>) -> Unit): () -> Unit {
        adminListRequests(onData); return { }
    }

    fun watchAdminTeacherEmails(onData: (Result<Set<String>>) -> Unit): () -> Unit {
        adminListTeacherEmails(onData); return { }
    }

    /**
     * الأدمن بس: إيميلات المعلمين المعتمدين. الدور مصدره مستند teachers، مش حساب الطالب.
     * Admin only: the approved teacher emails. The role comes from the teachers documents, not
     * from the student's own record.
     */
    fun adminListTeacherEmails(done: (Result<Set<String>>) -> Unit) = noBackend(done)

    /** Admin only: pending teacher requests. */
    fun adminListRequests(done: (Result<List<TeacherRequest>>) -> Unit) = noBackend(done)

    /** Admin only: approve (stores the email in teachers) or reject a request. */
    fun adminDecide(req: TeacherRequest, approve: Boolean, adminEmail: String, done:(Result<Unit>) -> Unit)

    /** Admin only: sets or clears the suspended flag on the student's users document. */
    fun adminSetSuspended(uid: String, suspended: Boolean, done: (Result<Unit>) -> Unit)

    /** Admin only: deletes the student's Firestore data and results. The Auth account is not touched. */
    fun adminDeleteStudent(uid: String, email: String, done: (Result<Unit>) -> Unit)

    /**
     * توليد أكواد جديدة: الأدمن بس، والقواعد هي اللي بتمنع غيره. بيرجع الأكواد اللي اتولدت عشان
     * تتقرا وتتنسخ من الشاشة.
     */
    fun adminGenerateCodesFor(targets: List<CodeTarget>, adminEmail: String, done: (Result<List<AccessCode>>) -> Unit)

    /**
     * البحث بكود الطالب: الفهرس بيدي الإيميل، والإيميل بيدي الطالب في `users`. الكود مش موجود =
     * فشل بكود [AccessCode.NOT_FOUND].
     */
    fun adminFindByCode(code: String, done: (Result<UserRow>) -> Unit)

    /** أكواد لسه مااستعملتش. / The codes not used yet. */
    fun watchAdminCodes(onData: (Result<List<AccessCode>>) -> Unit): () -> Unit

    /** يعلّم كل حساب موجود قبل النسخة دي إنه موثّق من غير كود، وبيرجع العدد. */
    fun adminBackfillVerified(done: (Result<Int>) -> Unit)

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

    /** One entry of the in-app error log, written to the "errorReports" collection. Read by the admin only. */
    fun submitErrorReport(fields: Map<String, Any>, done: (Result<Unit>) -> Unit)
}
