package com.maat.legal.lessons

/**
 * الصداقة والمتابعة بين الطلاب: الطلبات والرد عليها، واللي بيتابعهم المستخدم.
 * Friends and following between students: the requests, the answers, and who the user follows.
 *
 * التنفيذ الافتراضي اللي بيرجع فشل واضح جاي من [BackendBase]، فالواجهة دي بتتنفذ لوحدها.
 * The default that returns a clear failure comes from [BackendBase], so this interface stands alone.
 */
interface ConnectionBackend : BackendBase {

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
