package com.maat.legal.ui

import android.os.Bundle
import com.maat.legal.R
import com.maat.legal.calls.CallApi
import com.maat.legal.calls.CallNotifications
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.Connection
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.StudentCard
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.compose.ContactsActions
import com.maat.legal.ui.compose.ContactsScreen
import com.maat.legal.ui.compose.ContactsUiState
import com.maat.legal.ui.compose.PersonRowUi

/**
 * قسم تواصل الطلاب: زمايله، وطلب صداقة، وقبول أو رفض، ومتابعة. الاسم والكلية بس هما اللي بيبانوا
 * لغير صاحب الحساب؛ مفيش بريد ولا بيانات تانية.
 */
class ContactsActivity : BaseActivity() {

    internal lateinit var uiState: ContactsUiState
    internal lateinit var actions: ContactsActions

    private var me: SignedInUser? = null
    private var directory: List<StudentCard> = emptyList()
    private var connections: List<Connection> = emptyList()
    private var following: Set<String> = emptySet()
    private var stopConnections: (() -> Unit)? = null
    private var stopFollowing: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.contacts_title)
        uiState = ContactsUiState(
            requestsHeading = getString(R.string.contacts_requests),
            friendsHeading = getString(R.string.contacts_friends),
            followingHeading = getString(R.string.contacts_following),
            directoryHeading = getString(R.string.contacts_directory),
            emptyLine = getString(R.string.contacts_empty),
            searchHint = getString(R.string.contacts_search_hint),
            acceptLabel = getString(R.string.contacts_accept),
            rejectLabel = getString(R.string.contacts_reject),
            addLabel = getString(R.string.contacts_add),
            followLabel = getString(R.string.contacts_follow),
            unfollowLabel = getString(R.string.contacts_unfollow),
            listedLabel = getString(R.string.contacts_listed),
            listedHint = getString(R.string.contacts_listed_hint),
            listedOnLabel = getString(R.string.contacts_listed_on),
            messageLabel = getString(R.string.contacts_message),
            callLabel = getString(R.string.contacts_call),
            listedOffLabel = getString(R.string.contacts_listed_off),
            emptyNoSearch = getString(R.string.contacts_empty_all),
            // الدور من الكاش المحفوظ عند تسجيل الدخول؛ الشاشة بتفتح بيه أدوات المعلم.
            // The role comes from the cache saved at sign-in; the screen opens a teacher's tools with it.
            isTeacher = com.maat.legal.lessons.Accounts.isTeacher(this, SubmissionService.backend.currentUser()?.email),
            // نفس السؤال اللي فوق: سويتش الدليل للمعلمين بس.
            // The same question as above: the directory switch is for teachers only.
            showListed = com.maat.legal.lessons.Accounts.isTeacher(this, SubmissionService.backend.currentUser()?.email),
            fileLabel = getString(R.string.contacts_file),
            openCallLabel = getString(R.string.contacts_open_call),
            openCallHint = getString(R.string.contacts_open_call_hint)
        )
        actions = Actions()
        // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: backdrop, bar and content in a single composition.
        setScreenContent { ContactsScreen(uiState, actions) }
        val user = SubmissionService.backend.currentUser()
        me = user
        if (user == null) { uiState.status = getString(R.string.msg_signed_out); return }
        // الظهور في الدليل باختيار الطالب، والافتراضي مقفول: مفيش اسم بيتنشر من غير موافقته.
        // The directory listing is the student's own choice and off by default: no name is published
        // without their consent.
        // الدكتور قرر في ٢٩ إن الطلاب يبقوا ظاهرين لبعض: البطاقة بتتنشر تلقائيًا لكل حساب مسجل،
        // والاسم والكلية والجامعة بس. الاختيار الباقي للطالب هو قبول طلب الصداقة أو رفضه.
        // The doctor decided for v29 that students see each other: the card is published automatically
        // for every signed-in account, with the name, faculty and university only. The choice left to
        // a student is accepting or rejecting a friend request.
        // الدكتور قرر في ٣٢ إن الدليل يبقى دليل معلمين: المعلم هو اللي بينشر كارت (الاسم والكلية
        // والجامعة بس)، والطالب مابينشرش كارت، وكرته القديمة بتتشال أول ما يفتح النسخة دي. القواعد
        // مابتسمحش لأي حساب يكتب كارت غيره، فده الطريق الوحيد من غير تعديل قواعد.
        // The doctor decided for v32 that the directory is a teachers' directory: a teacher publishes
        // a card (name, faculty and university only), a student publishes none, and an old card is
        // removed the first time they open this version. The rules let no account write another
        // person's card, so this is the only way without a rules change.
        uiState.listed = uiState.showListed
        if (uiState.showListed) publishCard(user) else removeCard(user)
        stopConnections = SubmissionService.backend.watchMyConnections(user.uid) { r ->
            runOnUiThread { r.fold({ connections = it; render() }, { uiState.status =getString(R.string.contacts_load_failed, com.maat.legal.lessons.failureCode(it)) }) }
        }
        stopFollowing = SubmissionService.backend.watchFollowing(user.uid) { r ->
            runOnUiThread { r.fold({ following = it; render() }, { }) }
        }
        loadDirectory()
    }

    /**
     * بينشر بطاقتي: الاسم والكلية والجامعة بس.
     *
     * الكارت بيطلع الأول من كاش مستند الحساب اللي على الجهاز، فمعلم من غير شبكة لسه بينشر كارت زي
     * ما كان. وبعدها المستند بيتقرا، ولو كلية أو جامعة المستند مختلفة الكارت بيتحدّث بيها والكاش
     * بيتظبط عليها.
     *
     * Publishes my card: name, faculty and university only.
     *
     * The card goes up first from the account document's cache on the device, so a teacher with no
     * network still publishes a card the way it used to. Then the document is read, and when its
     * faculty or university differs the card is updated with them and the cache follows.
     */
    private fun publishCard(user: SignedInUser) {
        val cachedFaculty = com.maat.legal.lessons.Accounts.faculty(this, user.uid)
        val cachedUniversity = com.maat.legal.lessons.Accounts.university(this, user.uid)
        // الكارت بيطلع على طول مع فتح الشاشة، بمكان الدراسة اللي في كاش مستند الحساب — وفاضي لو الكاش
        // لسه مافيهوش حاجة، لأن الكارت اسمه الأول ومكانه بيتظبط بعد لحظة من قراءة المستند. الشرط القديم
        // كان بيخلّي المعلم اللي كاشه فاضي (أول فتح أو بعد مسح بيانات) من غير كارت خالص.
        // The card goes up as soon as the screen opens, with the study place in the account document's
        // cache — empty when the cache has nothing yet, because the card is the name first and its place
        // is corrected a moment later from the document. The old condition left a teacher whose cache was
        // empty (first open, or after clearing data) with no card at all.
        publish(user, cachedFaculty, cachedUniversity)
        SubmissionService.backend.fetchAccount(user) { r ->
            val account = r.getOrNull() ?: return@fetchAccount
            runOnUiThread {
                com.maat.legal.lessons.Accounts.store(this, user, account)
                if (account.faculty == cachedFaculty && account.university == cachedUniversity) {
                    return@runOnUiThread
                }
                publish(user, account.faculty, account.university)
            }
        }
    }

    /** بينشر الكارت بالكلية والجامعة دول. / Publishes the card with this faculty and university. */
    private fun publish(user: SignedInUser, faculty: String, university: String) {
        SubmissionService.backend.publishDirectoryCard(
            user,
            faculty = faculty,
            university = university
        ) { }
    }

    /**
     * بيشيل كارت الطالب لو كان اتنشر في النسخ القديمة، عشان الدليل مايفضلش فيه طلبة.
     * Removes a student's card if an older version published one, so the directory holds no students.
     */
    private fun removeCard(user: SignedInUser) {
        SubmissionService.backend.removeDirectoryCard(user.uid) { }
    }

    private fun loadDirectory() {
        SubmissionService.backend.listDirectory { r ->
            runOnUiThread {
                r.fold({ directory = it; render() }, { uiState.status =getString(R.string.contacts_load_failed, com.maat.legal.lessons.failureCode(it)) })
            }
        }
    }

    private fun card(uid: String): StudentCard? = directory.firstOrNull { it.uid == uid }

    private fun person(uid: String, tag: String): PersonRowUi {
        val c = card(uid)
        val name = c?.name?.takeIf { it.isNotBlank() } ?: getString(R.string.contacts_no_name)
        // «خريج» بيتقري بكلمة في لغة الواجهة بدل الكود المخزّن.
        // "Graduate" is read in the interface's language instead of the stored code.
        val uni = if (com.maat.legal.data.Universities.isGraduate(c?.university.orEmpty())) {
            getString(R.string.university_graduate)
        } else c?.university.orEmpty()
        val line = listOf(c?.faculty.orEmpty(), uni).filter { it.isNotBlank() }.joinToString(" · ")
        return PersonRowUi(uid = uid, name = name, line = line, tag = tag)
    }

    /** بيرتّب اللي الشاشة بتعرضه من العلاقات والدليل. / Builds what the screen shows from the relations and the directory. */
    private fun render() {
        val myUid = me?.uid.orEmpty()
        uiState.requests = connections
            .filter { it.status == Connection.PENDING && it.requestedBy != myUid }
            .map { person(it.otherThan(myUid), "request") }
        uiState.friends = connections
            .filter { it.status == Connection.FRIENDS }
            .map { person(it.otherThan(myUid), "friend") }
        // الصديق مش بيتكرر في «بتتابعهم»: ظاهر في «أصدقائي» وخلاص.
        // A friend is not repeated under "following": they are already under friends.
        val friendUids = connections.filter { it.status == Connection.FRIENDS }.map { it.otherThan(myUid) }.toSet()
        uiState.following = following.filter { it !in friendUids }.map { person(it, "following") }
        uiState.results = results()
    }

    /** البحث: بالاسم أو الكلية، ومن غيري أنا ومن غير أصدقائي. / Search by name or faculty, minus me and my friends. */
    private fun results(): List<PersonRowUi> {
        val myUid = me?.uid.orEmpty()
        val q = uiState.search.trim()
        val friendUids = connections.filter { it.status == Connection.FRIENDS }.map { it.otherThan(myUid) }.toSet()
        val pending = connections.filter { it.status == Connection.PENDING }.map { it.otherThan(myUid) }.toSet()
        return directory
            .filter { it.uid != myUid && it.uid !in friendUids && it.uid !in pending }
            .filter { q.isEmpty() || it.name.contains(q, true) || it.faculty.contains(q, true) || it.university.contains(q, true) }
            .sortedBy { it.name }
            .map { person(it.uid, "result") }
    }

    private inner class Actions : ContactsActions {
        override fun onSearchChange(text: String) {
            uiState.search = text
            uiState.results = results()
        }

        override fun onAccept(uid: String) {
            val c = connections.firstOrNull { it.otherThan(me?.uid.orEmpty()) == uid &&it.status == Connection.PENDING } ?: return
            SubmissionService.backend.respondToConnection(c.id, true) { r ->
                runOnUiThread { uiState.status = getString(if (r.isSuccess) R.string.contacts_accepted else R.string.contacts_action_failed) }
            }
        }

        override fun onReject(uid: String) {
            val c = connections.firstOrNull { it.otherThan(me?.uid.orEmpty()) == uid &&it.status == Connection.PENDING } ?: return
            SubmissionService.backend.respondToConnection(c.id, false) { r ->
                runOnUiThread { uiState.status = getString(if (r.isSuccess) R.string.contacts_rejected else R.string.contacts_action_failed) }
            }
        }

        override fun onAddFriend(uid: String) {
            val user = me ?: return
            SubmissionService.backend.sendFriendRequest(user.uid, uid) { r ->
                runOnUiThread { uiState.status = getString(if (r.isSuccess) R.string.contacts_request_sent else R.string.contacts_action_failed) }
            }
        }

        override fun onFollow(uid: String) {
            val user = me ?: return
            SubmissionService.backend.setFollowing(user.uid, uid, true) { r ->
                runOnUiThread { uiState.status = getString(if (r.isSuccess) R.string.contacts_following_now else R.string.contacts_action_failed) }
            }
        }
        override fun onMessage(uid: String) {
            val card = card(uid)
            startActivity(
                com.maat.legal.ui.MessagesActivity.intentForStudent(
                    this@ContactsActivity,
                    uid,
                    card?.name.orEmpty(),
                    "" // البريد مش في الدليل، والرسالة بتوصل بالمعرّف.
                )
            )
        }

        /**
         * مكالمة: النداء على /call/start بالمعرّف، وبعدها شاشة المتصل بمعرّف المكالمة اللي رجع.
         * الأخطاء بتتقال بالعربي اللي الـWorker بعته، ومن غير رسالة بيتقال كود قصير.
         *
         * A call: `/call/start` with the id, then the caller's screen with the call id that came
         * back. Errors are said in the Worker's own Arabic line, or a short code without one.
         */
        override fun onCall(uid: String) {
            val card = card(uid)
            val name = card?.name?.takeIf { it.isNotBlank() } ?: getString(R.string.contacts_no_name)
            uiState.status = getString(R.string.contacts_call_starting, name)
            CallApi.startWithAccount(uid) { result ->
                runOnUiThread {
                    result.fold(
                        onSuccess = { started ->
                            openCallScreen(started.callId, started.calleeName.ifBlank { name }, started.turn)
                        },
                        onFailure = { error ->
                            uiState.status = callMessage(error)
                            // الـWorker رد إن فيه مكالمة شغالة: الرسالة لوحدها مالهاش سكة، فبنعرض
                            // زرار بيفتح آخر مكالمة اتعملت على الجهاز عشان تتقفل.
                            // The Worker answered that a call is running: the message alone has no way
                            // out, so a button opens the last call this device made so it can be ended.
                            uiState.stuckCall = isStuckCall(error)
                        }
                    )
                }
            }
        }

        /**
         * المكالمة المعلّقة: بيفتح شاشة المكالمة على آخر مكالمة محفوظة، والشاشة دي بتقرا حالتها من
         * المستند وبتعرض زرار إنهائها (أو بتقول إنها خلصت).
         *
         * The stuck call: opens the call screen on the last remembered call, and that screen reads its
         * state from the document and shows the button that ends it (or says it is over).
         */
        override fun onOpenCall() {
            val last = com.maat.legal.calls.CallLog.last(this@ContactsActivity) ?: return
            startActivity(
                android.content.Intent(this@ContactsActivity, CallActivity::class.java)
                    .putExtra(CallNotifications.EXTRA_CALL_ID, last.callId)
            )
        }

        override fun onOpenFile(uid: String) {
            val card = card(uid)
            // ملف الطالب ونتايجه للمعلم؛ البريد مش في الدليل، فالملف بيتفتح بالمعرّف والاسم.
            // The student's file and results for a teacher; the directory carries no address, so the
            // file opens by id and name.
            startActivity(android.content.Intent(this@ContactsActivity, com.maat.legal.ui.StudentFileActivity::class.java)
                .putExtra(com.maat.legal.ui.StudentFileActivity.EXTRA_UID, uid)
                .putExtra(com.maat.legal.ui.StudentFileActivity.EXTRA_NAME, card?.name.orEmpty()))
        }

        override fun onListedChange(listed: Boolean) {
            val user = me ?: return
            // الدليل دليل معلمين: الطالب مالوش سويتش، ولو النداء جه من مكان تاني مابيعملش حاجة.
            // The directory is a teachers' directory: a student has no switch, and a call from
            // anywhere else does nothing.
            if (!com.maat.legal.lessons.Accounts.isTeacher(this@ContactsActivity, user.email)) return
            uiState.listed = listed
            com.maat.legal.data.SettingsStore.setListedInDirectory(this@ContactsActivity, listed)
            if (listed) {
                publishCard(user)
                uiState.status = getString(R.string.contacts_listed_now)
            } else {
                SubmissionService.backend.removeDirectoryCard(user.uid) { }
                uiState.status = getString(R.string.contacts_unlisted_now)
            }
        }

        override fun onUnfollow(uid: String) {
            val user = me ?: return
            SubmissionService.backend.setFollowing(user.uid, uid, false) { r ->
                runOnUiThread { uiState.status = getString(if (r.isSuccess) R.string.contacts_unfollowed else R.string.contacts_action_failed) }
            }
        }
    }

    /** شاشة المتصل: نفس شاشة المكالمة في وضع صادر، بمعرّف المكالمة واسم اللي بيرن عليه. */
    /** The caller's screen: the same call screen in outgoing mode, with the id and the callee's name. */
    private fun openCallScreen(callId: String, calleeName: String, turn: com.maat.legal.calls.TurnConfig? = null) {
        val open = android.content.Intent(this, CallActivity::class.java)
            .putExtra(CallActivity.EXTRA_AS_CALLER, true)
            .putExtra(CallNotifications.EXTRA_CALL_ID, callId)
            .putExtra(CallActivity.EXTRA_CALLEE_NAME, calleeName)
        // خادم الترحيل بيروح لشاشة المتصل مع المكالمة، عشان الصوت يتبني من غير نداء تاني.
        // The relay server goes to the caller's screen with the call, so the audio builds without another call.
        if (turn != null) open.putExtra(CallActivity.EXTRA_TURN, com.maat.legal.calls.TurnConfig.toJson(turn))
        startActivity(open)
    }

    /**
     * المكالمة اللي ماتبدأتش بسبب مكالمة تانية شغالة: الـWorker بيرد بكود conflict، وساعتها بس
     * الزرار اللي بيفتح المكالمة المعلّقة بيبان — وبيبان لو الجهاز عارف آخر مكالمة عملها.
     *
     * The call that did not start because another call is running: the Worker answers with the code
     * conflict, and only then does the button that opens the stuck call appear — and only when this
     * device knows the last call it made.
     */
    internal fun isStuckCall(error: Throwable): Boolean {
        val failure = CallApi.classify(error)
        return failure.code == "conflict" && com.maat.legal.calls.CallLog.last(this) != null
    }

    /**
     * اللي المستخدم بيسمعه لما المكالمة ماتبدأش: رسالة الـWorker العربية زي ما هي، ولو مفيش رسالة
     * (الشبكة وقعت مثلًا) بنقول السبب بكود قصير.
     *
     * What the user hears when the call does not start: the Worker's own Arabic line, and when there
     * is no line at all (the network dropped, for instance) the reason in a short code.
     */
    internal fun callMessage(error: Throwable): String {
        val failure = CallApi.classify(error)
        if (failure.messageAr.isNotBlank()) return failure.messageAr
        return when {
            failure.code == "no_endpoint" -> getString(R.string.call_no_endpoint)
            failure.code == "no_token" -> getString(R.string.call_need_account)
            // «مفيش إنترنت» لعطل شبكة فعلًا بس (DNS أو مهلة أو اتصال)، ومعاها الكود.
            // "No internet" only for a real network fault (DNS, timeout, connect), with its code.
            failure.code in NETWORK_CODES -> getString(R.string.call_start_offline, failure.code)
            else -> getString(R.string.call_start_failed, failure.code)
        }
    }

    private companion object {
        val NETWORK_CODES = setOf("net_dns", "net_timeout", "net_connect")
    }

    override fun onDestroy() {
        try { stopConnections?.invoke() } catch (e: Throwable) { }
        try { stopFollowing?.invoke() } catch (e: Throwable) { }
        stopConnections = null
        stopFollowing = null
        super.onDestroy()
    }
}
