package com.maat.legal.lessons

/**
 * الإدارة: متابعة التسليمات وطلبات المعلمين، وتقرير الخطأ اللي بيكتبه المستخدم.
 * Administration: watching submissions and teacher requests, and the error report a user writes.
 *
 * وبيورث [SubmissionStore] لأن مستمع التسليمات بيرجّع قراءة التسليمات زي ما هي.
 * It inherits [SubmissionStore] because the submissions listener hands back that same read.
 *
 * التنفيذ الافتراضي اللي بيرجع فشل واضح جاي من [BackendBase]، فالواجهة دي بتتنفذ لوحدها.
 * The default that returns a clear failure comes from [BackendBase], so this interface stands alone.
 */
interface AdminMonitorBackend : BackendBase, SubmissionStore {

    fun watchAdminSubmissions(onData: (Result<List<SubmissionRow>>) -> Unit): () -> Unit {
        listSubmissions(onData); return { }
    }

    fun watchAdminRequests(onData: (Result<List<TeacherRequest>>) -> Unit): () -> Unit {
        adminListRequests(onData); return { }
    }

    /** Admin only: pending teacher requests. */
    fun adminListRequests(done: (Result<List<TeacherRequest>>) -> Unit) = noBackend(done)

    /** One entry of the in-app error log, written to the "errorReports" collection. Read by the admin only. */
    fun submitErrorReport(fields: Map<String, Any>, done: (Result<Unit>) -> Unit)
}
