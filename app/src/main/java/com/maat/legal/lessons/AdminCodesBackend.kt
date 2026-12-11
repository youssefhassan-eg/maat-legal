package com.maat.legal.lessons

/**
 * الإدارة: توليد الأكواد والبحث بيها، وإيميلات المعلمين المعتمدين.
 * Administration: generating and looking up codes, and the approved teacher emails.
 *
 * التنفيذ الافتراضي اللي بيرجع فشل واضح جاي من [BackendBase]، فالواجهة دي بتتنفذ لوحدها.
 * The default that returns a clear failure comes from [BackendBase], so this interface stands alone.
 */
interface AdminCodesBackend : BackendBase {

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

    /**
     * الأدمن بس: إيميلات المعلمين المعتمدين. الدور مصدره مستند teachers، مش حساب الطالب.
     * Admin only: the approved teacher emails. The role comes from the teachers documents, not
     * from the student's own record.
     */
    fun adminListTeacherEmails(done: (Result<Set<String>>) -> Unit) = noBackend(done)

    fun watchAdminTeacherEmails(onData: (Result<Set<String>>) -> Unit): () -> Unit {
        adminListTeacherEmails(onData); return { }
    }
}
