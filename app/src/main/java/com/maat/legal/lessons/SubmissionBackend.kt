package com.maat.legal.lessons

/**
 * واجهة الباك إند كاملة: اتحاد الواجهات الضيقة، وكل الأسماء والتوقيعات والافتراضيات زي ما كانت
 * بالحرف، فمفيش ملف بينادي الباك إند اتغير. اللي بيحتاج جزء بس يعتمد على الواجهة الضيقة بتاعته.
 * The whole backend interface: the union of the narrow interfaces. Every name, signature and default
 * is exactly as it was, so no caller changed. A caller that needs one area depends on that narrow
 * interface alone.
 */
interface SubmissionBackend :
    SessionBackend,
    ProfileBackend,
    AccessCodeBackend,
    SubmissionStore,
    LessonsBackend,
    AssignmentsBackend,
    MessageBackend,
    DirectoryBackend,
    ConnectionBackend,
    AdminUsersBackend,
    AdminCodesBackend,
    AdminMonitorBackend {

    companion object {
        /** نفس الكود اللي في [BackendBase]، معاد تصديره هنا عشان `SubmissionBackend.NO_BACKEND` يفضل شغال. */
        const val NO_BACKEND = BackendBase.NO_BACKEND
        const val GOOGLE_NO_TOKEN = BackendBase.GOOGLE_NO_TOKEN
    }
}
