package com.maat.legal.lessons

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * الرسايل نفسها: بعت رسالة، واستمع لرسايلي، وعلّمها مقروءة.
 * The messages themselves: sending one, listening to mine, marking it read.
 *
 * الدوال `suspend` أو `Flow` وبترجّع `Result`، والتنفيذ بيرمي اللي بيحصل في `resultOf` فاللي بيطلع
 * منها نتيجة، مش استثناء.
 * The functions are `suspend` or `Flow` and return a `Result`, and an implementation wraps what it does
 * in `resultOf`, so what leaves it is a result, never an exception.
 */
interface MessageBackend : BackendBase {

    /**
     * بيبعت رسالة، ويرجّع رقم المحادثة اللي بقت موجودة. أول رسالة بتفتح محادثة جديدة، والرد
     * بياخد نفس رقم المحادثة.
     * Sends a message and returns the conversation it landed in: the first message opens a new
     * conversation, and a reply carries the same conversation id.
     */
    suspend fun sendMessage(m: TeacherMessage): Result<String>

    /**
     * كل رسائل المستخدم، اللي بعتها واللي جاتله، أول بأول. الاستماع بيقف لما اللي بيجمع الـFlow
     * يتلغي.
     * Every message the user sent or received, oldest first. The watch stops when whoever collects the
     * `Flow` is cancelled.
     */
    fun watchMyMessages(user: SignedInUser, teacherInbox: Boolean): Flow<Result<List<TeacherMessage>>> =
        flowOf(noBackendResult())

    /** بيعلم الرسالة كمقروءة. / Marks a message as read. */
    suspend fun markMessageRead(id: String): Result<Unit>
}
