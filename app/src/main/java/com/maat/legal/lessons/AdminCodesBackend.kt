package com.maat.legal.lessons

import kotlinx.coroutines.flow.Flow

/**
 * الإدارة: توليد الأكواد والبحث بيها، وإيميلات المعلمين المعتمدين.
 * Administration: generating and looking up codes, and the approved teacher emails.
 *
 * كل دالة ليها شكلين: الشكل الجديد `suspend` أو `Flow` اللي بيرجّع `Result` وهو اللي فيه المنطق،
 * والشكل القديم اللي بياخد `done` للشاشات اللي لسه ما اتحولتش. الشكل الجديد ليه افتراضي بيوصل
 * للشكل القديم، فأي تنفيذ قديم بيفضل شغال من غير سطر يتغير.
 *
 * Every function has two shapes: the new `suspend` or `Flow` one that returns a `Result` and holds the
 * logic, and the old one that takes `done` for the screens that have not moved yet. The new shape has
 * a default that reaches the old one, so any implementation still on the old shape keeps working
 * without a line changing.
 */
interface AdminCodesBackend : BackendBase {

    /**
     * توليد أكواد جديدة: الأدمن بس، والقواعد هي اللي بتمنع غيره. بيرجع الأكواد اللي اتولدت عشان
     * تتقرا وتتنسخ من الشاشة.
     */
    suspend fun adminGenerateCodesFor(targets: List<CodeTarget>, adminEmail: String): Result<List<AccessCode>> =
        suspendAnswer { adminGenerateCodesFor(targets, adminEmail, it) }

    /**
     * البحث بكود الطالب: الفهرس بيدي الإيميل، والإيميل بيدي الطالب في `users`. الكود مش موجود =
     * فشل بكود [AccessCode.NOT_FOUND].
     */
    suspend fun adminFindByCode(code: String): Result<UserRow> = suspendAnswer { adminFindByCode(code, it) }

    /** أكواد لسه مااستعملتش، وكل تغيير بيوصل مرة. / The codes not used yet, one emission per change. */
    fun watchAdminCodes(): Flow<Result<List<AccessCode>>> = watchOf { watchAdminCodes(it) }

    /**
     * الأدمن بس: إيميلات المعلمين المعتمدين. الدور مصدره مستند teachers، مش حساب الطالب.
     * Admin only: the approved teacher emails. The role comes from the teachers documents, not
     * from the student's own record.
     */
    suspend fun adminListTeacherEmails(): Result<Set<String>> = suspendAnswer { adminListTeacherEmails(it) }

    /** إيميلات المعلمين المعتمدين كاستماع. / The approved teacher emails as a watch. */
    fun watchAdminTeacherEmails(): Flow<Result<Set<String>>> = watchOf { watchAdminTeacherEmails(it) }

    /** الشكل القديم: توليد أكواد جديدة للأدمن. / The old shape: generating codes as the admin. */
    fun adminGenerateCodesFor(targets: List<CodeTarget>, adminEmail: String, done: (Result<List<AccessCode>>) -> Unit)

    /** الشكل القديم: البحث بكود الطالب. / The old shape: looking a student up by their code. */
    fun adminFindByCode(code: String, done: (Result<UserRow>) -> Unit)

    /** الشكل القديم: الاستماع للأكواد اللي لسه مااستعملتش، وبيرجّع دالة بتوقف الاستماع. */
    fun watchAdminCodes(onData: (Result<List<AccessCode>>) -> Unit): () -> Unit

    /** الشكل القديم: إيميلات المعلمين المعتمدين. / The old shape: the approved teacher emails. */
    fun adminListTeacherEmails(done: (Result<Set<String>>) -> Unit) = noBackend(done)

    /** الشكل القديم: إيميلات المعلمين المعتمدين كاستماع، وبيرجّع دالة بتوقف الاستماع. */
    fun watchAdminTeacherEmails(onData: (Result<Set<String>>) -> Unit): () -> Unit {
        adminListTeacherEmails(onData)
        return { }
    }
}
