package com.maat.legal

import android.content.Intent
import android.widget.Button
import android.widget.TextView
import android.widget.EditText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import com.maat.legal.ui.LessonActivity
import com.maat.legal.ui.LessonStage
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.maat.legal.util.toArabicDigits

open class FakeBackend(var user: SignedInUser? = null) : SubmissionBackend {
    val docs = HashMap<String, MutableMap<String, Any>>()
    val writes = ArrayList<Map<String, Any>>()
    var failWrites = false
    override fun currentUser() = user
    /** لو مش null، الدخول بيرجع الفشل ده بدل ما ينجح، عشان الاختبار يشوف السطر اللي على الشاشة. */
    var signInFailure: Throwable? = null
    override fun signIn(email: String, password: String, done: (Result<SignedInUser>) -> Unit) {
        val bad = signInFailure
        if (bad != null) { user = null; done(Result.failure(bad)); return }
        user = SignedInUser("u-" + email, email); done(Result.success(user!!))
    }
    override fun signUp(email: String, password: String, done: (Result<SignedInUser>) -> Unit) = signIn(email, password, done)
    /** توكن جوجل اللي الشاشة بعتته، والحساب اللي رجع منه. */
    var googleToken: String? = null
    var googleUser = SignedInUser("u-google", "g@example.com", "حساب جوجل")
    override fun signInWithGoogle(idToken: String, done: (Result<SignedInUser>) -> Unit) {
        googleToken = idToken
        user = googleUser
        done(Result.success(googleUser))
    }
    override fun signOut() { user = null }
    override fun upsert(user: SignedInUser, lessonId: String, fields: Map<String, Any>, done:(Result<Unit>) -> Unit) {
        if (failWrites) return done(Result.failure(RuntimeException("x")))
        writes.add(fields)
        // نفس قرار الباك إند الحقيقي: الكتابة بتروح أحدث محاولة، وإلا لو المعلم صححها بتفتح محاولة جديدة.
        // The same decision as the real backend: a write lands on the newest attempt, and a graded one
        // opens a new attempt instead of being written again.
        val newest = SubmissionPayload.newestAttempt(user.uid, lessonId, docs.keys)
        val graded = docs[SubmissionPayload.docId(user.uid, lessonId, newest)]?.containsKey("gradedAt") == true
        val attempt = SubmissionPayload.targetAttempt(newest, graded)
        val d = docs.getOrPut(SubmissionPayload.docId(user.uid, lessonId, attempt)) {
            linkedMapOf<String, Any>("createdAt" to "TS")
        }
        d.putAll(fields); done(Result.success(Unit))
    }
    var verified = true
    var verificationSent = false
    override fun isEmailVerified() = verified
    var verificationSends = 0
    var failVerification = false
    override fun sendVerification(done: (Result<Unit>) -> Unit) {
        verificationSends++
        if (failVerification) return done(Result.failure(RuntimeException("smtp down")))
        verificationSent = true
        done(Result.success(Unit))
    }
    var verifiedAfterReload: Boolean? = null
    var reloads = 0
    override fun reloadUser(done: (Result<SignedInUser>) -> Unit) {
        reloads++
        verifiedAfterReload?.let { verified = it }
        val u = user ?: return done(Result.failure(IllegalStateException("no user")))
        done(Result.success(u))
    }

    override fun listSubmissions(done: (Result<List<SubmissionRow>>) -> Unit) {
        if (failWrites) return done(Result.failure(RuntimeException("x")))
        val rows = docs.map { (id, d) ->
            SubmissionRow(
                docId = id,
                userId = d["userId"] as? String ?: "",
                lessonId = d["lessonId"] as? String ?: "",
                email = d["email"] as? String ?: "",
                essay = d["essay"] as? String,
                note = d["feedback"] as? String,
                answers = (d["answers"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.map {
                    SubmittedAnswer(it["questionId"]?.toString().orEmpty(), it["question"]?.toString().orEmpty(), it["chosen"]?.toString().orEmpty())
                },
                essayScore = (d["essayScore"] as? Number)?.toInt()
            )
        }
        done(Result.success(rows))
    }

    override fun saveGrade(row: SubmissionRow, note: String, essayScore: Int?, teacherEmail:String, done: (Result<Unit>) -> Unit) {
        if (failWrites) return done(Result.failure(RuntimeException("x")))
        val d = docs.getOrPut(row.docId) { linkedMapOf("createdAt" to "TS") }
        d["feedback"] = note
        d["gradedBy"] = teacherEmail
        d["gradedAt"] = "TS"
        if (essayScore != null) d["essayScore"] = essayScore
        done(Result.success(Unit))
    }

    override fun fetch(user: SignedInUser, lessonId: String, done: (Result<RemoteSubmission?>) -> Unit) {
        val newest = SubmissionPayload.newestAttempt(user.uid, lessonId, docs.keys)
        val newestDoc = docs[SubmissionPayload.docId(user.uid, lessonId, newest)]
        // التعليق من آخر محاولة متصححة، والنص من أحدث محاولة.
        // The note from the newest graded attempt, the text from the newest one.
        val graded = docs.keys
            .filter {
                SubmissionPayload.attemptOf(user.uid, lessonId, it) > 0 &&
                    docs[it]?.containsKey("gradedAt") == true
            }
            .maxByOrNull { SubmissionPayload.attemptOf(user.uid, lessonId, it) }
            ?.let { docs[it] }
        done(
            Result.success(
                (graded ?: newestDoc)?.let {
                    RemoteSubmission(newestDoc?.get("essay") as? String, it["feedback"] as? String)
                }
            )
        )
    }

    // الباك إند بقى صارم: مفيش ميثود كتابة ليها ديفولت، والقراءة اللي مش متعملة بترجع فشل واضح.
    // الفيك ده بيعمل الاتنين، وبيرجّع نفس اللي كانت الديفولت بترجعه بالظبط، فمفيش اختبار بيتغير.
    // The backend is strict now: no write has a default, and a read that is not implemented comes
    // back as a clear failure. This fake implements both and returns exactly what the defaults used
    // to return, so no test changes behaviour.
    /** الاسم اللي اتكتب على الحساب، والنوع وتاريخ الميلاد وكفيف/مبصر اللي اتكتبوا على المستند. */
    var displayName: String? = null
    var savedProfile: List<String>? = null
    override fun setDisplayName(name: String, done: (Result<Unit>) -> Unit) {
        displayName = name
        done(Result.success(Unit))
    }
    /** المستند اللي اتبعت في آخر `registerUser`. / The document sent in the last `registerUser`. */
    var registered: SignedInUser? = null
    override fun registerUser(user: SignedInUser, done: (Result<Unit>) -> Unit) {
        registered = user
        done(Result.success(Unit))
    }
    override fun saveProfile(gender: String, birthdate: String, blind: String, done: (Result<Unit>) -> Unit) {
        savedProfile = listOf(gender, birthdate, blind)
        done(Result.success(Unit))
    }
    /** المحافظة والجامعة والكلية اللي اتكتبوا على المستند. */
    var savedPlace: List<String>? = null
    override fun saveStudyPlace(governorate: String, university: String, faculty: String, done: (Result<Unit>) -> Unit) {
        savedPlace = listOf(governorate, university, faculty)
        done(Result.success(Unit))
    }
    override suspend fun requestTeacher(user: SignedInUser): Result<Unit> = Result.success(Unit)
    override suspend fun sendMessage(m: TeacherMessage): Result<String> = Result.success(m.threadId.ifEmpty { m.id })
    override fun publishDirectoryCard(user: SignedInUser, faculty: String, university: String, done: (Result<Unit>) -> Unit) { done(Result.success(Unit)) }
    /** كروت المعلمين اللي اتبعتت: (المعرّف، البريد، الكلية). / The teacher cards sent: (id, address, faculty). */
    val teacherCards = mutableListOf<List<String>>()
    override fun publishTeacherCard(user: SignedInUser, faculty: String, done: (Result<Unit>) -> Unit) {
        teacherCards += listOf(user.uid, user.email, faculty)
        done(Result.success(Unit))
    }
    override fun removeDirectoryCard(uid: String, done: (Result<Unit>) -> Unit) { done(Result.success(Unit)) }
    override fun sendFriendRequest(fromUid: String, toUid: String, done: (Result<Unit>) -> Unit) { done(Result.success(Unit)) }
    override fun respondToConnection(id: String, accept: Boolean, done: (Result<Unit>) -> Unit) { done(Result.success(Unit)) }
    override fun setFollowing(followerUid: String, followeeUid: String, following: Boolean, done: (Result<Unit>) -> Unit) { done(Result.success(Unit)) }
    override suspend fun markMessageRead(id: String): Result<Unit> = Result.success(Unit)
    override fun adminDecide(req: TeacherRequest, approve: Boolean, adminEmail: String, lessons: List<String>, done: (Result<Unit>) -> Unit) { done(Result.success(Unit)) }
    override fun adminTeacherLessons(email: String, done: (Result<List<String>>) -> Unit) { done(Result.success(emptyList())) }
    override fun adminSetTeacherLessons(email: String, lessons: List<String>, done: (Result<Unit>) -> Unit) { done(Result.success(Unit)) }
    override fun adminSetSuspended(uid: String, suspended: Boolean, done: (Result<Unit>) -> Unit) { done(Result.success(Unit)) }
    override fun adminDeleteStudent(uid: String, email: String, done: (Result<Unit>) -> Unit) { done(Result.success(Unit)) }
    /** أكواد في الذاكرة بنفس شكل اللي في السحابة. / Codes in memory, the same shape as the cloud's. */
    val codes = mutableListOf(
        AccessCode("MAAT-AAAA-2222", AccessCode.TYPE_STUDENT, "جامعة القاهرة"),
        AccessCode("MAAT-BBBB-3333", AccessCode.TYPE_GRADUATE),
        AccessCode("MAAT-CCCC-4444", AccessCode.TYPE_STUDENT, "جامعة عين شمس", AccessCode.STATUS_USED, "u-old")
    )
    val codeWatchers = MutableStateFlow(codes.filter { it.status == AccessCode.STATUS_UNUSED })
    override suspend fun adminGenerateCodesFor(targets: List<CodeTarget>, adminEmail: String): Result<List<AccessCode>> {
        val made = targets.map { t ->
            val code = "MAAT-TEST-" + (codes.size + 1).toString().padStart(4, '0')
            val one = AccessCode(
                code, t.type,
                if (t.type == AccessCode.TYPE_STUDENT) t.university else "",
                AccessCode.STATUS_UNUSED, "", t.email
            )
            // زي الإنتاج: الكود بيتكتب في الفهرس بإيميل صاحبه، والفهرس بيتقري بالكود من غير دخول.
            // As in production: the code goes into the index with its owner's address, and the index
            // is read by the code without signing in.
            codeIndex[code] = t.email
            codes += one
            one
        }
        codeWatchers.value = codes.filter { it.status == AccessCode.STATUS_UNUSED }
        return Result.success(made)
    }
    override suspend fun adminFindByCode(code: String): Result<UserRow> {
        val email = codeIndex[code.trim().uppercase().replace(" ", "")]
        return if (email == null) Result.failure(IllegalStateException(AccessCode.NOT_FOUND))
        else Result.success(UserRow("u-" + email, email, "", false, null))
    }
    override fun watchAdminCodes(): Flow<Result<List<AccessCode>>> =
        codeWatchers.map { Result.success(it) }
    /** فهرس الأكواد: الكود → الإيميل، زي المستند العام اللي التطبيق بيقراه قبل الدخول. */
    val codeIndex = mutableMapOf(
        "MAAT-AAAA-2222" to "s@example.com",
        "MAAT-BBBB-3333" to "g@example.com"
    )
    override suspend fun resolveStudentCode(code: String): Result<String> {
        val clean = code.trim().uppercase().replace(" ", "")
        // زي الإنتاج: الشكل بالشُرَط ومن غيرها بيوصلوا لنفس الإيميل.
        // As in production: the form with the dashes and the one without reach the same address.
        val email = codeIndex[clean] ?: codeIndex[clean.replace("-", "")]
        if (email == null) return Result.failure(IllegalStateException(AccessCode.NOT_FOUND))
        return Result.success(email)
    }
    /** آخر بريد اتبعتله رابط إعادة التعيين. / The last address a reset link was sent to. */
    var resetSent: String? = null
    override fun sendPasswordReset(email: String, done: (Result<Unit>) -> Unit) {
        resetSent = email
        done(Result.success(Unit))
    }
    /** آخر كود اتحقق، عشان الاختبار يتأكد إن الشاشة بعتت الكود الصح. */
    var redeemed: String? = null
    override suspend fun redeemCode(code: String): Result<AccessCode> {
        val i = codes.indexOfFirst { it.code == code }
        if (i < 0) return Result.failure(IllegalStateException(AccessCode.NOT_FOUND))
        if (codes[i].status != AccessCode.STATUS_UNUSED) return Result.failure(IllegalStateException(AccessCode.USED))
        redeemed = code
        val used = codes[i].copy(status = AccessCode.STATUS_USED, usedBy = user?.uid.orEmpty())
        codes[i] = used
        return Result.success(used)
    }
    /** العدد اللي رجع من الترحيل. / The count the backfill returned. */
    var backfilled = 0
    override fun adminBackfillVerified(done: (Result<Int>) -> Unit) { done(Result.success(backfilled)) }
    override fun createAssignment(a: Assignment, teacherEmail: String, done: (Result<Unit>) -> Unit) { done(Result.success(Unit)) }
    override fun deleteAssignment(id: String, done: (Result<Unit>) -> Unit) { done(Result.success(Unit)) }
    override fun markAssignmentDone(a: Assignment, user: SignedInUser, done: (Result<Unit>) -> Unit) { done(Result.success(Unit)) }
    override fun saveUserSettings(user: SignedInUser, values: Map<String, Any>, done: (Result<Unit>) -> Unit) { done(Result.success(Unit)) }
    override fun deleteLecture(id: String, done: (Result<Unit>) -> Unit) { done(Result.success(Unit)) }
    override fun submitErrorReport(fields: Map<String, Any>, done: (Result<Unit>) -> Unit) { done(Result.success(Unit)) }

    override fun listMySubmissions(user: SignedInUser, done: (Result<List<SubmissionRow>>) -> Unit) { done(Result.success(emptyList())) }
    /** حالة مستند الحساب اللي الشاشة بتقراها؛ الاختبار بيغيّرها عشان الخمس قيم تبان. */
    var accountState: AccountState = AccountState(false, false, null)
    override fun fetchAccount(user: SignedInUser, done: (Result<AccountState>) -> Unit) { done(Result.success(accountState)) }
    override fun adminListUsers(done: (Result<List<UserRow>>) -> Unit) { done(Result.success(emptyList())) }
    override suspend fun adminListTeacherEmails(): Result<Set<String>> = Result.success(emptySet())
    override fun adminListRequests(done: (Result<List<TeacherRequest>>) -> Unit) { done(Result.success(emptyList())) }
    override fun listDirectory(done: (Result<List<StudentCard>>) -> Unit) { done(Result.success(emptyList())) }
    override fun listAssignments(done: (Result<List<Assignment>>) -> Unit) { done(Result.success(emptyList())) }
    override fun listMyAssignments(user: SignedInUser, done: (Result<List<Assignment>>) -> Unit) { done(Result.success(emptyList())) }
    override fun listMyDone(user: SignedInUser, done: (Result<Set<String>>) -> Unit) { done(Result.success(emptySet())) }
    override fun listAllDone(done: (Result<Set<String>>) -> Unit) { done(Result.success(emptySet())) }
    override fun getUserSettings(user: SignedInUser, done: (Result<Map<String, Any>?>) -> Unit) { done(Result.success(null)) }
    override fun listLectures(done: (Result<List<Lecture>>) -> Unit) { done(Result.success(emptyList())) }
}
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class LessonTest {

    /** الشاشة على كومبوز، والتست ده بيدوس على العنصر الحقيقي في الشجرة زي المستخدم. */
    /** The screen is on Compose, and this test presses the real element in the tree, as a user does. */
    @get:org.junit.Rule val compose = createEmptyComposeRule()

    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context> ()
    private lateinit var fake: FakeBackend
    private val me = SignedInUser("uid-1", "s@x.com")

    @Before fun setUp() {
        // قراءة الملخص بتشتغل على خيط خلفي: لو سابها التست في الهوا الشاشة بتفضل عندها شغل معلّق
        // وكل تست بعده بيفشل بـAppNotIdle. الخيط بيبقى فوري قبل ما أي شاشة تتفتح.
        // The summary read runs on a background thread: if a test leaves it in the air the screen
        // keeps pending work and every test after it fails with AppNotIdle. The dispatcher is made
        // immediate before any screen opens.
        com.maat.legal.ui.LessonViewModel.io = kotlinx.coroutines.Dispatchers.Unconfined
        SubmissionService.onlineOverride = false
        fake = FakeBackend()
        SubmissionService.backend = fake
        ctx.getSharedPreferences("maat_lessons", 0).edit().clear().apply()
        ctx.getSharedPreferences("maat_exams", 0).edit().clear().apply()
        // كاش الحساب بيتفضى كمان: توثيق حساب في تست مايتسرّبش لتست تاني.
        // The account cache is cleared too, so a verified flag set in one test never leaks into another.
        ctx.getSharedPreferences("maat_account", 0).edit().clear().apply()
    }

    /** Every lesson before the one under test, passed, so the order gate lets the screen open. */
    private fun unlock(uid: String) {
        for (l in LessonRepository.curriculum(ctx).flatMap { it.lessons }) {
            val id = l.lessonId ?: continue
            if (id == "ll-09-parties") break
            val st = ExamStore(ctx, uid, id)
            st.finished = true; st.total = 10; st.score = 10
        }
    }

    /** آخر شاشة اتفتحت، عشان اللي بعدها تقفلها: شاشتين شغالين في نفس الوقت بيدوّروا على نفس الوسم مرتين. */
    /** The last screen opened, so the next one closes it: two live screens match the same tag twice. */
    private var opened: LessonActivity? = null

    /**
     * كل شاشة اتفتحت في التست، بالـcontroller بتاعها، عشان @After يقفلها ويدمّرها فعلاً.
     * Every screen a test opened, with its controller, so @After can close it and really destroy it.
     */
    private val screens =
        ArrayList<org.robolectric.android.controller.ActivityController<out android.app.Activity>>()

    /**
     * شاشة بتتفتح وبتتسجّل، فماتفلتش من التنضيف. الـIntent اختياري لأن روبوتيكتر عنده نسختين:
     * `buildActivity(cls)` و`buildActivity(cls, intent)` — مفيش نسخة vararg.
     * A screen opened and registered, so cleanup cannot miss it. The intent is optional because
     * Robolectric has two overloads, `buildActivity(cls)` and `buildActivity(cls, intent)` — none takes
     * a vararg.
     */
    private fun <T : android.app.Activity> openScreen(
        cls: Class<T>,
        intent: android.content.Intent? = null
    ): T {
        val controller =
            if (intent == null) org.robolectric.Robolectric.buildActivity(cls)
            else org.robolectric.Robolectric.buildActivity(cls, intent)
        controller.setup()
        screens += controller
        return controller.get()
    }

    @org.junit.After fun closeScreens() {
        // الشاشات بتتقفل من الـcontroller مش بـfinish(): في روبوتيكتر finish() بتعلّم النشاط إنه خلص
        // بس مابتدمّرهوش، فالـviewModelScope بيفضل شغال ويرجع يحط شغل على الخيط الرئيسي بعد ما نضفنا
        // الطابور، والتست اللي بعده بيقع بـAppNotIdle بعد ٦٠ ثانية.
        // Screens are closed through their controller, not with finish(): in Robolectric finish() only
        // marks the activity finished and does not destroy it, so the viewModelScope keeps running and
        // puts work back on the main thread after we drained the queue, and the next test falls over
        // with AppNotIdle after 60 seconds.
        screens.forEach { controller ->
            runCatching { controller.pause() }
            runCatching { controller.stop() }
            runCatching { controller.destroy() }
        }
        screens.clear()
        opened = null
        // أي نافذة سايبها تست قبل كده بتتقفل، فالنافذة اللي بتتفتح بعدها هي اللي بتتلاقى.
        // Any window an earlier test left open is closed, so the next one opened is the one found.
        org.robolectric.shadows.ShadowDialog.getShownDialogs().forEach { if (it.isShowing) it.dismiss() }
        // الخيط لسه Unconfined هنا (الترجيع لـIO آخر سطر): أي قراءة أو كتابة بتبدأ من الإغلاق بتتنفذ
        // في نفس الخيط بدل ما تفضل شغالة على المجموعة وترجع بعد التنضيف.
        // The dispatcher is still Unconfined here (it goes back to IO on the last line): anything the
        // close starts runs on this thread instead of staying on the pool and coming back after the
        // drain.
        runCatching { com.maat.legal.util.AppExecutors.drain() }
        // الشغل المجدول على الخيط الرئيسي بيتنفذ كله، المتأخر كمان: idleMainLooper بينفّذ اللي وقته جه
        // بس، وأي شغل مؤجل سايبه تست (زي delay) كان بيعدّي للتست اللي بعده ويقعد على الخيط الرئيسي هناك.
        // وبيتكرر مرتين لأن التنفيذ نفسه ممكن يجدول شغل جديد.
        // Everything scheduled on the main thread is run, delayed work included: idleMainLooper runs
        // only what is due, and delayed work left by one test (a delay, say) carried over into the next
        // test and sat on the main thread there. It runs twice, because running the queue can itself
        // schedule new work.
        repeat(2) { org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks() }
        com.maat.legal.ui.LessonViewModel.io = kotlinx.coroutines.Dispatchers.IO
    }

    /** آخر نافذة دخول معروضة: النوافذ القديمة اللي سابها تست قبل كده مش بتتلخبط معاها. */
    /** The last sign-in window shown: windows an earlier test left behind do not get mixed in. */
    private fun signInWindow(): androidx.appcompat.app.AlertDialog =
        org.robolectric.shadows.ShadowDialog.getShownDialogs()
            .filterIsInstance<androidx.appcompat.app.AlertDialog>()
            .last()

    /**
     * شاشة الدرس: خيط قراءة فوري قبل ما تتفتح، واستنى الإشارة الصريحة إن قراءة الملخص رجعت.
     * من غير الاتنين، التست بيخلص والقراءة لسه في الهوا، الشاشة بتفضل عندها شغل معلّق، وكل تست
     * بعده بيفشل بـAppNotIdle.
     *
     * The lesson screen: an immediate read dispatcher before it opens, then wait for the explicit
     * signal that the summary read came back. Without both, the test finishes while the read is still
     * in the air, the screen keeps pending work, and every test after it fails with AppNotIdle.
     */
    private fun lessonController(intent: Intent): org.robolectric.android.controller.ActivityController<LessonActivity> {
        val controller = Robolectric.buildActivity(LessonActivity::class.java, intent)
        controller.setup()
        screens += controller
        // قراءة الملخص بتشتغل بس لما الشاشة تفتح الدرس. لو وقفت عند رسالة (دخول، قفل، كود،
        // مدرّس، درس مش موجود) مفيش قراءة اتجدولت أصلًا، فمفيش حاجة نستناها.
        // The summary read only starts when the screen opens the lesson. If it stopped at a notice
        // (sign-in, lock, code, teacher, missing lesson) no read was scheduled at all, so there is
        // nothing to wait for.
        compose.waitUntil(5_000) {
            val shown = controller.get().ui
            shown.summaryReady || shown.notice != null
        }
        return controller
    }

    private fun open(): LessonActivity {
        fake.user?.let { unlock(it.uid) }
        opened?.finish()
        val a = lessonController(
            Intent(ctx, LessonActivity::class.java)
                .putExtra(LessonActivity.EXTRA_LESSON_ID, "ll-09-parties")
                .putExtra(LessonActivity.EXTRA_EXAM, true)
        ).get()
        opened = a
        return a
    }

    /** سطر في قايمة التطبيق زي ما قارئ الشاشة بيقراه. / A row in the app's menu as the screen reader reads it. */
    private fun hasDrawerRow(label: String): Boolean {
        val a = openScreen(com.maat.legal.MainActivity::class.java)
        // القايمة بتتبني تاني لما قراءة الدور ترجع من السحابة، فبنستنى الشغل ده قبل ما نقراها.
        // The menu is rebuilt when the role read comes back from the cloud, so that work is waited for
        // before the rows are read.
        settle(600)
        val box = a.findViewById<android.view.ViewGroup>(R.id.drawerItems)
        for (i in 0 until box.childCount) {
            if (box.getChildAt(i).contentDescription?.toString()?.startsWith(label) == true) return true
        }
        return false
    }

    /**
     * بينطر الشغل اللي بيرجع على الخيط الرئيسي: الساعة الوهمية بتتقدم بالمدة دي، فكل اللي مستحق فيها
     * بيتنفذ على طول وبنفس النتيجة كل مرة. النوم على الوقت الحقيقي كان بيخلّي النتيجة تتغير مع سرعة
     * الجهاز، والتست اللي بيبني على الوقت الحقيقي بيبقى رهان.
     *
     * Waits for the work that comes back on the main thread: the virtual clock advances by this
     * interval, so everything due in it runs at once and with the same result every time. Sleeping on
     * real time made the result depend on how fast the machine is, and a test built on real time is a
     * gamble.
     */
    private fun settle(ms: Long) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofMillis(ms))
    }

    // ---------- content

    @Test fun curriculumHasTwentySevenLessonsInSevenUnitsAndAllAreAvailable() {
        val units = LessonRepository.curriculum(ctx)
        assertEquals(7, units.size)
        val all = units.flatMap { it.lessons }
        assertEquals(27, all.size)
        assertEquals((1..27).map { "الدرس ${it.toArabicDigits()}" }, all.map { it.label })
        assertEquals(27, all.count { it.available })
        assertEquals(27, all.mapNotNull { it.lessonId }.toSet().size)
        assertEquals("ll-09-parties", all[14].lessonId)
        assertEquals("ll-27-cumulative-review", all[26].lessonId)
        assertTrue(all.all { it.title.isNotBlank() })
        // the first lesson has nothing before it, the sixteenth waits on the fifteenth
        assertNull(LessonGate.previousWithContent(ctx, all[0].lessonId!!))
        assertEquals("ll-09-parties", LessonGate.previousWithContent(ctx, all[15].lessonId!!)!!.lessonId)
    }

    @Test fun everyLessonFileLoadsWithItsFullBank() {
        val all = LessonRepository.curriculum(ctx).flatMap { it.lessons }
        for (l in all) {
            val lesson = LessonRepository.lesson(ctx, l.lessonId!!)
            assertNotNull("lesson ${l.label}", lesson)
            assertTrue("sections ${l.label}", lesson!!.sections.isNotEmpty())
            assertTrue("section text ${l.label}", lesson.sections.all { it.heading.isNotBlank() && it.paragraphs.isNotEmpty() })
            assertTrue("essay ${l.label}", lesson.essay.prompt.isNotBlank() &&lesson.essay.modelAnswer.isNotBlank() && lesson.essay.rubric.isNotEmpty())
            assertTrue("bank size ${l.label}", lesson.bank.size >= 150)
            assertEquals("bank ids ${l.label}", lesson.bank.size, lesson.bank.map { it.id }.toSet().size)
            assertTrue("mcq ${l.label}", lesson.bank.count { !it.isTrueFalse } * 2 >= lesson.bank.size)
            assertTrue("tf ${l.label}", lesson.bank.count { it.isTrueFalse } > 0)
            assertTrue("levels ${l.label}", lesson.bank.all { it.difficulty in ExamBuilder.LEVELS })
            assertTrue("answers ${l.label}", lesson.bank.all { it.correctIndex in it.options.indices })
        }
    }

    @Test fun lessonContentMatchesTheSource() {
        val l = LessonRepository.lesson(ctx, "ll-09-parties")!!
        assertEquals("الدرس الخامس عشر: أطراف الدعوى، من يخاصم من؟", l.title)
        // التسعة مقصودة: الدرس زاد قسم تنبيه قانون ١٧٤/٢٠٢٥ في آخره مع إعادة بناء المحتوى.
        // The nine are intentional: the lesson gained a closing warning section for law 174/2025.
        assertEquals(9, l.sections.size); assertEquals(5, l.essay.rubric.size)
        assertEquals(150, l.bank.size)
        assertEquals(150, l.bank.map { it.id }.toSet().size)
        assertEquals(90, l.bank.count { !it.isTrueFalse }); assertEquals(60, l.bank.count { it.isTrueFalse })
        assertEquals(40, l.bank.count { it.difficulty == "easy" })
        assertEquals(60, l.bank.count { it.difficulty == "medium" })
        assertEquals(35, l.bank.count { it.difficulty == "hard" })
        assertEquals(15, l.bank.count { it.difficulty == "very_hard" })
        assertTrue(l.bank.filter { !it.isTrueFalse }.all { it.options.size == 4 })
        assertTrue(l.bank.all { it.explanation.isNotBlank() && it.correctIndex in it.options.indices })
    }

    @Test fun everyExamDrawsAMixOfLevelsAndNeverOnlyEasyOnes() {
        val bank = LessonRepository.lesson(ctx, "ll-09-parties")!!.bank
        assertTrue(bank.all { it.difficulty in ExamBuilder.LEVELS })
        val plan = ExamBuilder.quotas(bank)
        assertEquals(ExamBuilder.EXAM_SIZE, plan.values.sum())
        assertEquals(ExamBuilder.LEVELS.toSet(), plan.keys)
        assertTrue(plan.values.all { it >= 1 })
        for (n in 1..40) {
            val uid = "mix-student-$n"
            val e = ExamBuilder.build(bank, uid, "ll-09-parties")
            assertEquals(ExamBuilder.EXAM_SIZE, e.size)
            assertEquals(10, e.map { it.q.id }.toSet().size)
            assertEquals(ExamBuilder.LEVELS.toSet(), e.map { it.q.difficulty }.toSet())
            assertTrue("easy share $n", e.count { it.q.difficulty == "easy" } <= 4)
            assertEquals(e, ExamBuilder.build(bank, uid, "ll-09-parties"))
        }
    }

    @Test fun gateRunsInOrderAcrossAllTwentySevenLessons() {
        val all = (1..27).map { CurriculumLesson("الدرس $it", "درس $it", "L$it") }
        assertNull(LessonGate.blocker(ctx, "gate-uid", "L1", all))
        for (n in 2..27) {
            val b = LessonGate.blocker(ctx, "gate-uid", "L$n", all)!!
            assertEquals("L${n - 1}", b.previous.lessonId)
            assertEquals(-1, b.achieved)
            assertEquals(50, b.needed)
        }
        val st = ExamStore(ctx, "gate-uid", "L1")
        st.finished = true; st.total = 10; st.score = 6
        assertNull(LessonGate.blocker(ctx, "gate-uid", "L2", all))
        st.score = 4
        val low = LessonGate.blocker(ctx, "gate-uid", "L2", all)!!
        assertEquals(40, low.achieved); assertEquals(50, low.needed)
        assertEquals("L2", LessonGate.blocker(ctx, "gate-uid", "L3", all)!!.previous.lessonId)
    }

    @Test fun realBankGivesEachStudentTheirOwnTenQuestions() {
        val bank = LessonRepository.lesson(ctx, "ll-09-parties")!!.bank
        val e1 = ExamBuilder.build(bank, "student-one", "ll-09-parties")
        val e2 = ExamBuilder.build(bank, "student-two", "ll-09-parties")
        assertEquals(10, e1.size); assertEquals(10, e2.size)
        assertEquals(e1, ExamBuilder.build(bank, "student-one", "ll-09-parties"))
        assertNotEquals(e1.map { it.q.id }, e2.map { it.q.id })
        val overlap = e1.map { it.q.id }.toSet().intersect(e2.map { it.q.id }.toSet()).size
        assertTrue("overlap $overlap", overlap < 10)
    }

    @Test fun aLessonWithoutContentIsNotAnnouncedAsClickable() {
        val adapter = com.maat.legal.ui.RowAdapter()
        val themed = androidx.appcompat.view.ContextThemeWrapper(ctx, R.style.Theme_Maat)
        val parent = android.widget.FrameLayout(themed)
        adapter.submit(listOf(com.maat.legal.ui.Row("عنوان الوحدة", isHeader = true),
com.maat.legal.ui.Row("الدرس ٦١: حياة الدعوى\nقريبًا، غير متاح بعد")))
        val h0 = adapter.onCreateViewHolder(parent, 0).also { adapter.onBindViewHolder(it, 0) }
        val h1 = adapter.onCreateViewHolder(parent, 0).also { adapter.onBindViewHolder(it, 1) }
        val t0 = h0.itemView.findViewById<TextView>(R.id.rowText)
        val t1 = h1.itemView.findViewById<TextView>(R.id.rowText)
        // The clickable flag itself is a Robolectric shadow value here; the listener and the layout are the real facts.
        assertFalse(t0.hasOnClickListeners()); assertFalse(t1.hasOnClickListeners())
        assertFalse(t0.isFocusable && t0.hasOnClickListeners())
        // The node-level clickable flag is unreliable under Robolectric; the view flag above is the one TalkBack reads.
        val adapter2 = com.maat.legal.ui.RowAdapter()
        adapter2.submit(listOf(com.maat.legal.ui.Row("الدرس ٥١: أطراف الدعوى", onClick = {})))
        val h2 = adapter2.onCreateViewHolder(parent, 0).also { adapter2.onBindViewHolder(it, 0) }
        assertTrue(h2.itemView.findViewById<TextView>(R.id.rowText).hasOnClickListeners())
    }

    // ---------- exam drawing

    @Test fun examDrawsTheConstantFromTheBankDeterministically() {
        val b = bank40()
        val a1 = ExamBuilder.build(b, "uidA", "L"); val a2 = ExamBuilder.build(b, "uidA", "L")
        assertEquals(ExamBuilder.EXAM_SIZE, a1.size)
        assertEquals(a1, a2)
        assertEquals(a1.size, a1.map { it.q.id }.toSet().size)
        assertEquals(5, ExamBuilder.build(b, "uidA", "L", 5).size)
        assertEquals(8, ExamBuilder.build(b.take(8), "uidA", "L").size)
        val others = (1..8).map { ExamBuilder.build(b, "uid$it", "L") }
        assertTrue(others.all { it != a1 })
        assertTrue(others.map { o -> o.map { it.q.id } }.toSet().size > 6)
        assertNotEquals(ExamBuilder.build(b, "uidA", "L2"), a1)
        for (e in a1) {
            assertEquals(e.q.options.indices.toSet(), e.order.toSet())
            if (e.q.isTrueFalse) assertEquals(listOf(0, 1), e.order)
        }
        assertTrue(a1.any { !it.q.isTrueFalse && it.order != it.q.options.indices.toList() })
    }

    @Test fun payloads() {
        val recs = listOf(AnswerRecord("m0", "mcq", "q", "a", "b", false), AnswerRecord("t1", "true_false", "q", "صح", "صح", true))
        val ex = SubmissionPayload.exam("uid", "L", "a@b.c", recs)
        assertEquals(setOf("userId", "lessonId", "email", "answers"), ex.keys)
        assertEquals("uid", ex["userId"])
        assertEquals(setOf("questionId", "type", "question", "chosen"), (ex["answers"] as List<*>)[0].let { (it as Map<*, *>).keys })
        assertEquals(setOf("userId", "lessonId", "email", "essay"), SubmissionPayload.essay("uid", "L", "a@b.c", "t").keys)
        assertEquals("uid_L", SubmissionPayload.docId("uid", "L"))
    }

    @Test fun theFirstAttemptKeepsItsOldIdAndTheRestAreNumbered() {
        assertEquals("uid_L", SubmissionPayload.docId("uid", "L"))
        assertEquals("uid_L", SubmissionPayload.docId("uid", "L", 1))
        assertEquals("uid_L_a2", SubmissionPayload.docId("uid", "L", 2))
        assertEquals(1, SubmissionPayload.attemptOf("uid", "L", "uid_L"))
        assertEquals(3, SubmissionPayload.attemptOf("uid", "L", "uid_L_a3"))
        assertEquals(0, SubmissionPayload.attemptOf("uid", "L", "someone_else_L"))
        assertEquals(4, SubmissionPayload.newestAttempt("uid", "L", listOf("uid_L", "uid_L_a4", "uid_L_a2", "x_y")))
        assertEquals(1, SubmissionPayload.newestAttempt("uid", "L", emptyList<String>()))
        assertEquals(2, SubmissionPayload.targetAttempt(1, true))
        assertEquals(2, SubmissionPayload.targetAttempt(2, false))
    }

    @Test fun aWriteAfterTheTeacherGradedItOpensANewAttemptAndKeepsTheGrade() {
        val u = SignedInUser("u-att", "att@example.com")
        val base = SubmissionPayload.docId(u.uid, "ll-a")
        fake.docs[base] = linkedMapOf<String, Any>(
            "essay" to "النص القديم", "feedback" to "أحسنت", "essayScore" to 9, "gradedAt" to "TS"
        )

        fake.upsert(u, "ll-a", SubmissionPayload.essay(u.uid, "ll-a", u.email, "النص الجديد")) { }

        // المحاولة اللي المعلم صححها مابتتلمسش: نصها وتعليقها ودرجتها زي ما هما.
        // The attempt the teacher graded is untouched: its text, note and score stay as they were.
        assertEquals("النص القديم", fake.docs[base]?.get("essay"))
        assertEquals("أحسنت", fake.docs[base]?.get("feedback"))
        assertEquals(9, fake.docs[base]?.get("essayScore"))
        // والنص الجديد في محاولة تانية من غير أي تصحيح.
        // The new text is in a second attempt with no grade on it.
        val second = SubmissionPayload.docId(u.uid, "ll-a", 2)
        assertEquals("النص الجديد", fake.docs[second]?.get("essay"))
        assertNull(fake.docs[second]?.get("gradedAt"))
        // والقراءة بتعرض النص الجديد وتفضل تقول تعليق المحاولة المتصححة.
        // The read shows the new text and still says the graded attempt's note.
        var seen: RemoteSubmission? = null
        fake.fetch(u, "ll-a") { seen = it.getOrNull() }
        assertEquals("النص الجديد", seen?.essay)
        assertEquals("أحسنت", seen?.feedback)
    }

    @Test fun theAttemptsOfOneStudentAndLessonBecomeOneRow() {
        val first = SubmissionRow(
            docId = "u1_L", userId = "u1", lessonId = "L", email = "a@x",
            essay = "المحاولة الأولى", note = "جيد", answers = emptyList(), essayScore = 6, gradedAtMillis = 5
        )
        val second = SubmissionRow(
            docId = "u1_L_a2", userId = "u1", lessonId = "L", email = "a@x",
            essay = "المحاولة التانية", note = null, answers = emptyList(), essayScore = null
        )
        val other = SubmissionRow(
            docId = "u2_L", userId = "u2", lessonId = "L", email = "b@x",
            essay = "طالب تاني", note = null, answers = emptyList(), essayScore = null
        )

        val groups = groupSubmissions(listOf(second, first, other))

        assertEquals("صف لكل طالب ودرس", 2, groups.size)
        val mine = groups.first { it.userId == "u1" }
        assertEquals("محاولتين تحت نفس الصف", 2, mine.attempts)
        assertEquals("الأحدث معروفة", "u1_L_a2", mine.latest.docId)
        assertEquals("والدرجة من المحاولة اللي اتصححت", "u1_L", mine.graded?.docId)
        assertEquals("واللي بيتفتح للتصحيح هي اللي لسه ماتصححتش", "u1_L_a2", mine.target.docId)
        // كلهن متصححين: الصف بيفتح الأحدث عشان المعلم يشوف اللي اتصحح.
        assertEquals("u1_L", groupSubmissions(listOf(first)).single().target.docId)
    }

    /** بنك أسئلة اصطناعي: نصه سؤال اختيار من متعدد ونصه صح/خطأ. / A synthetic bank: half multiple choice, half true/false. */
    private fun bank40(): List<BankQuestion> = (0 until 40).map { i ->
        if (i % 2 == 0) BankQuestion("m$i", false, "q$i", listOf("a$i", "b$i", "c$i", "d$i"), i % 4, "e$i")
        else BankQuestion("t$i", true, "q$i", listOf("صح", "خطأ"), i % 2, "e$i")
    }

    // ---------- gate

    @Test fun lessonNeedsSignIn() {
        val a = open()
        assertEquals(LessonStage.GATE, a.ui.stage)
        assertNull(a.ui.exam); assertNull(a.ui.essay); assertTrue(a.ui.sections.isEmpty())
        SubmissionService.onlineOverride = true
        a.actions.onSignIn()
        val d = signInWindow()
        val root = d.window!!.decorView
        root.findViewWithTag<EditText>("auth_email").setText("t@x.com")
        root.findViewWithTag<EditText>("auth_password").setText("secret1")
        // الطالب ده عدّى اللي قبله، فالدرس بيفتح بعد الدخول. الاختبار لسه بيثبت إن الدخول من
        // جوه الدرس بيعرض الدرس نفسه صح.
        // This student has passed the earlier lesson, so the lesson opens after signing in; the
        // test still proves that signing in from inside the lesson renders the lesson itself.
        unlock("u-t@x.com")
        // الدخول بزرار الشاشة نفسه: نافذة الدخول مالهاش زرار positive، الزرار اللي بيدخل جواها.
        // Sign-in goes through the screen's own button: the sign-in window has no positive button,
        // the button that signs in sits inside it.
        root.findViewWithTag<Button>("auth_login_button").performClick()
        settle(200)
        assertEquals("الدرس فتح بعد الدخول", LessonStage.EXAM, a.ui.stage)
        assertNull("والبوابة اختفت", a.ui.notice)
        assertTrue("والامتحان اتبنى", (a.ui.exam?.questions?.size ?: 0) > 0)
    }

    @Test fun signingInFromInsideALockedLessonLandsOnTheBlockedState() {
        val a = open()
        assertEquals(LessonStage.GATE, a.ui.stage)
        SubmissionService.onlineOverride = true
        a.actions.onSignIn()
        val d = signInWindow()
        val root = d.window!!.decorView
        root.findViewWithTag<EditText>("auth_email").setText("new@x.com")
        root.findViewWithTag<EditText>("auth_password").setText("secret1")
        root.findViewWithTag<Button>("auth_login_button").performClick()
        settle(200)
        // حساب جديد لسه ما عدّاش اللي قبله: الشاشة بتقول مقفول، والامتحان ما بيفتحش.
        // A fresh account has not passed the earlier lesson: the screen says locked, and the exam
        // does not open.
        assertEquals(LessonStage.LOCKED, a.ui.stage)
        assertEquals("lesson_locked", a.ui.notice?.tag)
        assertNull("والامتحان ما بيفتحش", a.ui.exam)
    }

    @Test fun signOutReturnsToTheGate() {
        fake.user = me
        val a = open()
        assertEquals(LessonStage.EXAM, a.ui.stage)
        a.actions.onSignOut()
        settle(100)
        assertEquals(LessonStage.GATE, a.ui.stage)
        assertNull(a.ui.exam)
    }

    // ---------- exam behaviour

    /** بيجاوب كل سؤال بأول اختيار معروض، زي ما الطالب بيدوس. / Answers every question with its first shown option, as a student taps. */
    private fun answerAll(a: LessonActivity, n: Int = ExamBuilder.EXAM_SIZE) {
        for (i in 0 until n) {
            val first = a.ui.exam!!.questions[i].choices.first()
            a.actions.onChoose(i, first.original)
        }
        settle(100)
    }

    @Test fun theAnswerCanChangeUntilMovingOnAndRevealsNothing() {
        fake.user = me
        val a = open()
        val n = ExamBuilder.build(LessonRepository.lesson(ctx, "ll-09-parties")!!.bank, me.uid, "ll-09-parties").size
        val first = a.ui.exam!!.questions[0].choices.first()
        a.actions.onChoose(0, first.original)
        settle(50)
        // كل الخيارات لسه قابلة للاختيار، والمختار بس هو المتحدد.
        // Every option stays selectable, and only the chosen one is selected.
        val choices = a.ui.exam!!.questions[0].choices
        assertTrue("المختار متحدد", choices.first { it.original == first.original }.chosen)
        assertEquals("والباقي مش متحدد", 1, choices.count { it.chosen })
        assertTrue("والوصف بيقول اخترت", choices.first { it.chosen }.spoken.contains("اخترت"))
        assertTrue("وسطر الحالة بيقول إن الإجابة بتتغير", a.ui.exam!!.message.contains("يمكنك تغيير إجابتك"))
        // اختيار خيار تاني بينقل الحالة إليه ويغيّر الإجابة المحفوظة.
        // Choosing another option moves the state to it and changes the saved answer.
        val store = ExamStore(ctx, me.uid, "ll-09-parties")
        val before = store.answers().toMap()
        val second = choices.first { it.original != first.original }
        a.actions.onChoose(0, second.original)
        settle(50)
        assertTrue("الإجابة اتغيرت", before != store.answers())
        val after = a.ui.exam!!.questions[0].choices
        assertTrue(after.first { it.original == second.original }.chosen)
        assertFalse(after.first { it.original == first.original }.chosen)
        // ولا حاجة بتقول صح ولا غلط قبل الإنهاء.
        // Nothing says right or wrong before the exam is finished.
        assertNull("مفيش نتيجة قبل الإنهاء", a.ui.result)
        assertTrue(n >= 1)
    }

    @Test fun theAnswerSurvivesLeavingTheScreen() {
        fake.user = me
        // نفس الشاشة بتتبني من أول وجديد، زي ما بتحصل لما المستخدم يرجع لها.
        // The same screen is built from the top again, as when the user comes back to it.
        unlock(me.uid)
        val controller = lessonController(
            Intent(ctx, LessonActivity::class.java)
                .putExtra(LessonActivity.EXTRA_LESSON_ID, "ll-09-parties")
                .putExtra(LessonActivity.EXTRA_EXAM, true)
        )
        val chosen = controller.get().ui.exam!!.questions[0].choices[1]
        controller.get().actions.onChoose(0, chosen.original)
        controller.recreate()
        val b = controller.get()
        assertTrue("الاختيار لسه متحدد", b.ui.exam!!.questions[0].choices.first { it.original == chosen.original }.chosen)
        assertFalse("والتاني مش متحدد", b.ui.exam!!.questions[0].choices.first { it.original != chosen.original }.chosen)
        assertTrue("وسطر التقدم لسه بيقول أجبت", b.ui.exam!!.progress.contains("أجبت عن"))
        b.finish()
    }

    /**
     * الدوران: الشاشة بتتبني من أول وجديد، والمفروض تفتح على نفس الاختبار بنفس الإجابات —
     * الاختيار اللي اتاختار يفضل متحدد، وسطر التقدم والشرطات يفضلوا زي ما هم.
     */
    @Test fun theLessonScreenSurvivesARotation() {
        fake.user = me
        // نفس اللي open() بتعمله: من غير فتح الدرس الشاشة بتعرض رسالة القفل، مش الاختبار.
        // What open() does: without unlocking the lesson the screen shows the lock message, not the exam.
        unlock(me.uid)
        val controller = lessonController(
            Intent(ctx, LessonActivity::class.java)
                .putExtra(LessonActivity.EXTRA_LESSON_ID, "ll-09-parties")
                .putExtra(LessonActivity.EXTRA_EXAM, true)
        )
        val a = controller.get()
        val n = ExamBuilder.build(LessonRepository.lesson(ctx, "ll-09-parties")!!.bank, me.uid, "ll-09-parties").size
        assertTrue("the exam is on screen", a.ui.exam!!.questions.isNotEmpty())
        // قبل أي إجابة الوصف بيقول صفر، وبعد إجابة واحدة لازم يقول واحد: الرقم مقيس في الاتجاهين.
        // Before any answer the description says zero, and after one answer it must say one, so the
        // number is measured both ways.
        assertTrue("no answer yet: " + a.ui.exam!!.dashesSpoken, a.ui.exam!!.dashesSpoken.contains("أجبت عن ٠ من"))
        a.actions.onChoose(0, a.ui.exam!!.questions[0].choices.first().original)
        settle(50)
        assertTrue(a.ui.exam!!.progress.contains("أجبت عن"))

        controller.recreate()

        val b = controller.get()
        // الشاشة الجديدة لسه على الاختبار، مش على الملخص ولا رسالة قفل.
        // The new screen is still on the exam, not on the summary and not on a lock message.
        assertEquals("the exam is still on screen after the rotation", LessonStage.EXAM, b.ui.stage)
        assertNull("no lock message after the rotation", b.ui.notice)
        assertNull("no summary instead of the exam", b.ui.result)
        // الإجابة اللي اتاختار فضلت متحددة.
        // The answered choice is still selected.
        assertEquals(1, b.ui.exam!!.questions[0].choices.count { it.chosen })
        // سطر التقدم والشرطات على نفس الحالة.
        // The progress line and the dashes are on the same state.
        assertTrue(b.ui.exam!!.progress.contains("أجبت عن"))
        assertTrue(b.ui.exam!!.dashesSpoken.contains("أجبت عن ١ من"))
        assertEquals(n, b.ui.exam!!.questions.size)
        b.finish()
    }

    @Test fun theProgressIsOneDashPerQuestionAndFillsInOrder() {
        fake.user = me
        val a = open()
        val n = ExamBuilder.build(LessonRepository.lesson(ctx, "ll-09-parties")!!.bank, me.uid, "ll-09-parties").size
        // شرطة لكل سؤال، والمؤشر مقروء بالـTalkBack.
        // One dash per question, and the indicator is read by TalkBack.
        assertEquals(n, a.ui.exam!!.questions.size)
        assertTrue(a.ui.exam!!.dashesSpoken.contains("أجبت عن ٠ من"))
        // بعد أول إجابة الرقم بيتغير معاه.
        // After the first answer the number changes with it.
        a.actions.onChoose(0, a.ui.exam!!.questions[0].choices.first().original)
        settle(50)
        assertTrue(a.ui.exam!!.dashesSpoken.contains("أجبت عن ١ من"))
        // وبعد إجابة تانية التانية، بالترتيب.
        // After a second answer the second one, in order.
        a.actions.onChoose(1, a.ui.exam!!.questions[1].choices.first().original)
        settle(50)
        assertTrue(a.ui.exam!!.dashesSpoken.contains("أجبت عن ٢ من"))
        assertTrue(a.ui.exam!!.progress.contains("أجبت عن ٢ من"))
    }

    @Test fun cannotFinishUntilEveryQuestionIsAnswered() {
        fake.user = me
        val a = open()
        a.actions.onChoose(0, a.ui.exam!!.questions[0].choices.first().original)
        settle(50)
        a.actions.onFinishExam()
        settle(50)
        assertEquals("لسه على الاختبار", LessonStage.EXAM, a.ui.stage)
        assertTrue(a.ui.exam!!.message.contains("لم تنته"))
        assertNull(a.ui.result)
    }

    @Test fun resultAppearsOnlyAfterTheLastQuestionAndIsWritten() {
        SubmissionService.onlineOverride = true
        fake.user = me
        val a = open()
        answerAll(a)
        assertTrue(a.ui.exam!!.message.contains("اضغط إنهاء"))
        assertNull("مفيش نتيجة قبل الإنهاء", a.ui.result)
        a.actions.onFinishExam()
        settle(200)
        val bank = LessonRepository.lesson(ctx, "ll-09-parties")!!.bank
        val exam = ExamBuilder.build(bank, me.uid, "ll-09-parties")
        val expected = exam.count { it.q.correctIndex == it.order[0] }
        assertEquals("المرحلة بقت نتيجة", LessonStage.RESULT, a.ui.stage)
        assertEquals(
            "درجتك: ${expected.toArabicDigits()} من ${exam.size.toArabicDigits()}",
            a.ui.result!!.score
        )
        assertEquals("صف لكل سؤال", exam.size, a.ui.result!!.rows.size)
        assertTrue("وفيه الإجابة الصحيحة", a.ui.result!!.rows[0].correct.contains("الإجابة الصحيحة"))
        assertTrue("والشرح", a.ui.result!!.rows[0].explanation.contains("الشرح"))
        assertNull("والاختبار اختفى", a.ui.exam)
        // one document, userId is the uid, createdAt added once
        assertEquals(1, fake.docs.size)
        val doc = fake.docs[SubmissionPayload.docId(me.uid, "ll-09-parties")]!!
        assertEquals(setOf("userId", "lessonId", "email", "answers", "createdAt"), doc.keys)
        assertEquals(me.uid, doc["userId"]); assertEquals(exam.size, (doc["answers"] as List<*>).size)
        // the score is worked out from the stored answers, and matches what the student saw
        val row = SubmissionRow("x", me.uid, "ll-09-parties", me.email, null, null,
            (doc["answers"] as List<*>).map { val m = it as Map<*, *>; SubmittedAnswer(m["questionId"].toString(), m["question"].toString(), m["chosen"].toString()) }, null)
        assertEquals(expected to exam.size, ExamScorer.score(ApplicationProvider.getApplicationContext<android.content.Context>(), row))
        assertEquals(ctx.getString(R.string.exam_sync_done), a.ui.result!!.sync)
    }

    @Test fun offlineFinishKeepsResultAndSendsLater() {
        fake.user = me
        val a = open()
        answerAll(a)
        a.actions.onFinishExam()
        settle(100)
        assertTrue(fake.docs.isEmpty())
        assertEquals(ctx.getString(R.string.exam_sync_offline), a.ui.result!!.sync)
        SubmissionService.onlineOverride = true
        a.actions.onResend()
        settle(200)
        assertEquals(1, fake.docs.size)
        assertEquals(ctx.getString(R.string.exam_sync_done), a.ui.result!!.sync)
    }

    @Test fun failedWriteSaysSoAndKeepsResult() {
        SubmissionService.onlineOverride = true
        fake.user = me; fake.failWrites = true
        val a = open()
        answerAll(a); a.actions.onFinishExam()
        settle(200)
        val failedText = a.ui.result!!.sync
        assertTrue(failedText.startsWith(ctx.getString(R.string.exam_sync_failed)))
        assertTrue(failedText, failedText.contains("("))
        assertTrue("النتيجة محفوظة", a.ui.result!!.rows.isNotEmpty())
    }

    @Test fun teacherEntryIsOfferedOnlyToTheTeacherAccount() {
        SubmissionService.onlineOverride = true
        fake.user = SignedInUser("uid-t", TEST_ADMIN_EMAIL)
        // الدور بقى من مستند الصلاحية، فالكاش بياخد نفس الإجابة قبل فتح الشاشة.
        // The role now comes from the permission document, so the cache takes that answer before the screen opens.
        com.maat.legal.lessons.Accounts.store(
            ApplicationProvider.getApplicationContext(),
            fake.user!!, com.maat.legal.lessons.AccountState(false, false, null, true)
        )
        // الرئيسية بتقرا مستند الحساب عند الفتح (Accounts.sync) وبتكتب الدور منه، فالمستند اللي
        // بيرجع من الطقم لازم يقول معلم كمان، مش الكاش بس.
        // The main screen reads the account document at open (Accounts.sync) and writes the role from it,
        // so the document the fake returns has to say teacher too, not the cache alone.
        fake.accountState = com.maat.legal.lessons.AccountState(
            suspended = false, approvedTeacher = true, requestStatus = "approved"
        )
        // الاختبارات اتقفلت على حساب المدرّس، فباب لوحة المتابعة بقى سطر القايمة مش زرار جوه الامتحان.
        // Exams are closed to a teacher's account now, so the dashboard's door is the app's menu row and
        // not a button inside the exam.
        assertTrue("المدرّس بيشوف لوحة المتابعة", hasDrawerRow(ctx.getString(R.string.drawer_teacher_panel)))
        fake.user = me
        fake.accountState = com.maat.legal.lessons.AccountState(false, false, null)
        com.maat.legal.lessons.Accounts.store(
            ApplicationProvider.getApplicationContext(),
            fake.user!!, com.maat.legal.lessons.AccountState(false, false, null)
        )
        assertFalse("والطالب مابيشوفهاش", hasDrawerRow(ctx.getString(R.string.drawer_teacher_panel)))
    }

    @Test fun anUnverifiedEmailOffersTheVerificationButtons() {
        fake.user = me
        fake.verified = false
        val a = open()
        assertEquals(ctx.getString(R.string.verify_needed), a.ui.account!!.verify?.status)
        a.actions.onSendVerification()
        settle(100)
        assertTrue(fake.verificationSent)
        assertTrue(a.ui.account!!.verify!!.status.contains("تم إرسال"))
        fake.verified = true
        a.actions.onCheckVerification()
        settle(100)
        assertNull("التحقق اختفى بعد التفعيل", a.ui.account!!.verify)
    }

    // ---------- essay and feedback

    @Test fun everyExerciseElementIsOnTheScreenAndCarriesItsWords() {
        fake.user = me
        val a = open()
        assertTrue("السؤال الأول", a.ui.exam!!.questions.isNotEmpty())
        assertTrue("سطر قواعد الاختبار", a.ui.exam!!.rules.isNotBlank())
        assertTrue("سؤال المقال", a.ui.essay!!.prompt.isNotBlank())
        // كل اختيار ليه حرف (أو لا، للسؤال صح/خطأ) ووصف بيتقال.
        // Every option has a letter (or none for true/false) and a spoken description.
        val choices = a.ui.exam!!.questions.flatMap { it.choices }
        assertTrue(choices.all { it.spoken.isNotBlank() })
        // الدرس بيقرا كمان: القسم بجملته، والعنوان عنوان في الشاشة الوصولية.
        // The lesson reads too: the section with its sentence, and the heading is a heading in the
        // screen's accessibility test.
        a.finish()
        unlock(me.uid)
        val l = lessonController(
            Intent(ctx, LessonActivity::class.java).putExtra(LessonActivity.EXTRA_LESSON_ID, "ll-09-parties")
        ).get()
        assertTrue("فيه أقسام", l.ui.sections.isNotEmpty())
        assertTrue("والقسم فيه جمل", l.ui.sections[0].sentences.isNotEmpty())
        l.finish()
    }

    @Test fun essayModelAnswerNeedsAnAnswerFirst() {
        fake.user = me
        val a = open()
        a.actions.onShowModel()
        settle(50)
        assertNull("مفيش إجابة نموذجية قبل الكتابة", a.ui.essay!!.model)
        assertTrue(a.ui.essay!!.status.contains("اكتب إجابتك"))
        a.actions.onEssayChange("إجابتي")
        settle(50)
        a.actions.onShowModel()
        settle(50)
        assertTrue("الإجابة النموذجية ظهرت", a.ui.essay!!.model != null)
        assertEquals(5, a.ui.essay!!.model!!.rubric.size)
    }

    @Test fun essayGoesIntoTheSameDocument() {
        fake.user = me
        val a = open()
        a.actions.onEssayChange("إجابتي")
        settle(50)
        a.actions.onSendEssay()
        settle(50)
        assertEquals(ctx.getString(R.string.send_need_network), a.ui.essay!!.status)
        assertTrue(fake.docs.isEmpty())
        SubmissionService.onlineOverride = true
        a.actions.onSendEssay()
        settle(200)
        assertEquals(1, fake.docs.size)
        assertEquals("إجابتي", fake.docs.values.first()["essay"])
        assertEquals(me.uid, fake.docs.values.first()["userId"])
        assertEquals(ctx.getString(R.string.send_done), a.ui.essay!!.status)
    }

    @Test fun teacherNoteShowsNextToTheAnswer() {
        SubmissionService.onlineOverride = true
        fake.user = me
        fake.docs[SubmissionPayload.docId(me.uid, "ll-09-parties")] = linkedMapOf("essay" to "نص الطالب", "feedback" to "أحسنت")
        val a = open()
        settle(200)
        assertTrue(a.ui.feedback!!.essay!!.contains("نص الطالب"))
        assertTrue(a.ui.feedback!!.note.contains("أحسنت"))
    }

    @Test fun draftIsKeptOnTheDevice() {
        fake.user = me
        unlock(me.uid)
        val controller = lessonController(
            Intent(ctx, LessonActivity::class.java)
                .putExtra(LessonActivity.EXTRA_LESSON_ID, "ll-09-parties")
                .putExtra(LessonActivity.EXTRA_EXAM, true)
        )
        controller.get().actions.onEssayChange("مسودتي")
        settle(50)
        controller.recreate()
        assertEquals("مسودتي", controller.get().ui.essay!!.initialText)
        controller.get().finish()
    }

    @Test fun theSummarySheetOpensAndSavesTheText() {
        fake.user = me
        // الدرس مقفول لحد ما اللي قبله يعدّي، والتست ده بيبني الشاشة على طول من غير open()، فبيفتح
        // القفل بنفسه زي ما open() بيعمل.
        // The lesson stays locked until the one before it is passed, and this test builds the screen
        // directly instead of through open(), so it unlocks the same way open() does.
        unlock(me.uid)
        // ملخص محفوظ قبل فتح الدرس، عشان الصندوق يظهر وزرار التعديل يكون موجود.
        // A summary saved before the lesson opens, so the box appears and the edit button exists.
        com.maat.legal.data.Db.user(ctx).setLessonSummary("ll-09-parties", "ملخصي القديم")
        val a = openScreen(
            LessonActivity::class.java,
            Intent(ctx, LessonActivity::class.java).putExtra(LessonActivity.EXTRA_LESSON_ID, "ll-09-parties")
        )
        com.maat.legal.util.AppExecutors.drain()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        // الملخص بيتقرا على خيط تاني، فبنستنى الشرط بمهلة بدل نوم بمدة ثابتة.
        // The summary is read on another thread, so the condition is waited for with a deadline
        // instead of sleeping for a fixed time.
        compose.waitUntil(2_000) { a.ui.summary != null }
        assertTrue("زرار التعديل ظاهر", a.ui.summary != null)
        assertEquals("ملخصي القديم", a.ui.summary!!.saved)
        a.actions.onEditSummary()
        settle(50)
        assertTrue("الورقة اتفتحت", a.ui.summaryEditing)
        a.actions.onSaveSummary("ملخصي الجديد")
        com.maat.legal.util.AppExecutors.drain()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        compose.waitUntil(2_000) { !a.ui.summaryEditing && a.ui.summary?.saved == "ملخصي الجديد" }
        assertEquals("ملخصي الجديد", com.maat.legal.data.Db.user(ctx).getLessonSummary("ll-09-parties"))
        assertEquals("ملخصي الجديد", a.ui.summary!!.saved)
        assertFalse("الورقة اتقفلت بعد الحفظ", a.ui.summaryEditing)
        a.finish()
    }

    // ---------- الامتحان بيتفتح بكود الطالب / an exam opens with the student code

    @Test fun anAccountWithoutACodeSeesTheLessonsButNotTheExam() {
        // الحساب اللي مش موثّق بيقرا دروسه عادي، لكن الامتحان بيقوله محتاج كود الطالب الأول،
        // والزرار بيوديه لشاشة الكود.
        // An account that is not verified reads its lessons normally, but the exam tells it the
        // student code comes first, and the button leads to the code screen.
        fake.user = me
        com.maat.legal.lessons.Accounts.store(
            ctx, me, com.maat.legal.lessons.AccountState(false, false, null, verified = false)
        )
        val a = open()
        assertEquals(LessonStage.NEEDS_CODE, a.ui.stage)
        assertEquals("exam_needs_code", a.ui.notice?.tag)
        assertTrue(a.ui.notice!!.heading.contains(ctx.getString(R.string.exam_needs_code)))
        assertEquals("exam_needs_code_open", a.ui.notice!!.actionTag)
        assertNull("والامتحان نفسه مابيتبنيش", a.ui.exam)
        a.finish()
    }

    @Test fun anAccountWithoutACodeStillReadsTheLesson() {
        // الدرس العادي بيفتح من غير ما سطر الكود يظهر: المنع على الامتحان بس.
        // The ordinary lesson still opens without the code line: only the exam is held back.
        fake.user = me
        com.maat.legal.lessons.Accounts.store(
            ctx, me, com.maat.legal.lessons.AccountState(false, false, null, verified = false)
        )
        unlock(me.uid)
        val lesson = openScreen(
            LessonActivity::class.java,
            Intent(ctx, LessonActivity::class.java).putExtra(LessonActivity.EXTRA_LESSON_ID, "ll-09-parties")
        )
        assertNull("الدرس مفيهوش سطر الكود", lesson.ui.notice)
        assertTrue("والدرس اتبنى", lesson.ui.sections.any { it.sentences.isNotEmpty() })
        lesson.finish()
    }

    @Test fun aVerifiedAccountOpensTheExam() {
        // الموثّق بيفتح الامتحان عادي، ومفيش سطر كود.
        // A verified account opens the exam normally, and no code line is shown.
        fake.user = me
        com.maat.legal.lessons.Accounts.store(
            ctx, me, com.maat.legal.lessons.AccountState(false, false, null, verified = true)
        )
        val a = open()
        assertEquals(LessonStage.EXAM, a.ui.stage)
        assertTrue("والامتحان مبني", (a.ui.exam?.questions?.size ?: 0) > 0)
    }

    @Test fun anAccountWithoutTheFieldOpensTheExam() {
        // الحساب القديم اللي مالوش حقل خالص بيتقري موثّق، فمفيش حد قديم بيتقفل عليه.
        // An old account with no field at all reads as verified, so nobody old is locked out.
        fake.user = me
        com.maat.legal.lessons.Accounts.store(
            ctx, me, com.maat.legal.lessons.AccountState(false, false, null)
        )
        val a = open()
        assertEquals(LessonStage.EXAM, a.ui.stage)
        assertTrue("والامتحان مبني", (a.ui.exam?.questions?.size ?: 0) > 0)
    }

    @Test fun theExerciseTileOpensTheExamFromTheRealScreen() {
        // مش الحالة بس: التست بيدوس على بلاطة التمارين اللي على الشاشة، ويتأكد إن الشاشة اللي
        // اتفتحت هي شاشة التمارين لنفس الدرس.
        // Not the state alone: the test presses the exercises tile that is on the screen, and checks
        // that the screen it opened is the exercises screen for the same lesson.
        fake.user = me
        unlock(me.uid)
        val a = openScreen(
            LessonActivity::class.java,
            Intent(ctx, LessonActivity::class.java).putExtra(LessonActivity.EXTRA_LESSON_ID, "ll-09-parties")
        )
        compose.onNodeWithTag("open_exercises").performScrollTo().performClick()
        val started = org.robolectric.Shadows.shadowOf(a).nextStartedActivity
        assertEquals(LessonActivity::class.java.name, started.component?.className)
        assertEquals("ll-09-parties", started.getStringExtra(LessonActivity.EXTRA_LESSON_ID))
        assertTrue("الشاشة اللي اتفتحت مش وضع التمارين", started.getBooleanExtra(LessonActivity.EXTRA_EXAM, false))
    }
}
