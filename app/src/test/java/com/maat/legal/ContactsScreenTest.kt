package com.maat.legal

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.calls.CallApi
import com.maat.legal.calls.CallFailure
import com.maat.legal.calls.CallStart
import com.maat.legal.data.SettingsStore
import com.maat.legal.lessons.Connection
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.StudentCard
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.ContactsActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * دليل وعلاقات في الذاكرة، بنفس اللي السحابة بترجّ عه: دليل، وطلبات، وصداقات، ومتابعة.
 * A directory and relations in memory, the same shape the cloud returns: cards, requests,
 * friendships and follows.
 */
class ContactsFake(user: SignedInUser?) : FakeBackend(user) {
    val cards = arrayListOf(
        StudentCard("s1", "منى", "الحقوق", "جامعة القاهرة"),
        StudentCard("s2", "أحمد سيد", "الحقوق", "جامعة القاهرة"),
        StudentCard("s3", "سارة محمد", "الحقوق", "جامعة عين شمس"),
        StudentCard("s4", "خالد فؤاد", "الحقوق", "جامعة الإسكندرية"),
        StudentCard("s5", "هدى كمال", "الحقوق", "جامعة القاهرة")
    )
    val relations = arrayListOf(
        // طلب من أحمد ليّا، وصداقة قائمة مع سارة.
        // A request from Ahmed to me, and a standing friendship with Sara.
        Connection("c1", "s1", "s2", Connection.PENDING, "s2", 1_800_000_000_000L),
        Connection("c2", "s1", "s3", Connection.FRIENDS, "s1", 1_700_000_000_000L)
    )
    val follows = linkedSetOf("s5")
    val requests = ArrayList<String>()
    val accepted = ArrayList<String>()
    val rejected = ArrayList<String>()
    val followed = ArrayList<String>()
    val unfollowed = ArrayList<String>()
    val published = ArrayList<String>()
    val removed = ArrayList<String>()

    private var connectionsListener: ((Result<List<Connection>>) -> Unit)? = null
    private var followingListener: ((Result<Set<String>>) -> Unit)? = null

    private fun push() {
        connectionsListener?.invoke(Result.success(relations.toList()))
        followingListener?.invoke(Result.success(follows.toSet()))
    }

    override fun listDirectory(done: (Result<List<StudentCard>>) -> Unit) =done(Result.success(cards.toList()))

    override fun watchMyConnections(uid: String, onData: (Result<List<Connection>>) -> Unit):() -> Unit {
        connectionsListener = onData
        onData(Result.success(relations.toList()))
        return { connectionsListener = null }
    }

    override fun watchFollowing(uid: String, onData: (Result<Set<String>>) -> Unit): () -> Unit {
        followingListener = onData
        onData(Result.success(follows.toSet()))
        return { followingListener = null }
    }

    override fun sendFriendRequest(fromUid: String, toUid: String, done: (Result<Unit>) -> Unit) {
        requests.add(toUid)
        relations.add(Connection("c-" + toUid, minOf(fromUid, toUid), maxOf(fromUid, toUid), Connection.PENDING, fromUid, 1_800_000_000_000L))
        push()
        done(Result.success(Unit))
    }

    override fun respondToConnection(id: String, accept: Boolean, done: (Result<Unit>) -> Unit) {
        val i = relations.indexOfFirst { it.id == id }
        if (i >= 0) {
            val c = relations[i]
            if (accept) { accepted.add(c.otherThan("s1")); relations[i] = c.copy(status =Connection.FRIENDS) }
            else { rejected.add(c.otherThan("s1")); relations.removeAt(i) }
        }
        push()
        done(Result.success(Unit))
    }

    override fun setFollowing(uid: String, target: String, follow: Boolean, done:(Result<Unit>) -> Unit) {
        if (follow) { followed.add(target); follows.add(target) } else { unfollowed.add(target); follows.remove(target) }
        push()
        done(Result.success(Unit))
    }

    /** الكلية والجامعة اللي اتنشر بيهم الكارت. / The faculty and the university the card went up with. */
    val publishedFaculty = ArrayList<String>()
    val publishedUniversity = ArrayList<String>()

    override fun publishDirectoryCard(user: SignedInUser, faculty: String, university: String, done: (Result<Unit>) -> Unit) {
        published.add(user.uid)
        publishedFaculty.add(faculty)
        publishedUniversity.add(university)
        done(Result.success(Unit))
    }

    /** لما يبقى true، قراءة مستند الحساب بترجع فشل زي ما بيحصل من غير شبكة. */
    var accountFails = false

    override fun fetchAccount(user: SignedInUser, done: (Result<com.maat.legal.lessons.AccountState>) -> Unit) {
        if (accountFails) done(Result.failure(IllegalStateException("offline"))) else super.fetchAccount(user, done)
    }

    override fun removeDirectoryCard(uid: String, done: (Result<Unit>) -> Unit) {
        removed.add(uid)
        done(Result.success(Unit))
    }
}

/**
 * قسم تواصل المعلمين: طلب الصداقة بيتقبل أو بيترفض لصاحبه، والبحث بيرشّح، والمتابعة بتتقفل من كارت
 * صاحبها، والدليل بقى دليل معلمين: المعلم بس هو اللي بينشر كارت وبيشوف السويتش.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class ContactsScreenTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val me = SignedInUser("s1", "s@example.com", "منى")
    private val fake = ContactsFake(me)

    init {
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
        // كل اختبار بيبدأ والدليل مقفول، زي المستخدم الجديد.
        // Every test starts with the directory off, the way a new user has it.
        SettingsStore.setListedInDirectory(ctx, false)
        SubmissionService.backend = fake
    }

    @get:org.junit.Rule val compose = createAndroidComposeRule<ContactsActivity>()

    @After fun tearDown() {
        CallApi.startOverride = null
        SubmissionService.backend = FirebaseSubmissionBackend()
        SettingsStore.setListedInDirectory(ctx, false)
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun theIncomingRequestIsAcceptedForTheStudentWhoSentIt() {
        compose.onNodeWithTag("contact_request_0").assertExists()
        compose.onNodeWithTag("contact_accept_0").performClick()
        assertEquals("one acceptance", 1, fake.accepted.size)
        assertEquals("accepted the student who asked", "s2", fake.accepted.single())
        // بعد القبول بقى صديق، فبيظهر في «أصدقائي» ومش في طلبات تانية.
        // After accepting he is a friend, so he is under friends and no longer a request.
        compose.onNodeWithTag("contact_friend_1").assertExists()
    }

    @Test fun theRequestIsRejectedForTheStudentWhoSentIt() {
        compose.onNodeWithTag("contact_reject_0").performClick()
        assertEquals("rejected the student who asked", listOf("s2"), fake.rejected)
        assertTrue("nothing was accepted", fake.accepted.isEmpty())
    }

    @Test fun aFriendIsNotListedAgainUnderFollowing() {
        // سارة صديقة ومتابَعة، وبتظهر في «أصدقائي» مرة واحدة بس.
        // Sara is a friend and followed; she appears once, under friends only.
        compose.onNodeWithTag("contact_friend_0").assertExists()
        compose.onNodeWithTag("contact_following_0").assertExists()
        // اللي في «بتتابعهم» هي هدى، مش سارة.
        // The one under following is Huda, not Sara.
        assertEquals("s5", compose.activity.uiState.following.single().uid)
    }

    @Test fun theFollowEndsFromItsOwnCard() {
        compose.onNodeWithTag("contact_unfollow_0").performScrollTo().performClick()
        assertEquals("unfollowed the person whose card holds the button", listOf("s5"), fake.unfollowed)
        assertFalse("she is no longer followed", "s5" in fake.follows)
    }

    @Test fun theSearchRowSendsAMessageAndOffersNothingElse() {
        // كل صف في دليل المعلمين فيه «مراسلة» بس: مفيش طلب صداقة ولا متابعة.
        // Every row in the teachers' directory has "message" only: no friend request, no follow.
        compose.onNodeWithTag("contact_message_0").assertExists()
        compose.onNodeWithTag("contact_add_0").assertDoesNotExist()
        compose.onNodeWithTag("contact_follow_0").assertDoesNotExist()
        // والنقر بيفتح محادثة، مش بيبعت طلب صداقة.
        // The click opens a conversation; it sends no friend request.
        compose.onNodeWithTag("contact_message_0").performScrollTo().performClick()
        val started = org.robolectric.Shadows.shadowOf(compose.activity).nextStartedActivity
        assertEquals(
            "the conversation opened for the teacher in that row",
            com.maat.legal.ui.MessagesActivity::class.java.name,
            started?.component?.className
        )
        assertTrue("no friend request went out", fake.requests.isEmpty())
    }

    @Test fun aStudentPublishesNoCardAndHasNoSwitch() {
        // الدكتور قرر إن الدليل دليل معلمين: الطالب مابينشرش كارت، وكرته القديمة بتتشال أول ما يفتح،
        // ومفيش سويتش ظهور في شاشته.
        // The doctor decided the directory is a teachers' directory: a student publishes no card, an
        // old card is removed on open, and there is no listing switch on their screen.
        assertTrue("a student published nothing", fake.published.isEmpty())
        assertEquals("the old student card came down", listOf("s1"), fake.removed)
        compose.onNodeWithTag("contact_listed").assertDoesNotExist()
    }

    @Test fun theSearchNarrowsTheResults() {
        // البحث بالكلية بيسيب اللي في الإسكندرية بس.
        // Searching by faculty leaves only the Alexandria student.
        compose.onNodeWithTag("contact_search").performTextReplacement("الإسكندرية")
        assertEquals("one match", 1, compose.activity.uiState.results.size)
        assertEquals("s4", compose.activity.uiState.results.single().uid)
        // والبحث باسم صديقة ما بيرجّ عش حد، لأنها أصلًا في «أصدقائي».
        // Searching for a friend returns nobody, because she is already under friends.
        compose.onNodeWithTag("contact_search").performTextReplacement("سارة")
        assertTrue("a friend is not a search result", compose.activity.uiState.results.isEmpty())
        compose.onNodeWithTag("contact_empty").assertExists()
    }

    @Test fun theTeacherCardGoesUpFromTheCacheWhenTheDocumentCannotBeRead() {
        // معلم من غير شبكة: الكارت بيطلع من كاش مستند الحساب اللي على الجهاز، زي ما كان قبل كده.
        // A teacher with no network: the card goes up from the account document's cache on the device,
        // the way it used to.
        com.maat.legal.lessons.Accounts.store(
            ctx,
            me,
            com.maat.legal.lessons.AccountState(
                suspended = false, approvedTeacher = true, requestStatus = null, admin = false,
                gender = "male", name = "منى", email = "s@example.com", birthdate = "", blind = "",
                governorate = "الجيزة", university = "جامعة القاهرة", faculty = "كلية الحقوق"
            )
        )
        fake.accountFails = true
        compose.activityRule.scenario.recreate()
        assertEquals("الكارت اتنشر من الكاش", listOf("s1"), fake.published)
        assertEquals("بالجامعة اللي في الكاش", listOf("جامعة القاهرة"), fake.publishedUniversity)
        assertEquals("وبالكلية اللي في الكاش", listOf("كلية الحقوق"), fake.publishedFaculty)
    }

    @Test fun theTeacherCardCarriesTheAccountsPlaceNotTheDevices() {
        // كارت المعلم بيتنشر بمكان الدراسة اللي على مستند حسابه في السحابة، مش اللي على مخزن الجهاز
        // اللي ممكن يكون فيه مكان حساب تاني.
        // The teacher's card is published with the study place on the account document in the cloud,
        // not the one in the device store, which may hold another account's place.
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit()
            .putBoolean("teacher_s@example.com", true).commit()
        ctx.getSharedPreferences("maat_user_settings", Context.MODE_PRIVATE).edit()
            .putString("governorate", "القاهرة")
            .putString("university", "جامعة عين شمس")
            .putString("faculty", "كلية الحقوق")
            .commit()
        fake.accountState = com.maat.legal.lessons.AccountState(
            suspended = false, approvedTeacher = false, requestStatus = null, admin = false,
            gender = "male", name = "منى", email = "s@example.com", birthdate = "", blind = "",
            governorate = "الجيزة", university = "جامعة القاهرة", faculty = "كلية الحقوق"
        )
        compose.activityRule.scenario.recreate()
        // الكارت بيطلع أول ما الشاشة تفتح بمكان الكاش (فاضي هنا)، وبعد قراءة المستند بيتحدّث بمكانه،
        // فالمهم إن آخر مكان اتنشر هو مكان المستند، وإن مكان الجهاز ماتنشرش ولا مرة.
        // The card goes up at open with the cached place (empty here), then it is updated with the
        // document's place once the document is read, so what matters is that the last published place is
        // the document's and that the device's place was never published at all.
        assertTrue("الكارت اتنشر", fake.published.isNotEmpty())
        assertEquals("الجامعة من المستند", "جامعة القاهرة", fake.publishedUniversity.last())
        assertEquals("والكلية من المستند", "كلية الحقوق", fake.publishedFaculty.last())
        assertFalse("ومكان الجهاز ماتنشرش", fake.publishedUniversity.contains("جامعة عين شمس"))
    }

    @Test fun theTeacherCardGoesUpOnOpenAndComesDownFromTheSwitch() {
        // المعلم هو الوحيد اللي ليه كارت وسويتش. الدور بيتقري من الكاش عند الفتح، فبنحطه وبعيد الفتح.
        // A teacher is the only one with a card and a switch. The role is read from the cache at open,
        // so the test sets it and reopens the screen.
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit()
            .putBoolean("teacher_s@example.com", true).commit()
        // إجابة الباك-إند في التست فاضية من الدور، ولو المزامنة نجحت هتكتبها على الكاش وتمسح «معلم»،
        // فسويتش الكارت (اللي بيمسح الكارت للمعلم بس) هيرجع من غير ما يمسح حاجة. بنسيبها تفشل زي
        // التست اللي قبله، عشان الدور يتقري من الكاش زي ما التعليق فوق بيقول.
        // The test backend's answer carries no role, and a successful sync would write it onto the cache
        // and wipe "teacher", so the card's switch (which removes the card for a teacher only) would
        // return without removing anything. It fails instead, as in the test above, so the role is read
        // from the cache as the comment above says.
        fake.accountFails = true
        compose.activityRule.scenario.recreate()
        assertEquals("the teacher card went up on open", listOf("s1"), fake.published)
        compose.onNodeWithTag("contact_listed").assertExists()

        // بنصفّر المسجّل بعد الفتح عشان نشوف أثر السويتش لوحده.
        // The record is cleared after the open so the switch's own effect is visible.
        fake.removed.clear()
        compose.onNodeWithTag("contact_listed").performClick()
        assertEquals("my card came down", listOf("s1"), fake.removed)
        assertFalse(SettingsStore.listedInDirectory(ctx))
    }

    // ------------------------------------------------------------ المكالمة

    @Test fun aFriendCardOffersACall() {
        compose.onNodeWithTag("contact_friend_call_0").assertExists()
        // الوصف بيقول الزرار بيعمل إيه ولمين، فالقارئ بيفرّق بين «اتصل» و«أرسل رسالة».
        // The description says what the button does and to whom, so a reader can tell the call from
        // the message.
        compose.onNodeWithContentDescription(
            compose.activity.getString(R.string.contacts_call) + ": سارة محمد"
        ).assertExists()
    }

    @Test fun aTeacherRowOffersACallAndARequestDoesNot() {
        // صف دليل المعلمين فيه مكالمة ومراسلة، والطلب واللي بتتابعهم مفيش فيهم مكالمة.
        // A teachers' directory row has a call and a message; a request and a followed person have
        // no call.
        compose.onNodeWithTag("contact_call_0").assertExists()
        compose.onNodeWithTag("contact_request_call_0").assertDoesNotExist()
        compose.onNodeWithTag("contact_following_call_0").assertDoesNotExist()
    }

    @Test fun theCallStartsOnTheWorkerAndOpensTheCallerScreen() {
        CallApi.startOverride = { Result.success(CallStart("call-7", "سارة محمد")) }
        compose.onNodeWithTag("contact_friend_call_0").performScrollTo().performClick()
        val started = org.robolectric.Shadows.shadowOf(compose.activity).nextStartedActivity
        assertEquals(
            "the caller's screen opened",
            com.maat.legal.ui.CallActivity::class.java.name,
            started?.component?.className
        )
        assertEquals("it opens as the caller", true, started?.getBooleanExtra(com.maat.legal.ui.CallActivity.EXTRA_AS_CALLER, false))
        assertEquals("with the call the worker started", "call-7", started?.getStringExtra(com.maat.legal.calls.CallNotifications.EXTRA_CALL_ID))
        assertEquals("and the name being rung", "سارة محمد", started?.getStringExtra(com.maat.legal.ui.CallActivity.EXTRA_CALLEE_NAME))
    }

    @Test fun aBusyCallIsSaidInTheWorkersOwnWords() {
        val line = "فيه مكالمة شغالة بالفعل. اقفلها وجرّب تاني."
        CallApi.startOverride = { Result.failure(CallFailure("conflict", line)) }
        compose.onNodeWithTag("contact_friend_call_0").performScrollTo().performClick()
        assertEquals("the worker's own Arabic line is what is read", line, compose.activity.uiState.status)
        assertNull("no screen opened for a call that did not start", org.robolectric.Shadows.shadowOf(compose.activity).nextStartedActivity)
    }

    @Test fun aCallThatCannotStartSaysWhy() {
        // من غير رسالة من السيرفر (الشبكة وقعت): السبب بكود قصير بدل رسالة عامة.
        // With no line from the server (the network dropped): the reason in a short code.
        CallApi.startOverride = { Result.failure(java.net.UnknownHostException("offline")) }
        compose.onNodeWithTag("contact_friend_call_0").performScrollTo().performClick()
        assertEquals(compose.activity.getString(R.string.call_start_offline, "net_dns"), compose.activity.uiState.status)

        // عطل مش إنترنت مابيتقالش «مفيش إنترنت»: بيتقال بكوده.
        // A fault that is not the internet is never called "no internet": it is said by its code.
        CallApi.startOverride = { Result.failure(android.os.NetworkOnMainThreadException()) }
        compose.onNodeWithTag("contact_friend_call_0").performScrollTo().performClick()
        assertEquals(compose.activity.getString(R.string.call_start_failed, "net_main"), compose.activity.uiState.status)

        CallApi.startOverride = { Result.failure(CallFailure("callee_unreachable", "")) }
        compose.onNodeWithTag("contact_friend_call_0").performScrollTo().performClick()
        assertEquals(
            compose.activity.getString(R.string.call_start_failed, "callee_unreachable"),
            compose.activity.uiState.status
        )
    }
}
