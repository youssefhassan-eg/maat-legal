package com.maat.legal.lessons

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * الإدارة: توليد الأكواد والبحث بيها، وإيميلات المعلمين المعتمدين.
 * Administration: generating and looking up codes, and the approved teacher emails.
 *
 * الدوال `suspend` أو `Flow` وبترجّع `Result`، والتنفيذ بيرمي اللي بيحصل في `resultOf` فاللي بيطلع
 * منها نتيجة، مش استثناء.
 * The functions are `suspend` or `Flow` and return a `Result`, and an implementation wraps what it does
 * in `resultOf`, so what leaves it is a result, never an exception.
 */
interface AdminCodesBackend : BackendBase {

    /**
     * توليد أكواد جديدة: الأدمن بس، والقواعد هي اللي بتمنع غيره. بيرجع الأكواد اللي اتولدت عشان
     * تتقرا وتتنسخ من الشاشة.
     */
    suspend fun adminGenerateCodesFor(targets: List<CodeTarget>, adminEmail: String): Result<List<AccessCode>>

    /**
     * البحث بكود الطالب: الفهرس بيدي الإيميل، والإيميل بيدي الطالب في `users`. الكود مش موجود =
     * فشل بكود [AccessCode.NOT_FOUND].
     */
    suspend fun adminFindByCode(code: String): Result<UserRow>

    /** أكواد لسه مااستعملتش، وكل تغيير بيوصل مرة. / The codes not used yet, one emission per change. */
    fun watchAdminCodes(): Flow<Result<List<AccessCode>>>

    /**
     * الأدمن بس: إيميلات المعلمين المعتمدين. الدور مصدره مستند teachers، مش حساب الطالب.
     * Admin only: the approved teacher emails. The role comes from the teachers documents, not
     * from the student's own record.
     */
    suspend fun adminListTeacherEmails(): Result<Set<String>> = noBackendResult()

    /** إيميلات المعلمين المعتمدين كاستماع. / The approved teacher emails as a watch. */
    fun watchAdminTeacherEmails(): Flow<Result<Set<String>>> = flow { emit(adminListTeacherEmails()) }
}
