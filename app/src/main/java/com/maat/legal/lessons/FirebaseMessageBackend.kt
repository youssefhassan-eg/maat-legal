package com.maat.legal.lessons

import com.google.firebase.firestore.SetOptions

/**
 * الرسائل بين الطالب والمعلم: الإرسال والمتابعة وتعليم الرسالة كمقروءة.
 *
 * Messages between a student and a teacher: sending, watching, and marking read.
 */
class FirebaseMessageBackend : MessageBackend {

    /** بيقرا رسالة من مستند. / Reads one message from a document. */
    private fun readMessage(doc: com.google.firebase.firestore.DocumentSnapshot):TeacherMessage? = try {
        TeacherMessage(
            id = doc.id,
            threadId = doc.getString("threadId").orEmpty().ifEmpty { doc.id },
            fromUid = doc.getString("fromUid").orEmpty(),
            fromEmail = doc.getString("fromEmail").orEmpty(),
            fromName = doc.getString("fromName").orEmpty(),
            toUid = doc.getString("toUid").orEmpty(),
            toEmail = doc.getString("toEmail").orEmpty(),
            lessonId = doc.getString("lessonId").orEmpty(),
            body = doc.getString("body").orEmpty(),
            sentAt = doc.getLong("sentAt") ?: 0L,
            readAt = doc.getLong("readAt"),
            fromTeacher = doc.getBoolean("fromTeacher") == true,
            toRole = doc.getString("toRole").orEmpty()
        )
    } catch (e: Throwable) { null }

    override fun sendMessage(m: TeacherMessage, done: (Result<String>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val col = d.collection(MESSAGES)
            val ref = if (m.id.isNotBlank()) col.document(m.id) else col.document()
            // أول رسالة بتفتح محادثة جديدة برقمها، والرد بياخد رقم المحادثة اللي جاي منه.
            // The first message opens a conversation under its own id, and a reply keeps the thread it answers.
            val threadId = m.threadId.ifEmpty { ref.id }
            val data = mutableMapOf<String, Any>(
                "threadId" to threadId,
                "participants" to listOf(m.fromUid, m.toUid),
                "fromUid" to m.fromUid,
                "fromEmail" to m.fromEmail,
                "fromName" to m.fromName,
                "toUid" to m.toUid,
                "toEmail" to m.toEmail,
                "lessonId" to m.lessonId,
                "body" to m.body,
                "sentAt" to m.sentAt,
                "fromTeacher" to m.fromTeacher,
                "toRole" to m.toRole
            )
            ref.set(data).addOnCompleteListener { t ->
                if (t.isSuccessful) done(Result.success(threadId))
                else done(Result.failure(t.exception ?: IllegalStateException("failed")))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun watchMyMessages(user: SignedInUser, teacherInbox: Boolean, onData:(Result<List<TeacherMessage>>) -> Unit): () -> Unit {
        val d = db()
        if (d == null) { onData(Result.success(emptyList())); return { } }
        // محادثاتي (أنا طرف فيها) + صندوق المعلمين لو الحساب معلم، والدمج بيحصل هنا.
        // My conversations (where I am one of the two sides) plus the teachers' inbox for a teacher
        // account, merged here.
        val mine = java.util.concurrent.ConcurrentHashMap<String, TeacherMessage>()
        val inbox = java.util.concurrent.ConcurrentHashMap<String, TeacherMessage>()
        fun publish() {
            val all = LinkedHashMap<String, TeacherMessage>()
            mine.forEach { (k, v) -> all[k] = v }
            inbox.forEach { (k, v) -> all[k] = v }
            onData(Result.success(all.values.sortedBy { it.sentAt }))
        }
        val regMine = d.collection(MESSAGES)
            .whereArrayContains("participants", user.uid)
            .addSnapshotListener { snap, err ->
                if (err != null) { onData(Result.failure(err)); return@addSnapshotListener }
                mine.clear()
                snap?.documents?.forEach { doc -> readMessage(doc)?.let { mine[it.id] = it } }
                publish()
            }
        val regInbox = if (!teacherInbox) null else d.collection(MESSAGES)
            .whereEqualTo("toRole", "teacher")
            .addSnapshotListener { snap, err ->
                if (err != null) { onData(Result.failure(err)); return@addSnapshotListener }
                inbox.clear()
                snap?.documents?.forEach { doc -> readMessage(doc)?.let { inbox[it.id] = it } }
                publish()
            }
        return {
            try { regMine.remove() } catch (e: Throwable) { }
            try { regInbox?.remove() } catch (e: Throwable) { }
        }
    }

    override fun markMessageRead(id: String, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection(MESSAGES).document(id)
                .set(mapOf("readAt" to System.currentTimeMillis()), SetOptions.merge())
                .addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }
}
