package com.maat.legal.lessons

/**
 * الرسايل بين الطلاب والمعلمين، ودليل الطلبة والمعلمين، والصداقة والمتابعة: ناس ورسايل بينهم.
 * Messages between students and teachers, the student and teacher directories, friends and following.
 *
 * التنفيذ الافتراضي اللي بيرجع فشل واضح جاي من [BackendBase]، فالواجهة دي بتتنفذ لوحدها.
 * The default that returns a clear failure comes from [BackendBase], so this interface stands alone.
 */
interface MessagesBackend : BackendBase {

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

    /**
     * بينشر بطاقة المستخدم في دليل الطلبة (الاسم والكلية والجامعة)، عشان زمايله يلاقوه.
     * Publishes the user's card in the student directory (name, faculty, university) so classmates
     * can find them.
     */
    fun publishDirectoryCard(user: SignedInUser, faculty: String, university: String, done:(Result<Unit>) -> Unit)

    /** بيشيل بطاقة الطالب من الدليل لما يقفل الظهور. / Removes the card when the student opts out. */
    fun removeDirectoryCard(uid: String, done: (Result<Unit>) -> Unit)

    /** دليل الطلبة، والباقي بيتفلتر عند العرض. / The student directory; filtering happens on screen. */
    fun listDirectory(done: (Result<List<StudentCard>>) -> Unit) = noBackend(done)

    /**
     * بينشر كارت المعلم في دليل المعلمين (الاسم والبريد والكلية)، والدليل ده هو اللي قايمة الطالب
     * بتقراه. البريد بيتكتب من الحساب نفسه، والقواعد بتشترط إنه يبقى بريده الموثّق.
     *
     * Publishes the teacher's card into the teachers' directory (name, address, faculty), which is
     * what the student's list reads. The address comes from the account itself, and the rules require
     * it to be that account's own verified address.
     */
    fun publishTeacherCard(user: SignedInUser, faculty: String, done: (Result<Unit>) -> Unit)

    /** دليل المعلمين: كل المعلمين مهما كانت كليتهم. / The teachers' directory: every teacher, whatever their faculty. */
    fun listTeachers(done: (Result<List<TeacherCard>>) -> Unit) = noBackend(done)

    /** علاقاتي: صداقات وطلبات في الاتجاهين. بيرجّع دالة بتوقف الاستماع. */
    fun watchMyConnections(uid: String, onData: (Result<List<Connection>>) -> Unit): () -> Unit {
        onData(Result.failure(UnsupportedOperationException(NO_BACKEND)))
        return { }
    }

    /** بيبعت طلب صداقة. / Sends a friend request. */
    fun sendFriendRequest(fromUid: String, toUid: String, done: (Result<Unit>) -> Unit)

    /** بيقبل الطلب أو يرفضه. / Accepts or rejects the request. */
    fun respondToConnection(id: String, accept: Boolean, done: (Result<Unit>) -> Unit)

    /** متابعة طالب من غير صداقة. / Following a student without friendship. */
    fun setFollowing(followerUid: String, followeeUid: String, following: Boolean, done:(Result<Unit>) -> Unit)

    /** اللي بيتابعهم المستخدم. / The students the user follows. */
    fun watchFollowing(uid: String, onData: (Result<Set<String>>) -> Unit): () -> Unit {
        onData(Result.failure(UnsupportedOperationException(NO_BACKEND)))
        return { }
    }
}
