package com.maat.legal.lessons

import kotlinx.coroutines.flow.Flow

/**
 * الرسايل نفسها: بعت رسالة، واستمع لرسايلي، وعلّمها مقروءة.
 * The messages themselves: sending one, listening to mine, marking it read.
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
interface MessageBackend : BackendBase {

    /**
     * بيبعت رسالة، ويرجّع رقم المحادثة اللي بقت موجودة. أول رسالة بتفتح محادثة جديدة، والرد
     * بياخد نفس رقم المحادثة.
     * Sends a message and returns the conversation it landed in: the first message opens a new
     * conversation, and a reply carries the same conversation id.
     */
    suspend fun sendMessage(m: TeacherMessage): Result<String> = suspendAnswer { sendMessage(m, it) }

    /**
     * كل رسائل المستخدم، اللي بعتها واللي جاتله، أول بأول. الاستماع بيقف لما اللي بيجمع الـFlow
     * يتلغي.
     * Every message the user sent or received, oldest first. The watch stops when whoever collects the
     * `Flow` is cancelled.
     */
    fun watchMyMessages(user: SignedInUser, teacherInbox: Boolean): Flow<Result<List<TeacherMessage>>> =
        watchOf { watchMyMessages(user, teacherInbox, it) }

    /** بيعلم الرسالة كمقروءة. / Marks a message as read. */
    suspend fun markMessageRead(id: String): Result<Unit> = suspendAnswer { markMessageRead(id, it) }

    /** الشكل القديم: بعت رسالة، وبيرجّع رقم المحادثة. / The old shape: sending a message. */
    fun sendMessage(m: TeacherMessage, done: (Result<String>) -> Unit)

    /** الشكل القديم: الاستماع لكل رسايلي، وبيرجّع دالة بتوقف الاستماع. */
    fun watchMyMessages(user: SignedInUser, teacherInbox: Boolean, onData: (Result<List<TeacherMessage>>) -> Unit): () -> Unit {
        noBackend(onData)
        return { }
    }

    /** الشكل القديم: تعليم الرسالة كمقروءة. / The old shape: marking a message as read. */
    fun markMessageRead(id: String, done: (Result<Unit>) -> Unit)
}
