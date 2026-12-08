package com.maat.legal.ui

import android.os.Bundle
import com.maat.legal.R
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.TeacherMessage
import com.maat.legal.ui.compose.MessageBubbleUi
import com.maat.legal.ui.compose.MessageRowUi
import com.maat.legal.ui.compose.MessagesActions
import com.maat.legal.ui.compose.MessagesScreen
import com.maat.legal.ui.compose.MessagesUiState
import com.maat.legal.util.toArabicDigits
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * الرسائل بين الطالب والمعلم. الطالب بيكتب للمعلم، والمعلم بيرد على صاحب الرسالة بس، وكل واحد
 * بيشوف محادثاته هو. الشاشة نفسها كومبوز، والنشاط ده بيقرا من السحابة ويبعت.
 */
class MessagesActivity : BaseActivity() {

    /** الحالة اللي الشاشة بترسمها. / The state the screen draws. */
    internal lateinit var uiState: MessagesUiState

    /** الأفعال اللي الشاشة بتطلبها. / The actions the screen asks for. */
    internal lateinit var actions: MessagesActions

    private var me: SignedInUser? = null

    /** الشخص اللي الشاشة اتفتحت على محادثة معاه، لو جت من قسم تواصل الطلاب. */
    private val targetUid: String get() = intent.getStringExtra(EXTRA_TO_UID).orEmpty()
    private val targetName: String get() = intent.getStringExtra(EXTRA_TO_NAME).orEmpty()
    private val targetEmail: String get() = intent.getStringExtra(EXTRA_TO_EMAIL).orEmpty()
    private var amTeacher = false
    private var stop: (() -> Unit)? = null

    /** كل رسالة وصلت، بالترتيب. / Every message received, in order. */
    private var all: List<TeacherMessage> = emptyList()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.msg_title)
        uiState = MessagesUiState(
            heading = getString(R.string.msg_title),
            emptyLine = getString(R.string.msg_empty),
            replyHint = getString(R.string.msg_reply_hint),
            replyLabel = getString(R.string.msg_reply_label),
            sendLabel = getString(R.string.msg_send),
            backLabel = getString(R.string.msg_back),
            newMessageLabel = getString(R.string.msg_new),
            newThreadTitle = getString(R.string.msg_new_title)
        )
        actions = Actions()
        // الرجوع: من المحادثة بيرجع للقائمة، ومن القائمة بيقفل الشاشة. زرار واحد بس في الشريط.
        // Back: from a conversation it returns to the list, from the list it closes the screen. One
        // control, in the bar.
        onBackPressedDispatcher.addCallback(this, object :androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (uiState.openThreadId != null) actions.onBack() else finish()
            }
        })
        // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: backdrop, bar and content in a single composition.
        setScreenContent { MessagesScreen(uiState, actions) }

        val user = SubmissionService.backend.currentUser()
        me = user
        amTeacher = try { Accounts.isTeacher(this, user?.email) } catch (e: Throwable) { false }
        uiState.showNew = !amTeacher
        if (user == null) {
            uiState.status = getString(R.string.msg_signed_out)
            return
        }
        // الشاشة بتفتح على محادثة معينة لو جت من «مراسلة المدرس».
        // The screen opens on a conversation when it comes from "message the teacher".
        if (intent.getBooleanExtra(EXTRA_NEW, false)) openNew()
        // محادثة مع طالب بعينه: الشاشة بتفتح عليها بالاسم، والرسالة بتروح له هو مش لصندوق المعلمين.
        // A conversation with one named student: the screen opens on it by name, and the message goes
        // to that person, not to the teachers' inbox.
        if (targetUid.isNotBlank()) openNewWith(targetName)
        stop = SubmissionService.backend.watchMyMessages(user, amTeacher) { r ->
            runOnUiThread {
                r.fold({ list ->
                    all = list
                    renderList()
                    if (uiState.openThreadId?.isNotEmpty() == true) renderThread(uiState.openThreadId!!)
                }, { uiState.status = getString(R.string.msg_load_failed, com.maat.legal.lessons.failureCode(it)) })
            }
        }
    }

    /** القائمة: محادثة لكل رقم، وآخر رسالة فيها هي اللي بتظهر. / The list: one row per conversation. */
    private fun renderList() {
        val mine = all.filter { m -> participantsOf(m).contains(me?.uid.orEmpty()) || (amTeacher && m.toRole == "teacher") }
        val byThread = LinkedHashMap<String, MutableList<TeacherMessage>>()
        mine.forEach { m -> byThread.getOrPut(m.threadId.ifEmpty { m.id }) { ArrayList() }.add(m) }
        val rows = byThread.entries.sortedByDescending { it.value.last().sentAt }.map { (threadId, list) ->
            val last = list.last()
            val other = list.lastOrNull { it.fromUid != me?.uid.orEmpty() }
            // غير مقروء: رسالة ليّا، أو رسالة في صندوق المعلمين وأنا معلم، ولسه ما اتقريتش.
            // Unread: addressed to me, or in the teachers' inbox while I am a teacher, and not read yet.
            val unread = list.any {
                it.readAt == null && (it.toUid == me?.uid.orEmpty() || (amTeacher && it.toRole == "teacher"))
            }
            MessageRowUi(
                threadId = threadId,
                title = other?.fromName?.ifBlank { other.fromEmail }.orEmpty().ifBlank { getString(R.string.msg_unknown_sender) },
                preview = last.body.take(80),
                unread = unread,
                whenLine = whenLine(last.sentAt)
            )
        }
        uiState.rows = rows
        // عدد غير المقروء: رسالة ليّا، أو رسالة في صندوق المعلمين وأنا معلم، ولسه ما اتقريتش.
        // The unread count: a message addressed to me, or in the teachers' inbox while I am a
        // teacher, that has not been read yet.
        val unreadCount = mine.count {
            it.readAt == null && (it.toUid == me?.uid.orEmpty() || (amTeacher && it.toRole == "teacher"))
        }
        uiState.unreadLine =
            if (unreadCount > 0) getString(R.string.msg_unread_count, unreadCount.toArabicDigits()) else ""
    }

    private fun renderThread(threadId: String) {
        val list = all.filter { it.threadId.ifEmpty { it.id } == threadId }.sortedBy { it.sentAt }
        if (list.isEmpty()) { uiState.bubbles = emptyList(); return }
        val myUid = me?.uid.orEmpty()
        uiState.openTitle = list.lastOrNull { it.fromUid != myUid }?.fromName?.ifBlank {
            list.lastOrNull { it.fromUid != myUid }?.fromEmail.orEmpty()
        }.orEmpty().ifBlank { getString(R.string.msg_unknown_sender) }
        uiState.bubbles = list.map { m ->
            MessageBubbleUi(
                id = m.id,
                text = m.body,
                mine = m.fromUid == myUid,
                // الاسم مش بيتكتب تحت الفقاعة تاني، لأن مكتوب فوقها أصلًا؛ بيفضل في وصف القارئ الصوتي.
                // The name is no longer printed under the bubble, since it is already above it; it
                // stays in the screen reader's description.
                whenLine = whenLine(m.sentAt),
                who = if (m.fromUid == myUid) getString(R.string.msg_me) else m.fromName.ifBlank { m.fromEmail }
            )
        }
        // أول ما المحادثة تتفتح، رسايلها بتتقري مقروءة.
        // Opening a conversation marks what came in it as read.
        list.filter {
            it.readAt == null && (it.toUid == myUid || (amTeacher && it.toRole == "teacher"))
        }.forEach { m ->
            SubmissionService.backend.markMessageRead(m.id) { }
        }
    }

    private fun openNew() {
        uiState.openThreadId = ""
        uiState.openTitle = uiState.newThreadTitle
        uiState.bubbles = emptyList()
    }

    /** محادثة جديدة مع شخص بعينه، وعنوانها اسمه. / A new conversation with one person, titled with their name. */
    private fun openNewWith(name: String) {
        uiState.openThreadId = ""
        uiState.openTitle = name.ifBlank { uiState.newThreadTitle }
        uiState.bubbles = emptyList()
    }

    private fun openThread(threadId: String) {
        uiState.openThreadId = threadId
        renderThread(threadId)
    }

    private fun send() {
        val user = me ?: return
        val text = uiState.reply.trim()
        if (text.isEmpty()) { uiState.status = getString(R.string.msg_need_text); return }
        val threadId = uiState.openThreadId.orEmpty()
        // المستلم: صاحب آخر رسالة مش مني. وفي محادثة جديدة، الرسالة بتروح لصندوق المعلمين.
        // The recipient is whoever wrote the last message that is not mine. In a new conversation the
        // message goes to the teachers' inbox.
        val inThread = all.filter { it.threadId.ifEmpty { it.id } == threadId }
        val other = inThread.lastOrNull { it.fromUid != user.uid }
        // المستلم: صاحب آخر رسالة مش مني، وإلا الشخص اللي الشاشة اتفتحت عليه، وإلا صندوق المعلمين.
        // The recipient: whoever wrote the last message that is not mine, else the person this screen
        // was opened on, else the teachers' inbox.
        val toUid = other?.fromUid ?: targetUid
        val toEmail = other?.fromEmail ?: targetEmail
        val message = TeacherMessage(
            id = "",
            threadId = threadId,
            fromUid = user.uid,
            fromEmail = user.email,
            fromName = user.name,
            toUid = toUid,
            toEmail = toEmail,
            lessonId = other?.lessonId.orEmpty(),
            body = text,
            sentAt = System.currentTimeMillis(),
            readAt = null,
            fromTeacher = amTeacher,
            toRole = if (toUid.isEmpty() && !amTeacher) "teacher" else ""
        )
        uiState.status = getString(R.string.msg_sending)
        SubmissionService.backend.sendMessage(message) { r ->
            runOnUiThread {
                r.fold({ sentThread ->
                    uiState.reply = ""
                    uiState.openThreadId = sentThread
                    uiState.status = getString(R.string.msg_sent)
                    renderThread(sentThread)
                }, { uiState.status = getString(R.string.msg_send_failed, com.maat.legal.lessons.failureCode(it)) })
            }
        }
    }

    private fun participantsOf(m: TeacherMessage): List<String> = listOf(m.fromUid, m.toUid)

    private fun whenLine(ms: Long): String {
        val c = Calendar.getInstance().also { it.timeInMillis = ms }
        val time = SimpleDateFormat("HH:mm", Locale.US).format(Date(ms))
        return getString(
            R.string.msg_when,
            (c.get(Calendar.DAY_OF_MONTH)).toArabicDigits(),
            (c.get(Calendar.MONTH) + 1).toArabicDigits(),
            (c.get(Calendar.YEAR)).toArabicDigits(),
            time.toArabicDigits()
        )
    }

    /** الأفعال اللي الشاشة بتنادي عليها. / The actions the screen calls. */
    private inner class Actions : MessagesActions {
        override fun onOpen(threadId: String) = openThread(threadId)
        override fun onBack() {
            uiState.openThreadId = null
            uiState.bubbles = emptyList()
            uiState.reply = ""
            uiState.status = ""
            renderList()
        }
        override fun onNewMessage() = openNew()
        override fun onReplyChange(text: String) { uiState.reply = text }
        override fun onSend() = send()
    }

    override fun onDestroy() {
        try { stop?.invoke() } catch (e: Throwable) { }
        stop = null
        super.onDestroy()
    }

    companion object {
        /** بيفتح الشاشة على رسالة جديدة للمعلم. / Opens the screen on a new message to the teacher. */
        const val EXTRA_NEW = "new_message"
        private const val EXTRA_TO_UID = "to_uid"
        private const val EXTRA_TO_NAME = "to_name"
        private const val EXTRA_TO_EMAIL = "to_email"

        /**
         * شاشة محادثة مع طالب بعينه، من قسم تواصل الطلاب.
         * A conversation with one student, opened from the contacts section.
         */
        fun intentForStudent(context: android.content.Context, uid: String, name: String, email: String): android.content.Intent =
            android.content.Intent(context, MessagesActivity::class.java)
                .putExtra(EXTRA_TO_UID, uid)
                .putExtra(EXTRA_TO_NAME, name)
                .putExtra(EXTRA_TO_EMAIL, email)
    }
}
