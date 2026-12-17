package com.maat.legal.lessons

import com.google.firebase.firestore.SetOptions

/**
 * العلاقات بين الطلبة: طلب صداقة وقبوله، والمتابعة.
 *
 * Connections between students: a friend request and its answer, and following.
 */
class FirebaseConnectionBackend : ConnectionBackend {

    override fun watchMyConnections(uid: String, onData: (Result<List<Connection>>) -> Unit):() -> Unit {
        val d = db()
        if (d == null) { onData(Result.success(emptyList())); return { } }
        val byA = java.util.concurrent.ConcurrentHashMap<String, Connection>()
        val byB = java.util.concurrent.ConcurrentHashMap<String, Connection>()
        fun publish() {
            val all = LinkedHashMap<String, Connection>()
            byA.forEach { (k, v) -> all[k] = v }
            byB.forEach { (k, v) -> all[k] = v }
            onData(Result.success(all.values.sortedByDescending { it.createdAt }))
        }
        val regA = d.collection("connections").whereEqualTo("a", uid).addSnapshotListener { snap, err ->
            if (err != null) { onData(Result.failure(err)); return@addSnapshotListener }
            byA.clear(); snap?.documents?.forEach { doc -> readConnection(doc)?.let { byA[it.id] = it } }; publish()
        }
        val regB = d.collection("connections").whereEqualTo("b", uid).addSnapshotListener { snap, err ->
            if (err != null) { onData(Result.failure(err)); return@addSnapshotListener }
            byB.clear(); snap?.documents?.forEach { doc -> readConnection(doc)?.let { byB[it.id] = it } }; publish()
        }
        return {
            try { regA.remove() } catch (e: Throwable) {
                // شيل مستمع: اللي اتشال قبل كده مالوش نداء تاني.
                // Removing a listener: one already removed has nothing left to remove.
            }
            try { regB.remove() } catch (e: Throwable) {
                // شيل مستمع: اللي اتشال قبل كده مالوش نداء تاني.
                // Removing a listener: one already removed has nothing left to remove.
            }
        }
    }

    private fun readConnection(doc: com.google.firebase.firestore.DocumentSnapshot):Connection? = try {
        Connection(
            id = doc.id,
            a = doc.getString("a").orEmpty(),
            b = doc.getString("b").orEmpty(),
            status = doc.getString("status").orEmpty(),
            requestedBy = doc.getString("requestedBy").orEmpty(),
            createdAt = doc.getLong("createdAt") ?: 0L
        )
    } catch (e: Throwable) { null }

    override fun sendFriendRequest(fromUid: String, toUid: String, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            // رقم المستند = الطرفين مرتبين، فمستحيل يبقى لنفس الاتنين مستندين.
            // The document id is the two sides sorted, so one pair can never have two documents.
            val id = listOf(fromUid, toUid).sorted().joinToString("_")
            val data = mapOf(
                "a" to minOf(fromUid, toUid),
                "b" to maxOf(fromUid, toUid),
                "status" to Connection.PENDING,
                "requestedBy" to fromUid,
                "createdAt" to System.currentTimeMillis()
            )
            d.collection("connections").document(id).set(data)
                .addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun respondToConnection(id: String, accept: Boolean, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val ref = d.collection("connections").document(id)
            val task = if (accept) ref.set(mapOf("status" to Connection.FRIENDS), SetOptions.merge()) else ref.delete()
            task.addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun setFollowing(followerUid: String, followeeUid: String, following: Boolean, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val ref = d.collection("follows").document(followerUid + "_" + followeeUid)
            val task = if (following) ref.set(mapOf("follower" to followerUid, "followee" to followeeUid, "createdAt" to System.currentTimeMillis()))
                       else ref.delete()
            task.addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun watchFollowing(uid: String, onData: (Result<Set<String>>) -> Unit): () -> Unit {
        val d = db()
        if (d == null) { onData(Result.success(emptySet())); return { } }
        val reg = d.collection("follows").whereEqualTo("follower", uid).addSnapshotListener { snap, err ->
            if (err != null) { onData(Result.failure(err)); return@addSnapshotListener }
            onData(Result.success(snap?.documents?.mapNotNull { it.getString("followee") }?.toSet().orEmpty()))
        }
        return { try { reg.remove() } catch (e: Throwable) {
            // شيل مستمع: اللي اتشال قبل كده مالوش نداء تاني.
            // Removing a listener: one already removed has nothing left to remove.
        } }
    }
}
