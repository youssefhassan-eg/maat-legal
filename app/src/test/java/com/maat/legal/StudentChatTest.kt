package com.maat.legal

import android.content.Context
import android.content.Intent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.TeacherMessage
import com.maat.legal.ui.MessagesActivity
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * مخزن الرسايل اللي الاتنين بيكتبوا فيه. الرسالة بتتقرا بالطرف اللي فيها بس، زي استعلام
 * participants اللي التطبيق بيبعته للسحابة، وأول رسالة بتفتح محادثة برقمها.
 *
 * The message store both sides write into. A message is read only by a party in it, like the
 * participants query the app sends to the cloud, and the first message opens a conversation under
 * its own id.
 */
class ChatStore {
    val docs = LinkedHashMap<String, TeacherMessage>()
    private var next = 1
    private val watchers = ArrayList<() -> Unit>()

    fun send(m: TeacherMessage): TeacherMessage {
        val id = "msg-" + next++
        val stored = m.copy(id = id, threadId = m.threadId.ifEmpty { id })
        docs[id] = stored
        watchers.toList().forEach { it() }
        return stored
    }

    fun markRead(id: String) {
        val m = docs[id] ?: return
        docs[id] = m.copy(readAt = System.currentTimeMillis())
        watchers.toList().forEach { it() }
    }

    /** رسايل [uid] اللي هو طرف فيها. / The messages [uid] is a party to. */
    fun forUser(uid: String): List<TeacherMessage> =
        docs.values.filter { it.fromUid == uid || it.toUid == uid }.sortedBy { it.sentAt }

    fun watch(w: () -> Unit): () -> Unit {
        watchers.add(w)
        return { watchers.remove(w) }
    }
}

/**
 * باك-إند بيحط حساب واحد على المخزن المشترك. التخزين هو الحاجة الوحيدة اللي بتتستبدل هنا؛ الشاشة
 * والنشاط والقراءة والرد كلهم الكود الحقيقي.
 *
 * A backend that puts one account on the shared store. Only the storage is replaced here; the
 * screen, the activity, the reading and the reply are all the real code.
 */
class ChatBackend(user: SignedInUser?, private val store: ChatStore) : FakeBackend(user) {
    override suspend fun sendMessage(m: TeacherMessage): Result<String> = Result.success(store.send(m).threadId)

    override fun watchMyMessages(
        user: SignedInUser,
        teacherInbox: Boolean
    ): Flow<Result<List<TeacherMessage>>> = channelFlow {
        // نفس اللي كان: الرسايل الحالية بتتبعت أول ما الشاشة تسمع، وكل تغيير في المخزن بيدفع نسخة جديدة.
        // The same as before: the current messages go out as soon as the screen listens, and every
        // change in the store pushes a fresh copy.
        val send: () -> Unit = { trySend(Result.success(store.forUser(user.uid))) }
        send()
        val stop = store.watch(send)
        awaitClose { stop() }
    }

    override suspend fun markMessageRead(id: String): Result<Unit> {
        store.markRead(id)
        return Result.success(Unit)
    }
}

/**
 * شات طالب-طالب من الأول لآخره على الشاشة الحقيقية: طالب بيبعت، والتاني بيفتح شاشته فبيلاقي
 * المحادثة باسم الأول وفيها رسالة جديدة، وبيفتحها ويشوف الرسالة، وبيرد، والرد بيرجع للأول في نفس
 * المحادثة.
 *
 * A student-to-student conversation end to end on the real screen: one student sends, the other
 * opens their own screen, finds the conversation under the sender's name with a new mark, opens it,
 * reads the message, replies, and the reply comes back to the first in the same conversation.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class StudentChatTest {

    @get:Rule val compose = createEmptyComposeRule()

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    private val ahmed = SignedInUser("a1", "ahmed@example.com", "أحمد")
    private val basma = SignedInUser("b1", "basma@example.com", "بسمة")

    // الحساب بيتفضّى قبل كل فحص، فالدور بييجي من الصفحة اللي الفحص بيعملها مش من اللي قبله.
    // The account is cleared before each test, so the role comes from the test's own seeding.
    @Before fun clearAccount() {
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @After fun clearAccountAgain() {
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    /**
     * بينتظر شرط بمهلة، وبيدوّر الخيط الرئيسي في كل لفّة عشان اللي جاي من برّه يتنفذ. الشرط هو اللي
     * بيوقف اللف، مش نوم بمدة ثابتة بيتمنى إنها كفاية.
     *
     * Waits for a condition with a deadline, turning the main looper every round so what comes from
     * outside runs. The condition ends the loop, not a fixed sleep hoping it was long enough.
     */
    private fun waitUntil(what: String, cond: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!cond() && System.currentTimeMillis() < deadline) {
            com.maat.legal.util.AppExecutors.drain(500)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
        }
        assertTrue(what, cond())
    }

    /** اللي القارئ الصوتي بيقوله على أي عنصر بالوسم ده. / What the reader says for a tagged element. */
    private fun said(tag: String): List<String> =
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().map { n ->
            n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()
        }

    @Test fun aStudentWritesAndTheOtherStudentReadsAndReplies() {
        val previous = SubmissionService.backend
        val store = ChatStore()
        val body = "عندك ملاحظات عن محاضرة الأربع؟"
        val reply = "أيوه، هبعتهالك"
        try {
            // ١) أحمد بيفتح الشاشة على محادثة مع بسمة من دليل الطلبة، وبيبعت.
            // 1) Ahmed opens the screen on a conversation with Basma from the student directory
            // and sends.
            SubmissionService.backend = ChatBackend(ahmed, store)
            val c1 = Robolectric.buildActivity(
                MessagesActivity::class.java,
                MessagesActivity.intentForStudent(ctx, basma.uid, basma.name, basma.email)
            ).setup()
            val a1 = c1.get()
            waitUntil("الشاشة فتحت على المحادثة / the screen opened on the conversation") { a1.uiState.openTitle == basma.name }
            assertEquals("الشاشة فتحت على محادثة بعنوان اسم اللي بيكلمه", basma.name, a1.uiState.openTitle)
            a1.actions.onReplyChange(body)
            a1.actions.onSend()
            waitUntil("الرسالة اتكتبت واتقال إنها اتبعتت / the message was written and reported sent") {
                store.docs.size == 1 && a1.uiState.status == ctx.getString(R.string.msg_sent)
            }

            val first = store.docs.values.single()
            assertEquals("الكاتب أحمد", ahmed.uid, first.fromUid)
            assertEquals(ahmed.email, first.fromEmail)
            assertEquals("المستلم بسمة", basma.uid, first.toUid)
            assertEquals(basma.email, first.toEmail)
            assertTrue("أول رسالة بتفتح محادثة برقمها", first.threadId.isNotEmpty())
            assertEquals("الحالة بتقول اتبعتت", ctx.getString(R.string.msg_sent), a1.uiState.status)
            c1.pause().stop().destroy()

            // ٢) بسمة بتفتح شاشتها: المحادثة في القايمة باسم أحمد، وفيها رسالة جديدة.
            // 2) Basma opens her screen: the conversation is in the list under Ahmed's name, with a
            // new mark.
            SubmissionService.backend = ChatBackend(basma, store)
            val c2 = Robolectric.buildActivity(
                MessagesActivity::class.java,
                Intent(ctx, MessagesActivity::class.java)
            ).setup()
            val b = c2.get()
            waitUntil("المحادثة وصلت للقايمة / the conversation reached the list") { b.uiState.rows.size == 1 }
            assertEquals("محادثة واحدة", 1, b.uiState.rows.size)
            val row = b.uiState.rows.single()
            assertEquals("القايمة بتقول اسم اللي كتب", ahmed.name, row.title)
            assertEquals("وآخر كلام", body, row.preview)
            assertTrue("ولسه جديدة عليها", row.unread)
            assertEquals("ونفس المحادثة", first.threadId, row.threadId)
            assertTrue(
                "القارئ الصوتي بيقول اسم أحمد ونص الرسالة",
                said("msg_thread_0").any { it.contains(ahmed.name) && it.contains(body) }
            )

            // وبتفتحها وتشوف الرسالة، وترد.
            // She opens it, sees the message, and replies.
            b.actions.onOpen(row.threadId)
            waitUntil("الرسالة بانتب في المحادثة / the message showed in the conversation") { b.uiState.bubbles.size == 1 }
            assertEquals(1, b.uiState.bubbles.size)
            assertEquals(body, b.uiState.bubbles.single().text)
            assertTrue("الرسالة مش من عندها", !b.uiState.bubbles.single().mine)
            b.actions.onReplyChange(reply)
            b.actions.onSend()
            waitUntil("الرد اتكتب في المخزن / the reply was written to the store") { store.docs.size == 2 }

            assertEquals("رسالتين في المخزن", 2, store.docs.size)
            val answer = store.docs.values.single { it.body == reply }
            assertEquals("الرد منها", basma.uid, answer.fromUid)
            assertEquals("الرد لأحمد", ahmed.uid, answer.toUid)
            assertEquals("الرد بيفضل في نفس المحادثة", first.threadId, answer.threadId)
            c2.pause().stop().destroy()

            // ٣) أحمد بيرجع يفتح شاشته: الرد ظاهر عنده في نفس المحادثة.
            // 3) Ahmed comes back to his screen: the reply is there, in the same conversation.
            SubmissionService.backend = ChatBackend(ahmed, store)
            val c3 = Robolectric.buildActivity(
                MessagesActivity::class.java,
                Intent(ctx, MessagesActivity::class.java)
            ).setup()
            val a2 = c3.get()
            waitUntil("الرد وصل لقايمة أحمد / the reply reached Ahmed's list") { a2.uiState.rows.isNotEmpty() }
            val back = a2.uiState.rows.single()
            assertEquals(basma.name, back.title)
            assertEquals(reply, back.preview)
            a2.actions.onOpen(back.threadId)
            waitUntil("الرسالة والرد بانوا / the message and the reply showed") { a2.uiState.bubbles.size == 2 }
            assertEquals("رسالته وردها", 2, a2.uiState.bubbles.size)
            assertEquals(body, a2.uiState.bubbles[0].text)
            assertEquals(reply, a2.uiState.bubbles[1].text)
            assertTrue("اللي كتبه هو", a2.uiState.bubbles[0].mine)
            assertTrue("وردها هي", !a2.uiState.bubbles[1].mine)
            assertTrue(
                "القارئ الصوتي بيقول اسم بسمة ونص ردها",
                said("msg_bubble_1").any { it.contains(basma.name) && it.contains(reply) }
            )
            c3.pause().stop().destroy()
        } finally {
            SubmissionService.backend = previous
        }
    }
}
