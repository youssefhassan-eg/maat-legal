package com.maat.legal.lessons

/**
 * الرسايل نفسها: بعت رسالة، واستمع لرسايلي، وعلّمها مقروءة.
 * The messages themselves: sending one, listening to mine, marking it read.
 *
 * التنفيذ الافتراضي اللي بيرجع فشل واضح جاي من [BackendBase]، فالواجهة دي بتتنفذ لوحدها.
 * The default that returns a clear failure comes from [BackendBase], so this interface stands alone.
 */
interface MessageBackend : BackendBase {

    /**
     * بيبعت رسالة، ويرجّع رقم المحادثة اللي بقت موجودة. أول رسالة بتفتح محادثة جديدة، والرد
     * بياخد نفس رقم المحادثة.
     * Sends a message and returns the conversation it landed in: the first message opens a new
     * conversation, and a reply carries the same conversation id.
     */
    fun sendMessage(m: TeacherMessage, done: (Result<String>) -> Unit)

    /**
     * كل رسائل المستخدم، اللي بعتها واللي جاتله، أول بأول. بيرجّع دالة بتوقف الاستماع.
     * Every message the user sent or received, oldest first. Returns a function that stops listening.
     */
    fun watchMyMessages(user: SignedInUser, teacherInbox: Boolean, onData:(Result<List<TeacherMessage>>) -> Unit): () -> Unit {
        onData(Result.failure(UnsupportedOperationException(NO_BACKEND)))
        return { }
    }

    /** بيعلم الرسالة كمقروءة. / Marks a message as read. */
    fun markMessageRead(id: String, done: (Result<Unit>) -> Unit)
}
