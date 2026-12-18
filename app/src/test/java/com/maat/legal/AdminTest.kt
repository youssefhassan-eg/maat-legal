package com.maat.legal


import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import com.maat.legal.ui.AdminActivity
import com.maat.legal.ui.ProfileActivity
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

open class AdminFake(user: SignedInUser?) : FakeBackend(user) {
    val users = mutableListOf(
        UserRow("u1", "a@example.com", "أحمد", false, null),
        UserRow("u2", "b@example.com", "", true, null),
        UserRow("u3", "c@example.com", "سارة", false, null))
    val requests = mutableListOf(TeacherRequest("u3", "c@example.com", "سارة"))
    val approved = mutableListOf<String>(); val rejected = mutableListOf<String>()
    val deleted = mutableListOf<String>(); val suspendCalls = mutableListOf<Pair<String, Boolean>>()
    var requestFiled = false; var savedName: String? = null
    /** البحث بكود: الفهرس بيدي الإيميل، والقايمة بيدّي الطالب نفسه. */
    override suspend fun adminFindByCode(code: String): Result<UserRow> {
        val email = codeIndex[code.trim().uppercase().replace(" ", "")]
        val row = users.firstOrNull { it.email == email }
        return if (row == null) Result.failure(IllegalStateException(AccessCode.NOT_FOUND))
        else Result.success(row)
    }
    /** التوثيق الجماعي: بيسجّل مين اتطلب بس. / Bulk verification: records who was asked for. */
    var verifiedUids: List<String> = emptyList()
    override fun adminVerifyStudents(uids: List<String>, done: (Result<Int>) -> Unit) {
        verifiedUids = uids; done(Result.success(uids.size))
    }
    /** تغيير الجامعة من لوحة الإدارة: بيسجّل الطالب والجامعة الجديدة. */
    var universitySet: Pair<String, String>? = null
    override fun adminSetStudentUniversity(uid: String, university: String, done: (Result<Unit>) -> Unit) {
        universitySet = uid to university; done(Result.success(Unit))
    }
    override fun adminListUsers(done: (Result<List<UserRow>>) -> Unit) =done(Result.success(users.toList()))
    override fun adminListRequests(done: (Result<List<TeacherRequest>>) -> Unit) =done(Result.success(requests.toList()))
    /** التسليمات اللي الشاشة بتشوفها؛ الفحص بيغيّرها. / The submissions the screen sees; a test can change them. */
    var subs = listOf(SubmissionRow("u1_x", "u1", "x", "a@example.com", null, null, listOf(SubmittedAnswer("q", "q", "a")), null))
    override fun listSubmissions(done: (Result<List<SubmissionRow>>) -> Unit) =done(Result.success(subs))
    /** إيميلات المعلمين المعتمدين، زي ما بتيجي من مستندات teachers. / Approved teacher emails. */
    val teacherEmails = mutableSetOf<String>()
    override suspend fun adminListTeacherEmails(): Result<Set<String>> = Result.success(teacherEmails.toSet())

    // مستمعات الشاشة: كل واحد بيتسجل، وpush() بيدفع نسخة جديدة لكلهم زي Firestore.
    // The screen's listeners: each registers itself, and push() sends a fresh copy to all of them,
    // the way Firestore does when the data changes.
    private val watchers = mutableListOf<() -> Unit>()
    fun push() { watchers.toList().forEach { it() } }
    /** رفض القواعد: لو اتحط، كل مستمع بيرجع الرفض ده بدل البيانات، زي ما فايربيس بترفض الحساب. */
    var watchFailure: Throwable? = null
    private fun <T> pushData(data: () -> List<T>, onData: (Result<List<T>>) -> Unit): () -> Unit {
        val f = { onData(watchFailure?.let { Result.failure<List<T>>(it) } ?: Result.success(data())) }
        f(); watchers += f; return { watchers -= f }
    }
    override fun watchAdminUsers(onData: (Result<List<UserRow>>) -> Unit): () -> Unit =
        pushData({ users.toList() }, onData)
    override fun watchAdminRequests(onData: (Result<List<TeacherRequest>>) -> Unit): () -> Unit =
        pushData({ requests.toList() }, onData)
    override fun watchAdminSubmissions(onData: (Result<List<SubmissionRow>>) -> Unit): () -> Unit =
        pushData({ subs }, onData)
    override fun watchAdminTeacherEmails(): Flow<Result<Set<String>>> = channelFlow {
        // نفس اللي كان: الحالة الحالية بتتبعت أول ما الشاشة تسمع، وpush() بيدفع نسخة جديدة.
        // The same as before: the current state goes out as soon as the screen listens, and push()
        // sends a fresh copy.
        val send: () -> Unit = { trySend(teacherEmailResult()) }
        send()
        watchers += send
        awaitClose { watchers -= send }
    }
    private fun teacherEmailResult(): Result<Set<String>> =
        watchFailure?.let { Result.failure<Set<String>>(it) } ?: Result.success(teacherEmails.toSet())
    /** دروس كل معلم زي ما اتكتبت في مستنده. / Each teacher's lessons exactly as written to their document. */
    val teacherLessons = mutableMapOf<String, List<String>>()

    override fun adminDecide(
        req: TeacherRequest,
        approve: Boolean,
        adminEmail: String,
        lessons: List<String>,
        done: (Result<Unit>) -> Unit
    ) {
        (if (approve) approved else rejected).add(req.email)
        if (approve) teacherLessons[req.email.lowercase()] = com.maat.legal.lessons.TeacherLessons.normalize(lessons)
        requests.remove(req); done(Result.success(Unit))
    }

    override fun adminTeacherLessons(email: String, done: (Result<List<String>>) -> Unit) {
        done(Result.success(teacherLessons[email.lowercase()].orEmpty()))
    }

    override fun adminSetTeacherLessons(email: String, lessons: List<String>, done: (Result<Unit>) -> Unit) {
        teacherLessons[email.lowercase()] = com.maat.legal.lessons.TeacherLessons.normalize(lessons)
        done(Result.success(Unit))
    }
    override fun adminSetSuspended(uid: String, suspended: Boolean, done: (Result<Unit>) -> Unit) {
        suspendCalls += uid to suspended
        val i = users.indexOfFirst { it.uid == uid }; users[i] = users[i].copy(suspended =suspended); done(Result.success(Unit))
    }
    override fun adminDeleteStudent(uid: String, email: String, done: (Result<Unit>) -> Unit) { deleted += uid; users.removeAll { it.uid == uid }; done(Result.success(Unit)) }
    val assignments = mutableListOf<Assignment>(); val doneMarks = mutableSetOf<String>()
    override fun createAssignment(a: Assignment, teacherEmail: String, done: (Result<Unit>) -> Unit) { assignments += a.copy(id = "a" + assignments.size); done(Result.success(Unit)) }
    override fun listAssignments(done: (Result<List<Assignment>>) -> Unit) =done(Result.success(assignments.toList()))
    override fun deleteAssignment(id: String, done: (Result<Unit>) -> Unit) { assignments.removeAll { it.id == id }; done(Result.success(Unit)) }
    override fun listMyAssignments(user: SignedInUser, done: (Result<List<Assignment>>) -> Unit) = done(Result.success(assignments.filter { user.uid in it.assignedTo }))
    override fun markAssignmentDone(a: Assignment, user: SignedInUser, done: (Result<Unit>) -> Unit) { doneMarks += a.id + "|" + user.uid; done(Result.success(Unit)) }
    override fun listMyDone(user: SignedInUser, done: (Result<Set<String>>) -> Unit) =done(Result.success(doneMarks.filter { it.endsWith("|" + user.uid) }.map { it.substringBefore("|") }.toSet()))
    override fun listAllDone(done: (Result<Set<String>>) -> Unit) =done(Result.success(doneMarks.toSet()))
    override suspend fun requestTeacher(user: SignedInUser): Result<Unit> { requestFiled = true; return Result.success(Unit) }
    override fun setDisplayName(name: String, done: (Result<Unit>) -> Unit) { savedName =name; done(Result.success(Unit)) }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class AdminTest {

    // الدور بقى من مستند صلاحية في Firestore، فالكاش بيتظبط قبل كل فحص زي ما بيتظبط عند تسجيل الدخول.
    // The role now comes from a permission document in Firestore, so the cache is seeded before each test the way sign-in seeds it.
    @org.junit.Before fun seedAdminRole() {
        val c =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        c.getSharedPreferences("maat_account", android.content.Context.MODE_PRIVATE).edit()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
    }
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        SubmissionService.onlineOverride = null
        // البديل بتاع نافذة الدروس بيتشال بعد كل تست، عشان مايسرش لتست تاني.
        // The lesson-dialog stand-in is cleared after every test so it does not leak into the next one.
        com.maat.legal.ui.TeacherLessonsDialog.override = null
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }
    private fun admin(): Pair<AdminFake, AdminActivity> {
        val fb = AdminFake(SignedInUser("adm", TEST_ADMIN_EMAIL)); SubmissionService.backend =fb
        // الدور بقى من مستند الصلاحية في Firestore، والكاش بياخد نفس الإجابة قبل فتح الشاشة.
        // The role now comes from the Firestore permission document; the cache takes that answer before the screen opens.
        Accounts.store(ctx, fb.user!!, AccountState(false, false, null, true))
        return fb to Robolectric.buildActivity(AdminActivity::class.java).setup().get()
    }
    /**
     * السطر أو الزرار اللي الشاشة رسمته تحت الاسم ده. الشاشة بقت Compose، فبنقرا من اللي رسمته
     * ومن الأزرار اللي عندها بدل ما ندوّر في شجرة الـViews القديمة.
     */
    private fun AdminActivity.v(tag: String): View? =
        if (renderedLines.containsKey(tag) || renderedActions.containsKey(tag)) android.view.View(this) else null
    private fun AdminActivity.txt(tag: String) = renderedLines[tag].orEmpty()
    private fun AdminActivity.press(tag: String) { renderedActions[tag]?.onClick?.invoke() }

    @Test fun dashboardListsRequestsAndStudentsWithExamState() {
        val (_, a) = admin()
        assertTrue(a.txt("req_line_u3").contains("c@example.com"))
        assertTrue(a.txt("stu_line_u1").contains("أدّى اختبارًا"))
        assertTrue(a.txt("stu_line_u2").contains(" لم يؤّدِ"))
        assertTrue(a.txt("stu_line_u2").contains("موقوف"))
        assertTrue(a.txt("admin_students_count").contains("موقوف"))
        // every control has a spoken label
        // كل زرار ليه اسم بيتقال: الوصف اللي الشاشة بتحمله هو اللي قارئ الشاشة بينطقه.
        // Every control has a spoken name: the description the screen carries is what TalkBack says.
        for (t in listOf("req_approve_u3", "req_reject_u3", "stu_suspend_u1", "stu_unsuspend_u2", "stu_delete_u1")) {
            val desc = a.renderedActions[t]?.description.orEmpty()
            assertTrue(t, desc.isNotBlank())
        }
        assertTrue(a.txt("admin_note").contains("لا يحذف حسابه"))
    }

    @Test fun theCodesSectionCountsTheUnusedCodesWithoutListingThem() {
        val (_, a) = admin()
        // كود طالب وكود خريج لسه مااستعملوش، وكود مستعمل واحد مش داخل في العد.
        // One unused student code, one unused graduate code, and a used one that is not counted.
        assertTrue("the count line is on the screen: " + a.txt("admin_codes_count"), a.txt("admin_codes_count").contains("١"))
        // مفيش قايمة أكواد على الشاشة: عرضها = كشفها، فالكود بيتعرض مرة واحدة وقت التوليد بس.
        // No code list on the screen: showing it reveals it, so a code shows once, at generation only.
        assertTrue("the unused code is not listed", a.txt("admin_code_MAAT-AAAA-2222").isEmpty())
        assertTrue("the used code is not listed either", a.txt("admin_code_MAAT-CCCC-4444").isEmpty())
        assertNull("ولا زرار نسخ لكود مش معروض", a.renderedActions["admin_code_copy_MAAT-AAAA-2222"])
    }

    @Test fun generatingForChosenStudentsMakesOneCodeEachAndShowsItOnce() {
        val (fb, a) = admin()
        // الطالب التاني خريج في ملفه، فالكود بتاعه كود خريج من غير جامعة.
        // The second student is a graduate in their own file, so their code is a graduate code with
        // no university.
        fb.users[1] = fb.users[1].copy(university = com.maat.legal.data.Universities.GRADUATE)
        fb.push()
        val before = fb.codes.size
        a.press("admin_gen_selected")
        val dlg = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        dlg.listView.performItemClick(null, 0, dlg.listView.getItemIdAtPosition(0))
        dlg.listView.performItemClick(null, 1, dlg.listView.getItemIdAtPosition(1))
        dlg.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        // زرار النافذة بيبعت رسالة للطابور الأول وبعدها بينادي معالجه، فمن غير ما الطابور يتحرك
        // المعالج ما بيتناداش خالص — وده اللي كان بيخلي سطر الحالة يفضل سطر الأعداد العادي.
        // The window's button posts a message before it calls its handler, so without the queue moving
        // the handler never runs at all — which is why the status stayed on the plain counts line.
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val made = fb.codes.drop(before)
        // سطر الحالة معاه في الرسالة عشان يبان الفرق بين «الاختيار ضاع» و«مفيش طلاب في القايمة».
        // The status line rides along in the message so "the selection was lost" and "the list had no
        // students" can be told apart.
        assertEquals("كود لكل طالب مختار — admin_status: " + a.txt("admin_status"), 2, made.size)
        assertEquals(
            "الأكواد بإيميلات الطالبين المختارين",
            setOf("a@example.com", "b@example.com"),
            made.map { it.email }.toSet()
        )
        val grad = made.first { it.email == "b@example.com" }
        assertEquals("كود الخريج نوعه خريج", AccessCode.TYPE_GRADUATE, grad.type)
        assertTrue("وكود الخريج من غير جامعة", grad.university.isEmpty())
        // الفهرس اتكتب: الكود بيوصل لإيميل صاحبه من غير تسجيل دخول.
        // The index is written: the code reaches its owner's address without signing in.
        made.forEach { c -> assertEquals("الفهرس فيه إيميل صاحب الكود", c.email, fb.codeIndex[c.code]) }
        // الكود بيتعرض مرة واحدة على الشاشة، ومعاه إيميل صاحبه وزرار نسخ باسم بيتقال.
        // The code shows once on the screen, with its owner's address and a copy button that is named.
        made.forEach { c ->
            assertTrue("الكود ${c.code} معروض", a.txt("admin_code_${c.code}").contains(c.code))
            // البريد بقى في سطر لوحده بعنوانه، مش ملزوق في سطر الكود.
            // The address is now on its own labelled line, not glued to the code's line.
            assertFalse("وسطر الكود مفيهوش بريد", a.txt("admin_code_${c.code}").contains("@"))
            assertTrue(
                "وصاحب الكود في سطر منفصل",
                a.txt("admin_code_owner_${c.code}").contains(c.email)
            )
            assertTrue(
                "وزرار نسخ باسم بيتقال",
                a.renderedActions["admin_code_copy_${c.code}"]?.description.orEmpty().isNotBlank()
            )
        }
        // وأي تحديث تاني بيشيله من الشاشة.
        // Any other refresh takes them off the screen.
        a.press("admin_backfill")
        made.forEach { c ->
            assertTrue("الكود ${c.code} اتشال بعد التحديث", a.txt("admin_code_${c.code}").isEmpty())
            assertTrue("وسطر صاحبه اتشال معاه", a.txt("admin_code_owner_${c.code}").isEmpty())
        }
    }

    @Test fun theSearchByCodeFindsTheStudent() {
        val (fb, a) = admin()
        fb.codeIndex["MAAT-AAAA-2222"] = "a@example.com"
        a.press("admin_find_code")
        val dlg = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        val box = dlg.window?.decorView?.findViewWithTag("admin_code_field") as android.widget.EditText
        box.setText("MAAT-AAAA-2222")
        dlg.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        val found = (dlg.window?.decorView?.findViewWithTag("admin_code_message") as android.widget.TextView).text.toString()
        assertTrue("بيجيب اسم صاحب الكود: $found", found.contains("أحمد"))
        assertTrue("ومعاه إيميله: $found", found.contains("a@example.com"))
        // كود مش موجود ليه سطره، والنافذة تفضل مفتوحة.
        // A code that is not there has its own line, and the window stays open.
        box.setText("MAAT-ZZZZ-9999")
        dlg.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        val missing = (dlg.window?.decorView?.findViewWithTag("admin_code_message") as android.widget.TextView).text.toString()
        assertTrue("بيقول مفيش حساب بالكود ده: $missing", missing.contains("مفيش حساب بالكود ده"))
        assertTrue("والنافذة لسه مفتوحة", dlg.isShowing)
    }

    /**
     * العيب اللي لقاه الدكتور: حساب سلّم الامتحان وبعدين بقى معلم، فكان بيفضل في قايمة الطلاب
     * وفي عدّ التسليمات. المفروض يختفي من الاتنين، والعدّ ينزل.
     */
    @Test fun anAccountThatBecameATeacherLeavesTheStudentsListAndTheCount() {
        val fake = AdminFake(SignedInUser("me", TEST_ADMIN_EMAIL, "يوسف"))
        fake.users.add(UserRow("u9", "mrymalbrbyr7@gmail.com", "مريم", false, null))
        fake.subs = listOf(
            SubmissionRow("s1", "u1", "x", "a@example.com", null, null, listOf(SubmittedAnswer("q", "q", "a")), null),
            SubmissionRow("s9", "u9", "x", "mrymalbrbyr7@gmail.com", null, null, listOf(SubmittedAnswer("q", "q", "a")), null)
        )
        SubmissionService.backend = fake
        // نفس اللي admin() بيعمله: الدور من مستند الصلاحية في الكاش قبل فتح الشاشة.
        // What admin() does: the role from the permission document, in the cache, before the screen opens.
        Accounts.store(ctx, fake.user!!, AccountState(false, false, null, true))
        var a = Robolectric.buildActivity(AdminActivity::class.java).setup().get()
        // قبل ما تبقى معلم: ظاهرة في القايمة وفي العدّ.
        // Before becoming a teacher: in the list and in the count.
        assertTrue(a.txt("stu_line_u9").contains("مريم"))
        assertTrue("four students, one of them took the exam",
            a.txt("admin_students_count").contains("٤"))

        // وبعد ما اتضافت في teachers: بتختفي، والعدّ ينزل، وتسليمها مش بيتعدّ.
        // After the teachers document exists: she is gone, the count drops, and her submission is
        // not counted.
        fake.teacherEmails.add("mrymalbrbyr7@gmail.com")
        a = Robolectric.buildActivity(AdminActivity::class.java).setup().get()
        assertEquals("", a.txt("stu_line_u9"))
        assertTrue("the count drops to three students",
            a.txt("admin_students_count").contains("٣"))
        // «أدّى الاختبار: ١» مش ٢: تسليمها مش بيتعدّ بعد ما بقت معلم.
        // "took the exam: 1", not 2: her submission is not counted once she is a teacher.
        assertTrue(a.txt("admin_students_count").contains("أدّى الاختبار: ١"))
    }

    /**
     * الشاشة بتسمع مش بتقرا مرة واحدة: الحساب لما بيبقى معلم وهو مفتوح على الشاشة،
     * القايمة والعدّ بيتحدّ ثوا لوحدهم من غير ما المستخدم يعمل تحديث.
     */
    @Test fun aRoleChangeArrivesWhileTheScreenIsOpen() {
        val fake = AdminFake(SignedInUser("me", TEST_ADMIN_EMAIL, "يوسف"))
        fake.users.add(UserRow("u9", "mrymalbrbyr7@gmail.com", "مريم", false, null))
        SubmissionService.backend = fake
        Accounts.store(ctx, fake.user!!, AccountState(false, false, null, true))
        val a = Robolectric.buildActivity(AdminActivity::class.java).setup().get()
        assertTrue(a.txt("stu_line_u9").contains("مريم"))

        // الدور اتغيّر في Firestore والشاشة مفتوحة: مفيش refresh، والمفروض تتحدّث لوحدها.
        // The role changed in Firestore with the screen open: no refresh, and it must update itself.
        fake.teacherEmails.add("mrymalbrbyr7@gmail.com")
        fake.push()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals("", a.txt("stu_line_u9"))
        assertTrue(a.txt("admin_students_count").contains("٣"))
    }

    @Test fun approveRejectSuspendAndDeleteWork() {
        val (fb, a) = admin()
        // الاعتماد بيسأل عن دروس المعلم؛ الاختبار بيحط البديل مكان النافذة ويدّي درس واحد.
        // Approval asks for the teacher's lessons; the test stands in for the dialog and answers one.
        com.maat.legal.ui.TeacherLessonsDialog.override = { _, _, _, onPicked -> onPicked(listOf("ll-01")) }
        a.press("req_approve_u3")
        assertEquals(listOf("c@example.com"), fb.approved)
        assertEquals(listOf("ll-01"), fb.teacherLessons["c@example.com"])
        assertNull(a.v("req_line_u3"))
        a.press("stu_suspend_u1")
        assertEquals(listOf("u1" to true), fb.suspendCalls)
        assertNotNull(a.v("stu_unsuspend_u1"))
        a.press("stu_delete_u1")
        assertTrue(fb.deleted.isEmpty()) // needs the confirmation first
        val d = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        assertTrue(d.findViewById<TextView>(android.R.id.message)!!.text.contains("لن يُحذف"))
        d.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals(listOf("u1"), fb.deleted)
        assertTrue(a.txt("admin_status").contains("لم يُحذف"))
    }

    @Test fun cancelOnDeleteDeletesNothing() {
        val (fb, a) = admin()
        a.press("stu_delete_u2")
        (org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog)
            .getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE).performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue(fb.deleted.isEmpty())
    }

    @Test fun aStudentCannotUseTheDashboard() {
        SubmissionService.backend = AdminFake(SignedInUser("u1", "a@example.com"))
        val a = Robolectric.buildActivity(AdminActivity::class.java).setup().get()
        assertNotNull(a.v("admin_denied")); assertNull(a.v("admin_refresh"))
    }

    @Test fun anUnverifiedAdminIsToldTheEmailNeedsActivating() {
        // الحساب أدمن في الكاش، بس إيميله مش موثّق: القواعد بترفض كل قراءة، والشاشة لازم تقول السبب
        // بدل ما تفضل على «جاري التحميل» أو تطبع الرمز لوحده.
        // The account is the admin in the cache but its email is not verified: the rules refuse every
        // read, and the screen must say why instead of sitting on "loading" or printing the code alone.
        val fb = AdminFake(SignedInUser("adm", TEST_ADMIN_EMAIL))
        fb.verified = false
        fb.watchFailure = IllegalStateException("PERMISSION_DENIED")
        SubmissionService.backend = fb
        Accounts.store(ctx, fb.user!!, AccountState(false, false, null, true))
        val a = Robolectric.buildActivity(AdminActivity::class.java).setup().get()
        val line = a.txt("admin_status")
        assertTrue("السبب بالنص: $line", line.contains(ctx.getString(R.string.rules_email_unverified)))
        assertTrue("والرمز الحقيقي معاه: $line", line.contains("PERMISSION_DENIED"))
    }

    @Test fun aRefusedAdminLoadOnAVerifiedAccountNamesTheMissingPermission() {
        val fb = AdminFake(SignedInUser("adm", TEST_ADMIN_EMAIL))
        fb.watchFailure = IllegalStateException("PERMISSION_DENIED")
        SubmissionService.backend = fb
        Accounts.store(ctx, fb.user!!, AccountState(false, false, null, true))
        val a = Robolectric.buildActivity(AdminActivity::class.java).setup().get()
        val line = a.txt("admin_status")
        assertTrue("السبب بالنص: $line", line.contains(ctx.getString(R.string.rules_role_missing)))
        assertTrue("والرمز الحقيقي معاه: $line", line.contains("PERMISSION_DENIED"))
    }

    @Test fun aStudentWithAnUnverifiedEmailIsToldWhichCauseItIs() {
        // مش أدمن ومش موثّق: السطر بيقول الإيميل مش موثّق، مش «اللوحة للمدير فقط» اللي بتخفي السبب.
        // Not the admin and not verified: the line says the email is unverified, not "admin only",
        // which hid the real cause.
        val fb = AdminFake(SignedInUser("u1", "a@example.com"))
        fb.verified = false
        SubmissionService.backend = fb
        val a = Robolectric.buildActivity(AdminActivity::class.java).setup().get()
        assertNotNull(a.v("admin_denied"))
        assertEquals(ctx.getString(R.string.admin_needs_verified_email), a.txt("admin_denied"))
        assertNull(a.v("admin_refresh"))
    }

    @Test fun anAdminWhoVerifiedInTheMailboxGetsInAfterTheRefresh() {
        // التوثيق بيتم من البريد، والتطبيق مش بيعرف بيه غير بعد ما الحساب والتوكن يتحدثوا: الكاش
        // لسه بيقول «مش موثّق»، وبعد التحديث الحساب بيتقرا من السحابة وبيبان إنه أدمن.
        // Verification happens in the mailbox and the app learns of it only once the account and its
        // token are refreshed: the cache still says "not verified", and after the refresh the cloud
        // read says the account is the admin.
        SubmissionService.onlineOverride = true
        val fb = AdminFake(SignedInUser("adm", TEST_ADMIN_EMAIL))
        fb.verified = false
        fb.verifiedAfterReload = true
        fb.accountState = AccountState(false, false, null, true)
        SubmissionService.backend = fb
        val a = Robolectric.buildActivity(AdminActivity::class.java).setup().get()
        assertEquals("الحساب اتحدّث مرة", 1, fb.reloads)
        assertTrue("اللوحة اتفتحت: " + a.txt("admin_note"), a.txt("admin_note").isNotEmpty())
        assertTrue("ومافيش سطر رفض باقي", a.txt("admin_denied").isEmpty())
    }

    @Test fun anOwnerEmailInTheBuildListReadsAsTeacher() {
        // قايمة المالكين جاية من البناء، والفحص هنا على القايمة نفسها مش على قيمة البناء.
        // The owner list comes from the build; this checks the list itself, not the build's value.
        assertTrue(Accounts.isOwnerIn("doc@example.com,mariam@example.com", "Doc@Example.com"))
        assertTrue(Accounts.isOwnerIn(" doc@example.com ; mariam@example.com ", "mariam@example.com"))
        assertFalse(Accounts.isOwnerIn("", "doc@example.com"))
        assertFalse(Accounts.isOwnerIn("doc@example.com", null))
        assertFalse(Accounts.isOwnerIn("doc@example.com", "student@example.com"))
    }

    @Test fun accountCacheDrivesRoleAndSuspension() {
        val u = SignedInUser("u9", "T@Example.com")
        assertFalse(Accounts.isTeacher(ctx, u.email))
        Accounts.store(ctx, u, AccountState(true, true, "approved"))
        assertTrue(Accounts.isTeacher(ctx, u.email)); assertTrue(Accounts.isSuspended(ctx, "u9"))
        assertEquals("المعلم", StudentProfile.roleName(ctx, u.email))
        Accounts.store(ctx, u, AccountState(false, false, null))
        assertFalse(Accounts.isTeacher(ctx, u.email)); assertNull(Accounts.requestStatus(ctx, "u9"))
        // الدور بقى بالمعرّف: الكاش بيقول أدمن ولا لأ.
        // The role is keyed by id now: the cache says whether this account is the admin.
        assertFalse(Accounts.isAdmin(ctx, "u9"))
        Accounts.store(ctx, u, AccountState(false, false, null, true))
        assertTrue(Accounts.isAdmin(ctx, "u9"))
    }
    @Test fun suspendedStudentCannotOpenALesson() {
        val fb = AdminFake(SignedInUser("u7", "s@example.com")); SubmissionService.backend =fb
        Accounts.store(ctx, fb.user!!, AccountState(true, false, null))
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        val first = LessonGate.curriculumLessons(ctx).first { it.available }.lessonId!!
        val i = android.content.Intent(ctx, com.maat.legal.ui.LessonActivity::class.java).putExtra(com.maat.legal.ui.LessonActivity.EXTRA_LESSON_ID, first)
        val a = Robolectric.buildActivity(com.maat.legal.ui.LessonActivity::class.java, i).setup().get()
        assertEquals("account_suspended", a.ui.notice?.tag)
    }

    @Test fun verifyingPickedStudentsTouchesOnlyThem() {
        // التوثيق بقى بالاختيار: الطالب اللي مش موثّق بس هو اللي بيتوثّق، والتانيين مايتلمسوش.
        // Verification is by choice now: only the unverified student is verified, and the others are
        // left alone.
        val (fb, a) = admin()
        fb.users[1] = fb.users[1].copy(verified = false)
        fb.push()
        a.press("admin_verify_selected")
        val dlg = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        // كل صف بيتقرا كامل: الاسم، الإيميل، الجامعة، وحالة التوثيق.
        // Every row reads in full: the name, the address, the university and the verification state.
        val label = dlg.listView.getItemAtPosition(1).toString()
        assertTrue("سطر الطالب فيه إيميله: $label", label.contains("b@example.com"))
        assertTrue("وفيه حالة التوثيق: $label", label.contains("مش موثّق"))
        val verifiedLabel = dlg.listView.getItemAtPosition(0).toString()
        assertTrue("والمتوثّق سطره بيقول موثّق: $verifiedLabel", verifiedLabel.contains("موثّق"))
        dlg.listView.performItemClick(null, 1, dlg.listView.getItemIdAtPosition(1))
        dlg.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals("اتوثّق المختار بس", listOf("u2"), fb.verifiedUids)
    }

    @Test fun theAdminChangesAStudentUniversity() {
        // الجامعة بتتعدل من لوحة الإدارة، ومن كل الجامعات مش من محافظة الطالب.
        // The university is edited from the dashboard, from every university and not the student's
        // governorate's.
        val (fb, a) = admin()
        a.press("stu_university_u1")
        val dlg = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        val list = com.maat.legal.data.Universities.choices()
        val at = list.indexOf("جامعة عين شمس")
        assertTrue("القايمة فيها جامعة من محافظة تانية", at > 0)
        assertEquals("والسطر بيقول اسمها", "جامعة عين شمس", dlg.listView.getItemAtPosition(at).toString())
        dlg.listView.performItemClick(null, at, dlg.listView.getItemIdAtPosition(at))
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals("الجامعة اتكتبت للطالب ده", "u1" to "جامعة عين شمس", fb.universitySet)
    }

    @Test fun aTeacherGetsATeacherCodeAndTheTypeIsWrittenInEnglish() {
        val (fb, a) = admin()
        // u2 بقى مدرّس، فبيظهر في اختيار المدرسين مش في اختيار الطلاب.
        // u2 is a teacher now, so they show in the teachers' picker and not in the students' one.
        fb.teacherEmails += "b@example.com"
        fb.push()
        a.press("admin_gen_teachers")
        val dlg = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        assertEquals("المدرّس بس في قايمة المدرسين", 1, dlg.listView.count)
        dlg.listView.performItemClick(null, 0, dlg.listView.getItemIdAtPosition(0))
        dlg.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val made = fb.codes.last()
        assertEquals("نوع كود المدرّس teacher", AccessCode.TYPE_TEACHER, made.type)
        assertTrue("ومفيش جامعة على كود المدرّس", made.university.isEmpty())
        assertEquals("والكود اتحجز لصاحبه", "b@example.com", made.email)
        // النوع بيتكتب بالإنجليزي جنب الرقم، ومفيش «كود الطالب» على كود المدرّس.
        // The type is written in English next to the number, and a teacher's code is not called a
        // student code.
        val line = a.txt("admin_code_${made.code}")
        assertTrue("the type is on the line: " + line, line.contains("teacher"))
        assertFalse("and it is not called a student code: " + line, line.contains("student"))
        // وقايمة الطلاب ما بقتش فيها المدرّس.
        // And the students' picker no longer holds the teacher.
        a.press("admin_gen_selected")
        val students = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        assertEquals("الطلاب بس في قايمة الطلاب", 2, students.listView.count)
        students.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).performClick()
    }

    @Test fun verifyingPickedTeachersWritesTheirFiles() {
        val (fb, a) = admin()
        fb.teacherEmails += "b@example.com"
        fb.push()
        a.press("admin_verify_teachers")
        val dlg = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        assertEquals("المدرّس بس في القايمة", 1, dlg.listView.count)
        dlg.listView.performItemClick(null, 0, dlg.listView.getItemIdAtPosition(0))
        dlg.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals("اتوثّق المدرّس المختار", listOf("u2"), fb.verifiedUids)
    }

    @Test fun theCodesCountNamesTheThreeTypesInEnglish() {
        // سطر العد بيسمّي التلاتة أنواع بالإنجليزي: student وgraduate وteacher.
        // The count line names all three types in English: student, graduate and teacher.
        val (_, a) = admin()
        val line = a.txt("admin_codes_count")
        assertTrue("the students are counted: " + line, line.contains("student"))
        assertTrue("the graduates are counted: " + line, line.contains("graduate"))
        assertTrue("the teachers are counted: " + line, line.contains("teacher"))
        assertTrue("and the numbers are Arabic digits: " + line, line.contains("١"))
    }

    /**
     * اعتماد من غير دروس: المعلم بيتسجل بإيميله عادي، بس مابيشوفش تسليمات، والشاشة بتقول للأدمن كده.
     * Approving with no lessons: the teacher is recorded by email all the same, sees no submissions,
     * and the screen says so.
     */
    @Test fun approvingWithoutLessonsStillRecordsTheTeacher() {
        val (fb, a) = admin()
        com.maat.legal.ui.TeacherLessonsDialog.override = { _, _, _, onPicked -> onPicked(emptyList()) }
        a.press("req_approve_u3")
        assertEquals(listOf("c@example.com"), fb.approved)
        assertEquals(emptyList<String>(), fb.teacherLessons["c@example.com"])
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue(a.txt("admin_status").contains("من غير دروس"))
    }
}
