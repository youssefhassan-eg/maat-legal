package com.maat.legal.lessons

/**
 * التنفيذات اللي الباك إند بيتكوّن منها: واحد لكل واجهة ضيقة، وكلهم بيستخدموا نفس الأساس
 * ([FirebaseBackendCore]) ونفس شكل الأكواد ([CodeFormats]).
 *
 * The implementations the backend is built from: one per narrow interface, all of them sharing the
 * same foundation ([FirebaseBackendCore]) and the same code shape ([CodeFormats]).
 */
class FirebaseBackendParts {

    val session = FirebaseSessionBackend()

    val profile = FirebaseProfileBackend()

    val accessCodes = FirebaseAccessCodeBackend()

    val submissions = FirebaseSubmissionStoreBackend()

    val lessons = FirebaseLessonsBackend()

    val assignments = FirebaseAssignmentsBackend()

    val messages = FirebaseMessageBackend()

    val directory = FirebaseDirectoryBackend()

    val connections = FirebaseConnectionBackend()

    val adminUsers = FirebaseAdminUsersBackend()

    val adminCodes = FirebaseAdminCodesBackend()

    val adminMonitor = FirebaseAdminMonitorBackend(submissions)
}
