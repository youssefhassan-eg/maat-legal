package com.maat.legal.lessons

/**
 * الواجبات اللي المعلم بيديها لطلاب بعينهم، وتعليمها كمنجزة.
 * The work a teacher gives to chosen students, and marking it done.
 *
 * التنفيذ الافتراضي اللي بيرجع فشل واضح جاي من [BackendBase]، فالواجهة دي بتتنفذ لوحدها.
 * The default that returns a clear failure comes from [BackendBase], so this interface stands alone.
 */
interface AssignmentsBackend : BackendBase {

    /** Teacher: creates an assignment. */
    fun createAssignment(a: Assignment, teacherEmail: String, done: (Result<Unit>) -> Unit)

    /** Teacher: every assignment, newest due date first. */
    fun listAssignments(done: (Result<List<Assignment>>) -> Unit) = noBackend(done)

    /** Teacher: deletes an assignment. */
    fun deleteAssignment(id: String, done: (Result<Unit>) -> Unit)

    /** Student: the assignments given to this account. */
    fun listMyAssignments(user: SignedInUser, done: (Result<List<Assignment>>) -> Unit) = noBackend(done)

    /** Student: marks an articles assignment as done. */
    fun markAssignmentDone(a: Assignment, user: SignedInUser, done: (Result<Unit>) -> Unit)

    /** Ids of the assignments this student has marked done. */
    fun listMyDone(user: SignedInUser, done: (Result<Set<String>>) -> Unit) = noBackend(done)

    /** Teacher: every done mark, as "assignmentId|uid". */
    fun listAllDone(done: (Result<Set<String>>) -> Unit) = noBackend(done)
}
