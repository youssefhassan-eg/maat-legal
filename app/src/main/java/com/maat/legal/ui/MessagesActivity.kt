package com.maat.legal.ui

import android.os.Bundle
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.maat.legal.R
import com.maat.legal.calls.CallApi
import com.maat.legal.calls.CallLog
import com.maat.legal.calls.CallNotifications
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.PeopleDirectory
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
import kotlinx.coroutines.launch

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

    /** صاحب استماع الرسايل: بيجمع الـFlow ويحفظ الحالة، والشاشة بترسم اللي بيوصلها. */
    /** The owner of the messages watch: it collects the Flow and keeps the state, and the screen draws it. */
    private val viewModel: MessagesViewModel by viewModels()

    /**
     * كل الحسابات للمعلم، من الدليل اللي بيتقرا مرة كل عشر دقايق. فاضي للطالب.
     * Every account for a teacher, from the directory that is read once every ten minutes. Empty for
     * a student.
     */
    private var students: List<PeopleDirectory.Person> = emptyList()
    private var loadingStudents = false

    /** اللي المحادثة المفتوحة على الطرف التاني فيه: بيه بتبدأ المكالمة. */
    /** The other side of the open conversation: a call starts with him. */
    private var otherUid = ""
    private var otherName = ""

    /**
     * المستلم في محادثة جديدة: الحساب اللي اتفتح من القايمة أو اللي الشاشة جت عليه، وبيتبعتله
     * أول رسالة. بيتفرّغ لما نرجع للقايمة.
     * The recipient of a new conversation: the account picked from the list or the one the screen came
     * on, and the first message goes to him. Cleared when the list comes back.
     */
    private var pickedUid = ""
    private var pickedEmail = ""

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
            newThreadTitle = getString(R.string.msg_new_title),
            searchHint = getString(R.string.msg_search_hint),
            searchEmptyLine = getString(R.string.msg_search_empty),
            callLabel = getString(R.string.msg_call),
            openCallLabel = getString(R.string.contacts_open_call),
            openCallHint = getString(R.string.contacts_open_call_hint)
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
        // محادثة مع طالب بعينه: الشاشة بتفتح عليها بالاسم، والرسالة بتروح له هو مش لصندوق المعلمين.
        // A conversation with one named student: the screen opens on it by name, and the message goes
        // to that person, not to the teachers' inbox.
        if (targetUid.isNotBlank()) openNewWith(targetName, targetUid, targetEmail)
        // قايمة المعلم فيها كل الحسابات (طلبة وخريجين)، مش المحادثات بس، عشان يبعت لأي حد.
        // A teacher's list holds every account, students and graduates, not only the conversations,
        // so anyone can be written to.
        if (amTeacher) loadStudents(user)
        // الحالة اللي الـViewModel وصلها قبل ما الشاشة تبدأ تسمع بتترسم فورًا، وبعدها كل تغيير بيوصل
        // من الـStateFlow وهو حي. الاستماع نفسه بيقف لما الـViewModel بيتشال.
        // The state the ViewModel already holds is drawn at once, before the screen starts listening,
        // and every change after that arrives from the live StateFlow. The watch itself stops when the
        // ViewModel is cleared.
        // الحالة بتتجمع من onCreate مش من onStart: المستمع زمان كان بيتسجل في onCreate ويفضل شغال لحد
        // onDestroy، والـscope بيتلغي في onDestroy. الجمع بيبدأ قبل الاستماع، فأول حالة بتوصل بتترسم.
        // The state is collected from onCreate, not onStart: the listener used to be registered in
        // onCreate and stay until onDestroy, and the scope is cancelled in onDestroy. Collection starts
        // before the watch does, so the first state that lands is drawn.
        lifecycleScope.launch { viewModel.state.collect { renderWatch(it) } }
        viewModel.watch(user, amTeacher)
    }

    /** رسم اللي وصل من الاستماع: الرسايل، وسطر الفشل بكوده لو الاستماع فشل. */
    /** Drawing what the watch brought: the messages, and the failure line with its code when it failed. */
    private fun renderWatch(state: MessagesWatchState) {
        all = state.messages
        state.failure?.let { uiState.status = getString(R.string.msg_load_failed, it) }
        renderList()
        val open = uiState.openThreadId
        if (open?.isNotEmpty() == true) renderThread(open)
    }

    /** القائمة: محادثة لكل رقم، وآخر رسالة فيها هي اللي بتظهر. / The list: one row per conversation. */
    private fun renderList() {
        val mine = all.filter { m -> participantsOf(m).contains(me?.uid.orEmpty()) || (amTeacher && m.toRole == "teacher") }
        val byThread = LinkedHashMap<String, MutableList<TeacherMessage>>()
        mine.forEach { m -> byThread.getOrPut(m.threadId.ifEmpty { m.id }) { ArrayList() }.add(m) }
        val threads = byThread.entries.sortedByDescending { it.value.last().sentAt }.map { (threadId, list) ->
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
                whenLine = whenLine(last.sentAt),
                uid = other?.fromUid.orEmpty(),
                email = other?.fromEmail.orEmpty()
            )
        }
        // القايمة: كل الحسابات للمعلم. اللي بينه وبينه محادثة بيظهر بآخر كلام فيها ووقته، واللي مفيش
        // بينه وبينه حاجة بيظهر باسمه بس — عشان يبقى يقدر يبعت لأي حد من غير ما يدور عليه.
        // The list: every account for a teacher. One with a conversation shows its last line and its
        // time; one without shows just a name, so anyone can be written to without hunting for them.
        val known = threads.map { it.uid }.filter { it.isNotBlank() }.toSet()
        val everyone = if (amTeacher) {
            threads + students.filter { it.uid !in known }.map {
                MessageRowUi(
                    threadId = "",
                    title = it.name,
                    preview = "",
                    unread = false,
                    whenLine = "",
                    uid = it.uid,
                    email = it.email
                )
            }
        } else threads
        // البحث بيظهر لما القايمة تبقى طويلة، وبيدور في الاسم بس.
        // The search shows once the list is long, and it looks through names only.
        uiState.canSearch = everyone.size > SEARCH_AFTER
        val query = uiState.search.trim()
        uiState.rows =
            if (query.isEmpty()) everyone else everyone.filter { it.title.contains(query, ignoreCase = true) }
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
            lifecycleScope.launch { SubmissionService.backend.markMessageRead(m.id) }
        }
    }

    /** محادثة جديدة مع شخص بعينه، وعنوانها اسمه. / A new conversation with one person, titled with their name. */
    private fun openNewWith(name: String, uid: String = "", email: String = "") {
        uiState.openThreadId = ""
        uiState.openTitle = name.ifBlank { uiState.newThreadTitle }
        uiState.bubbles = emptyList()
        pick(uid, email, name)
    }

    /**
     * الطرف التاني في المحادثة المفتوحة: المستلم، واللي المكالمة بترن عليه.
     * The other side of the open conversation: the recipient, and the person a call rings.
     */
    private fun pick(uid: String, email: String, name: String) {
        pickedUid = uid
        pickedEmail = email
        otherUid = uid
        otherName = name
        uiState.canCall = uid.isNotBlank()
        uiState.callHint = if (uid.isNotBlank()) getString(R.string.msg_call_hint, name) else ""
        uiState.stuckCall = false
    }

    private fun openThread(threadId: String) {
        uiState.openThreadId = threadId
        val myUid = me?.uid.orEmpty()
        // الطرف التاني في المحادثة: صاحب آخر رسالة مش مني.
        // The other side of the conversation: whoever wrote the last message that is not mine.
        val other = all.filter { it.threadId.ifEmpty { it.id } == threadId }.lastOrNull { it.fromUid != myUid }
        pick(
            other?.fromUid.orEmpty(),
            other?.fromEmail.orEmpty(),
            other?.fromName?.ifBlank { other.fromEmail }.orEmpty()
        )
        renderThread(threadId)
    }

    /**
     * كل الحسابات: بيتقروا من الدليل مرة كل عشر دقايق، وفشل القراءة مش خطأ في الشاشة — القايمة بتشتغل
     * بالمحادثات اللي موجودة، والحسابات بتظهر لما القراءة تنجح.
     * Every account: read from the directory once every ten minutes, and a failed read is not an error
     * on the screen — the list works with the conversations there are, and the accounts appear when the
     * read succeeds.
     */
    private fun loadStudents(user: SignedInUser) {
        if (loadingStudents) return
        loadingStudents = true
        lifecycleScope.launch {
            val r = PeopleDirectory.load(user)
            loadingStudents = false
            if (isFinishing || isDestroyed) return@launch
            r.fold({ people ->
                students = people
                renderList()
            }, { })
        }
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
        val toUid = other?.fromUid ?: pickedUid
        val toEmail = other?.fromEmail ?: pickedEmail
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
        lifecycleScope.launch {
            val r = SubmissionService.backend.sendMessage(message)
            if (isFinishing || isDestroyed) return@launch
            r.fold({ sentThread ->
                uiState.reply = ""
                uiState.openThreadId = sentThread
                uiState.status = getString(R.string.msg_sent)
                renderThread(sentThread)
            }, { uiState.status = getString(R.string.msg_send_failed, com.maat.legal.lessons.failureCode(it)) })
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

        override fun onOpenStudent(uid: String, name: String) {
            val person = students.firstOrNull { it.uid == uid }
            openNewWith(name, uid, person?.email.orEmpty())
        }

        override fun onBack() {
            uiState.openThreadId = null
            uiState.bubbles = emptyList()
            uiState.reply = ""
            uiState.status = ""
            // رجعنا للقايمة: مفيش طرف تاني مفتوح، فمفيش مكالمة ولا مستلم محفوظ.
            // Back on the list: no open conversation, so no call and no remembered recipient.
            pick("", "", "")
            renderList()
        }

        /**
         * «مراسلة المدرس» بقيت بتفتح قايمة المعلمين، والطالب بيختار بالاسم: باب واحد واضح، والمحادثة
         * اللي بتتفتح من القايمة فيها زرار المكالمة لأن الشخص بقى معروف. المحادثات القديمة اللي كانت
         * على صندوق المعلمين فضلت زي ما هي في القايمة، والرد فيها لسه بيروح للصندوق.
         *
         * "Message the teacher" now opens the teachers list and the student picks by name: one clear
         * door, and a conversation opened from the list carries the call button because the person is
         * known. Old conversations that went to the teachers' inbox stay as they are in the list, and
         * a reply in one still goes to the inbox.
         */
        override fun onNewMessage() {
            startActivity(TeachersActivity.intent(this@MessagesActivity))
        }
        override fun onReplyChange(text: String) { uiState.reply = text }
        override fun onSend() = send()

        override fun onSearchChange(text: String) {
            uiState.search = text
            renderList()
        }

        /**
         * مكالمة صوتية من جوه المحادثة: نفس الطريق اللي في شاشة الزمايل — نداء على /call/start،
         * وبعدها شاشة المتصل، والأخطاء بالعربي اللي الـWorker بعته.
         * A voice call from inside the conversation: the same road as the classmates screen — a call
         * to /call/start, then the caller's screen, and failures in the Worker's own Arabic.
         */
        override fun onCall() {
            val uid = otherUid
            if (uid.isBlank()) return
            val name = otherName.ifBlank { getString(R.string.msg_unknown_sender) }
            uiState.status = getString(R.string.contacts_call_starting, name)
            CallApi.startWithAccount(uid) { result ->
                runOnUiThread {
                    result.fold(
                        onSuccess = { started ->
                            startActivity(
                                CallStart.screen(
                                    this@MessagesActivity,
                                    started.callId,
                                    started.calleeName.ifBlank { name },
                                    started.turn,
                                    uid
                                )
                            )
                        },
                        onFailure = { error ->
                            uiState.status = CallStart.message(this@MessagesActivity, error)
                            // الـWorker رد إن فيه مكالمة شغالة: زرار بيفتحها عشان تتقفل، وإلا الرسالة
                            // لوحدها مالهاش سكة.
                            // The Worker answered that a call is running: a button opens it so it can
                            // end, otherwise the message alone has no way out.
                            uiState.stuckCall = CallStart.isStuck(this@MessagesActivity, error)
                        }
                    )
                }
            }
        }

        /** المكالمة المعلّقة: بيفتحها بمعرّفها من آخر مكالمة اتعملت على الجهاز. */
        /** The stuck call: opens it by the id of the last call this device made. */
        override fun onOpenCall() {
            val last = CallLog.last(this@MessagesActivity) ?: return
            startActivity(
                android.content.Intent(this@MessagesActivity, CallActivity::class.java)
                    .putExtra(CallNotifications.EXTRA_CALL_ID, last.callId)
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
    }

    companion object {
        internal const val EXTRA_TO_UID = "to_uid"
        internal const val EXTRA_TO_NAME = "to_name"
        internal const val EXTRA_TO_EMAIL = "to_email"

        /** عدد الصفوف اللي بعده القايمة بتبقى طويلة ويظهر فيها البحث. */
        /** The number of rows after which the list is long and the search shows. */
        internal const val SEARCH_AFTER = 8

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
