package com.maat.legal.lessons

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOf

/**
 * الرسائل بين الطالب والمعلم: الإرسال والمتابعة وتعليم الرسالة كمقروءة.
 *
 * Messages between a student and a teacher: sending, watching, and marking read.
 */
class FirebaseMessageBackend : MessageBackend {

    /** بيقرا رسالة من مستند، أو null لو المستند فيه حقل مش بالشكل المتوقع. */
    /** Reads one message from a document, or null when the document holds a field of an unexpected shape. */
    private fun readMessage(doc: DocumentSnapshot): TeacherMessage? = runCatching {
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
    }.getOrNull()

    override suspend fun sendMessage(m: TeacherMessage): Result<String> = resultOf {
        val d = db() ?: return@resultOf noDatabase()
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
        ref.set(data).awaitDone().map { threadId }
    }

    override fun watchMyMessages(user: SignedInUser, teacherInbox: Boolean): Flow<Result<List<TeacherMessage>>> {
        val d = db() ?: return flowOf(Result.success(emptyList()))
        val mineQuery = d.collection(MESSAGES).whereArrayContains("participants", user.uid)
        // صندوق المعلمين بيتضاف لو الحساب معلم، والدمج بين الاتنين بيحصل هنا.
        // The teachers' inbox is added for a teacher account, and the merge of the two happens here.
        val inboxQuery = if (teacherInbox) d.collection(MESSAGES).whereEqualTo("toRole", "teacher") else null
        return channelFlow {
            // كل مستمع بينشر لوحده: لو واحد منهم وقع، التاني بيفضل بيوصل، والشاشة مابتقعدش على قايمة
            // فاضية عشان الناحية التانية سكتت.
            // Each listener publishes on its own: when one of them fails, the other keeps delivering, and
            // the screen never sits on an empty list because the other side went quiet.
            val mine = ConcurrentHashMap<String, TeacherMessage>()
            val inbox = ConcurrentHashMap<String, TeacherMessage>()
            fun publish() {
                val all = LinkedHashMap<String, TeacherMessage>()
                mine.forEach { (key, value) -> all[key] = value }
                inbox.forEach { (key, value) -> all[key] = value }
                trySend(Result.success(all.values.sortedBy { it.sentAt }))
            }
            val regs = ArrayList<ListenerRegistration>()
            regs += mineQuery.addSnapshotListener { snap, err ->
                if (err != null) { trySend(Result.failure(err)); return@addSnapshotListener }
                mine.clear()
                snap?.documents?.forEach { doc -> readMessage(doc)?.let { mine[it.id] = it } }
                publish()
            }
            if (inboxQuery != null) {
                regs += inboxQuery.addSnapshotListener { snap, err ->
                    if (err != null) { trySend(Result.failure(err)); return@addSnapshotListener }
                    inbox.clear()
                    snap?.documents?.forEach { doc -> readMessage(doc)?.let { inbox[it.id] = it } }
                    publish()
                }
            }
            awaitClose { regs.forEach { reg -> reg.remove() } }
        }
    }

    override suspend fun markMessageRead(id: String): Result<Unit> = resultOf {
        val d = db() ?: return@resultOf noDatabase()
        d.collection(MESSAGES).document(id)
            .set(mapOf("readAt" to System.currentTimeMillis()), SetOptions.merge())
            .awaitDone()
    }

    // ---------------------------------------------------------------------------------------------
    // الشكل القديم اللي الشاشات لسه بتنادي بيه: جسر بس، والمنطق كله فوق في الشكل الجديد.
    // The old shape the screens still call: a bridge only, with all the logic above in the new shape.
    // ---------------------------------------------------------------------------------------------

    override fun sendMessage(m: TeacherMessage, done: (Result<String>) -> Unit) =
        BackendBridge.call(done) { sendMessage(m) }

    override fun watchMyMessages(
        user: SignedInUser,
        teacherInbox: Boolean,
        onData: (Result<List<TeacherMessage>>) -> Unit
    ): () -> Unit = BackendBridge.watch(onData, watchMyMessages(user, teacherInbox))

    override fun markMessageRead(id: String, done: (Result<Unit>) -> Unit) =
        BackendBridge.call(done) { markMessageRead(id) }
}
