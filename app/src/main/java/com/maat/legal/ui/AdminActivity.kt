package com.maat.legal.ui

import android.os.Bundle
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.lifecycleScope
import com.maat.legal.ui.compose.AdminScreen
import com.maat.legal.ui.compose.AdminSection
import com.maat.legal.ui.compose.AssignAction
import com.maat.legal.ui.compose.AssignCard
import com.maat.legal.R
import com.maat.legal.lessons.TeacherLessons
import com.maat.legal.lessons.AccessCode
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.CodeTarget
import com.maat.legal.lessons.SubmissionRow
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.TeacherRequest
import com.maat.legal.lessons.UserRow
import com.maat.legal.util.dp
import com.maat.legal.util.toArabicDigits
import kotlinx.coroutines.launch

/**
 * The admin dashboard: pending teacher requests (approve or reject) and every registered student with
 * their exam state, a suspend switch and a delete. Only the admin account can use it; the Firestore rules enforce that.
 */
class AdminActivity : BaseActivity() {

    private companion object {
        /** عدد الأجزاء اللي الشاشة بتستناها قبل ما ترسم: الطلبات، الطلاب، التسليمات، المعلمين. */
        const val PARTS = 4
    }

    private var busy = false
    /** الشاشة بترسم: سطر الحالة، زرار التحديث، وقسمين. */
    private val status = mutableStateOf("")
    private val note = mutableStateOf<String?>(null)
    private val topActions = mutableStateOf<List<AssignAction>>(emptyList())
    private val sections = mutableStateOf<List<AdminSection>>(emptyList())
    /** سطور وأزرار الشاشة بالاسم، عشان الاختبارات تقرا اللي قارئ الشاشة بيقراه. */
    val renderedLines = LinkedHashMap<String, String>()
    val renderedActions = LinkedHashMap<String, AssignAction>()

    /** صاحب استماع الأكواد وإيميلات المعلمين: بيجمع الـFlowين ويحفظ الحالة. */
    /** The owner of the codes and teacher-emails watch: it collects the two Flows and keeps the state. */
    private val codesViewModel: AdminCodesViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: backdrop, bar and content in a single composition.
        setScreenContent { AdminScreen( note = note.value, status = status.value, topActions = topActions.value, sections = sections.value ) }
        title = getString(R.string.admin_heading)
        val user = SubmissionService.backend.currentUser()
        if (user == null) { showDenied(getString(R.string.admin_denied)); return }
        if (Accounts.isAdmin(this, user.uid)) { enterAdmin(); return }
        // مش أدمن في الكاش. السطر بيتقال على طول، وبعده الحساب والتوكن بيتحدثوا مرة: التوثيق اللي
        // بيتم من البريد مش بيوصل للتطبيق غير بعد التحديث ده، فمن غيره حساب اتوثّق فعلاً يفضل
        // بيتقال له إن إيميله مش موثّق. وبعد التحديث الحساب بيتقرا من السحابة مرة قبل ما «مش أدمن»
        // يبقى الجواب النهائي، لأن الصلاحية ممكن تكون اتضافت بعد آخر مزامنة.
        // Not the admin in the cache. The line goes up at once, then the account and its token are
        // refreshed once: a verification done in the mailbox reaches the app only after that refresh,
        // so without it an account that is verified is still told its email is not. After the refresh
        // the account is read from the cloud once before "not the admin" is the final answer, because
        // the permission may have been added after the last sync.
        showDenied(AdminErrors.deniedLine(this, SubmissionService.backend.isEmailVerified()))
        SubmissionService.backend.reloadUser {
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (!SubmissionService.backend.isEmailVerified()) {
                    showDenied(AdminErrors.deniedLine(this, verified = false))
                    return@runOnUiThread
                }
                Accounts.sync(this) {
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        if (Accounts.isAdmin(this, user.uid)) enterAdmin()
                        else showDenied(getString(R.string.admin_denied))
                    }
                }
            }
        }
    }

    /** سطر الرفض اللي الشاشة بتفتح بيه، ومقروء بالصوت. / The refusal line the screen opens with, read aloud. */
    private fun showDenied(line: String) {
        renderedLines["admin_denied"] = line
        status.value = line
    }

    /** اللوحة نفسها: الملاحظة، وزرار التحديث، والتحميل. / The board itself: the note, the refresh, and the load. */
    private fun enterAdmin() {
        // سطر الرفض اللي اتقال قبل التحديث بيتشال، عشان الشاشة مايفضلش فيها سبب مابقاش صحيح.
        // The refusal line said before the refresh is removed, so the screen keeps no cause that is
        // no longer true.
        renderedLines.remove("admin_denied")
        val adminNote = getString(R.string.admin_note)
        renderedLines["admin_note"] = adminNote
        note.value = adminNote
        say(getString(R.string.admin_loading))
        // الاستماع بيتجمع من onCreate مش من onStart: المستمعين زمان كانوا بيتسجلوا في onCreate ويفضلوا
        // شغالين لحد onDestroy، والرسم لازم يشوف الأكواد قبل الأربع أجزاء زي ما كان.
        // The watch is collected from onCreate, not onStart: the listeners used to be registered in
        // onCreate and stay until onDestroy, and the draw has to see the codes before the four parts as
        // it did.
        lifecycleScope.launch {
            codesViewModel.state.collect { state ->
                if (isFinishing || isDestroyed) return@collect
                // الأكواد وإيميلات المعلمين: كل واحد بيوصل لوحده، والرسم بيحاول بعد كل واحد زي ما كان.
                // The codes and the teacher emails arrive one at a time, and the draw is attempted after
                // each of them the way it was.
                // نتيجة استماع قديم بتترمي: الحالة بتحمل جيلها، والجيل اللي بتتقارن بيه بيتقرا من
                // الـViewModel وقت المقارنة نفسها، مش من نسخة محفوظة في الشاشة — start() بتنشر الحالة
                // وبتنشر نتيجتها قبل ما ترجع، فالنسخة اللي بتتحفظ بعدها بتكون ورا الحدث.
                // An old watch's answer is dropped: the state carries its generation, and the generation
                // it is compared with is read from the ViewModel at the moment of the comparison, not from
                // a copy kept in the screen — start() publishes the state and its answer before it
                // returns, so a copy saved afterwards is behind the event.
                state.codes?.let { r ->
                    if (state.belongsTo(codesViewModel.currentGeneration)) {
                        r.fold({ snapCodes = it; codesError = null }, { codesError = AdminErrors.code(this@AdminActivity, it) })
                    }
                }
                state.teacherEmails?.let { r ->
                    onPart({ state.belongsTo(codesViewModel.currentGeneration) }, r, R.string.admin_part_teachers) { snapTeachers = it }
                }
                maybeRender()
            }
        }
        val refresh = getString(R.string.admin_refresh)
        topActions.value = listOf(AssignAction(refresh, refresh) { load() })
        load()
    }

    /** سطر الحالة بيتعلن لوحده لما يتغير. */
    private fun say(s: String) {
        val changed = status.value != s
        status.value = s
        renderedLines["admin_status"] = s
        // السطر بيتقال بالصوت كمان، مش بس بيتغيّر على الشاشة: الأدمن بيدوس زرار وبيستنى يسمع النتيجة،
        // ولو الإعلان اتكل على سطر الشاشة لوحده ممكن ما يتقالش. وبيتنطق بس لما النص يتغيّر، عشان
        // التحديثات اللي بتوصل من فايرستور ما تعيدش نفس السطر كل شوية.
        // The line is spoken too, not only changed on screen: the admin presses a button and waits to
        // hear the result, and relying on the screen line alone can leave it unspoken. It is only
        // spoken when the text actually changes, so Firestore updates do not repeat the same line.
        if (changed) com.maat.legal.util.AccessibilityHelper.announce(this, s)
    }

    /**
     * الشاشة بتسمع على Firestore بدل ما تقرا مرة واحدة: الأربع مجموعات (الطلاب، التسليمات،
     * طلبات المعلمين، المعلمين) كلها مستمعات، وأي تغيير بيوصل لوحده. الرسم بيحصل لما الأربعة
     * يكون عندهم نسخة، وبعد كده مع كل تحديث من أي واحد فيهم.
     */
    private var detach: List<() -> Unit> = emptyList()
    /**
     * رقم التحميل الحالي. كل مستمع بيمسك الرقم اللي اتولد فيه، وردّ جاي من تحميل قديم بيتشال بدل ما
     * يعدّ في الجديد — من غير كده ردود قديمة بتوصل بعد التحديث فبتخلي الشاشة ترسم تاني وتسطر
     * «تم حذف ...» اللي كان المفروض يفضل على الشاشة.
     */
    private var loadGen = 0

    private var pendingThen: String? = null
    private var snapRequests: List<TeacherRequest>? = null
    private var snapUsers: List<UserRow>? = null
    private var snapSubs: List<SubmissionRow>? = null
    private var snapTeachers: Set<String>? = null
    /** الأكواد اللي اتولدت دلوقتي: بتتعرض مرة واحدة بعد التوليد، وأي تحديث تاني بيشيلها من الشاشة. */
    private var generated: List<AccessCode> = emptyList()
    /** الأكواد اللي لسه مااستعملتش. مش جزء من شرط الرسم: لو فشلت، الشاشة بترسم الباقي وتحط سطر. */
    private var snapCodes: List<AccessCode>? = null
    private var codesError: String? = null
    private val failedParts = LinkedHashSet<String>()
    private var lastError: Throwable? = null
    /** عدد الأجزاء اللي ردّت لحد دلوقتي، وصلت أو فشلت. / How many parts have answered so far, arrived or failed. */
    private var reported = 0

    private fun load(then: String? = null, keepGenerated: Boolean = false) {
        if (busy) {
            // تحميل شغال دلوقتي، والرسم بتاعه لسه مجاش: السطر اللي جاي مع التحميل ده بيتحفظ ويتقال
            // مع الرسم الجاي بدل ما يتشال، وإلا «تم حذف ...» تضيع والإجراء يبان كأنه ما حصلش.
            // A load is in flight and has not drawn yet: the line that came with this call is kept and
            // said with the next draw instead of being dropped, otherwise "deleted ..." is lost and the
            // action looks like it never happened.
            if (then != null) pendingThen = then
            return
        }
        busy = true
        pendingThen = then
        // الأكواد اللي اتولدت بتتشال مع أي تحديث، إلا التحديث اللي جاي بعد التوليد نفسه.
        // The generated codes are cleared on any refresh, except the one that follows generation itself.
        if (!keepGenerated) generated = emptyList()
        say(getString(R.string.admin_loading))
        detachAll()
        snapRequests = null; snapUsers = null; snapSubs = null; snapTeachers = null
        snapCodes = null; codesError = null
        failedParts.clear(); lastError = null
        reported = 0
        val gen = ++loadGen
        val b = SubmissionService.backend
        // الأكواد وإيميلات المعلمين بقوا من الـViewModel، وبيبدأوا الأول زي ما كانوا عشان ردهم يوصل
        // قبل الأربع أجزاء: لو وصل بعدهم كان بيرسم الشاشة مرة تانية بعد الرسم اللي حط سطر «تم حذف ...»
        // فيمسحه ويرجع سطر الأعداد.
        // The codes and the teacher emails come from the ViewModel now, and they start first as they
        // did so their answer lands before the four parts: arriving after them made the screen draw a
        // second time, after the draw that put "deleted ..." up, and wiped it back to the counts line.
        codesViewModel.start()
        detach = listOf(
            b.watchAdminRequests { r -> onPart({ gen == loadGen }, r, R.string.admin_part_requests) { snapRequests = it } },
            b.watchAdminUsers { r -> onPart({ gen == loadGen }, r, R.string.admin_part_users) { snapUsers = it } },
            b.watchAdminSubmissions { r -> onPart({ gen == loadGen }, r, R.string.admin_part_submissions) { snapSubs = it } }
        )
    }

    private fun detachAll() {
        detach.forEach { d -> try { d() } catch (e: Throwable) {
            // شيل المستمعين وقت الخروج: اللي اتشال قبل كده مالوش نداء تاني.
            // Detaching listeners on exit: one already detached has nothing left to remove.
        } }
        detach = emptyList()
    }

    override fun onDestroy() {
        detachAll()
        super.onDestroy()
    }

    /**
     * جزء وصل (أو فشل): بيتسجل، والرسم بيحصل لما الأربعة يوصلوا. الحارس بيوصل مع الجزء نفسه، وبيتقرأ
     * على خيط الواجهة وقت الحساب — فالرد اللي جاي من تحميل قديم بيتشال قبل ما يعدّ في الجديد.
     * One part arrived or failed; drawing waits for all four. The guard comes with the part itself and is
     * read on the UI thread at the moment of the count, so an answer from an old load is dropped before it
     * counts into the new one.
     */
    private fun <T> onPart(valid: () -> Boolean, r: Result<T>, partName: Int, keep: (T) -> Unit) {
        runOnUiThread {
            if (!valid()) return@runOnUiThread
            if (isFinishing || isDestroyed) return@runOnUiThread
            reported++
            r.fold({ keep(it) }, { failedParts += getString(partName); lastError = it })
            maybeRender()
        }
    }

    private fun maybeRender() {
        // الشاشة بترسم لما الأربع أجزاء ترد كلها: اللي وصلت نسختها، واللي فشلت اتسجل اسمها. ولو
        // كلهم فشلوا لازم برضه يظهر سطر يقول السبب، وإلا الشاشة تفضل على «جاري التحميل» من غير أي
        // تفسير — وده بالظبط اللي بيحصل لما الحساب يترفض من القواعد.
        // The screen draws once all four parts have answered: the ones that arrived carry their copy,
        // and the ones that failed have their name recorded. If every one of them failed, a line must
        // still say why, or the screen sits on "loading" with no explanation at all — which is
        // exactly what happens when the rules refuse the account.
        if (reported < PARTS) return
        busy = false
        if (failedParts.isNotEmpty()) {
            val err = lastError ?: IllegalStateException("UNKNOWN")
            say(getString(
                R.string.admin_load_failed_parts,
                failedParts.joinToString(getString(R.string.admin_parts_sep)),
                AdminErrors.code(this, err)
            ))
            return
        }
        val requests = snapRequests ?: return
        val users = snapUsers ?: return
        val subs = snapSubs ?: return
        val teachers = snapTeachers ?: return
        val then = pendingThen
        pendingThen = null
        render(requests, users, subs, teachers, then)
    }

    private fun render(requests: List<TeacherRequest>, users: List<UserRow>, allSubs:List<SubmissionRow>, teacherEmails: Set<String>, then: String?) {
        // الأدمن نفسه مش طالب، فبيتشال من القائمة بمعرّفه مش بإيميله.
        // The admin is not a student, so they are left out by id, not by email.
        val me = SubmissionService.backend.currentUser()?.uid
        // أي حساب دوره معلم بيخرج من الطلاب ومن عدّ التسليمات، حتى لو سلّم قبل ما يتحوّل لمعلم.
        // Any account whose role is teacher leaves the students list and the submission count, even
        // if it submitted before it became a teacher.
        val students = users.filter { it.uid != me && it.email.lowercase() !in teacherEmails }
            .sortedBy { it.email.lowercase() }
        // المدرّسين: الحسابات اللي إيميلها في مستندات teachers. ليهم كود نوعه teacher، وبادئته ٦٠٠.
        // The teachers: the accounts whose address is in the teachers documents. They get a code whose
        // type is teacher and whose prefix is 600.
        val teachers = users.filter { it.uid != me && it.email.lowercase() in teacherEmails }
            .sortedBy { it.email.lowercase() }
        val studentIds = students.map { it.uid }.toSet()
        val subs = allSubs.filter { it.userId in studentIds }
        val tookExam = subs.filter { it.answers.isNotEmpty() }.map { it.userId }.toSet()
        val took = students.count { it.uid in tookExam }
        val susp = students.count { it.suspended }
        renderedLines.clear(); renderedActions.clear()
        // سطر الملاحظة بيفضل على الشاشة بعد كل تحديث، فبيفضل محفوظ بالاسم كمان.
        // The note line stays on the screen after every refresh, so it stays in the map too.
        note.value?.let { renderedLines["admin_note"] = it }

        // طلبات المعلمين
        // The teacher requests
        val reqLines = ArrayList<String>()
        val reqCards = ArrayList<AssignCard>()
        if (requests.isEmpty()) {
            val line = getString(R.string.admin_requests_none)
            renderedLines["admin_requests_none"] = line
            reqLines += line
        } else {
            reqLines += getString(R.string.admin_requests_count, requests.size.toArabicDigits())
            requests.forEach { rq ->
                val who = rq.name.ifBlank { rq.email }
                val line = getString(R.string.admin_request_line, rq.name.ifBlank { getString(R.string.admin_no_name) }, rq.email)
                renderedLines["req_line_${rq.uid}"] = line
                // السطر بيتقال مرة واحدة جوّه الكارت، فمش بيتكرر فوقه.
                // The line is read once inside the card, so it is not repeated above it.
                val approve = AssignAction(getString(R.string.admin_approve), getString(R.string.admin_approve_desc, who)) { decide(rq, true) }
                val reject = AssignAction(getString(R.string.admin_reject), getString(R.string.admin_reject_desc, who)) { decide(rq, false) }
                renderedActions["req_approve_${rq.uid}"] = approve
                renderedActions["req_reject_${rq.uid}"] = reject
                reqCards += AssignCard(line, listOf(approve, reject))
            }
        }

        // حسابات الطلاب
        // The student accounts
        val stuLines = ArrayList<String>()
        val stuCards = ArrayList<AssignCard>()
        if (students.isEmpty()) {
            val line = getString(R.string.admin_students_none)
            renderedLines["admin_students_none"] = line
            stuLines += line
        } else {
            val count = getString(
                R.string.admin_students_count,
                students.size.toArabicDigits(), took.toArabicDigits(),
                (students.size - took).toArabicDigits(), susp.toArabicDigits()
            )
            renderedLines["admin_students_count"] = count
            stuLines += count
            students.forEach { u ->
                val who = u.name.ifBlank { u.email }
                val exam = getString(if (u.uid in tookExam) R.string.admin_exam_yes else R.string.admin_exam_no)
                val state = getString(if (u.suspended) R.string.admin_state_suspended else R.string.admin_state_active)
                // نوع الحساب في السطر: الخريج ملفه بيقول خريج، مش طالب.
                // The account type in the line: a graduate's file says graduate, not student.
                val type = getString(
                    if (u.university == com.maat.legal.data.Universities.GRADUATE) R.string.university_graduate
                    else R.string.admin_type_student
                )
                val line = getString(R.string.admin_student_line, u.name.ifBlank { getString(R.string.admin_no_name) }, u.email, exam, state, type)
                renderedLines["stu_line_${u.uid}"] = line
                // السطر بيتقال مرة واحدة جوّه الكارت، فمش بيتكرر فوقه.
                // The line is read once inside the card, so it is not repeated above it.
                val actions = ArrayList<AssignAction>()
                val file = AssignAction(getString(R.string.student_file_button), getString(R.string.student_file_open_desc, who)) { openStudentFile(u) }
                renderedActions["stu_file_${u.uid}"] = file
                actions += file
                if (u.suspended) {
                    val a = AssignAction(getString(R.string.admin_unsuspend), getString(R.string.admin_unsuspend_desc, who)) { suspend(u, false) }
                    renderedActions["stu_unsuspend_${u.uid}"] = a
                    actions += a
                } else {
                    val a = AssignAction(getString(R.string.admin_suspend), getString(R.string.admin_suspend_desc, who)) { suspend(u, true) }
                    renderedActions["stu_suspend_${u.uid}"] = a
                    actions += a
                }
                val uni = AssignAction(
                    getString(R.string.admin_pick_university),
                    getString(R.string.admin_pick_university_desc, who)
                ) { pickUniversity(u) }
                renderedActions["stu_university_${u.uid}"] = uni
                actions += uni
                val del = AssignAction(getString(R.string.admin_delete), getString(R.string.admin_delete_desc, who)) { confirmDelete(u) }
                renderedActions["stu_delete_${u.uid}"] = del
                actions += del
                stuCards += AssignCard(line, actions)
            }
        }

        // أكواد الطلاب: العدد اللي لسه مااستعملش، والتوليد لطلاب مختارين، والبحث بالكود، وترحيل
        // الموجودين لموثّق. الأكواد نفسها مش بتتعرض هنا: بتتعرض مرة واحدة وقت التوليد.
        // Student codes: how many are still unused, generation for selected students, the search by
        // code, and the backfill. The codes themselves are not listed here: they show once, when they
        // are generated.
        val codeLines = ArrayList<String>()
        val codeCards = ArrayList<AssignCard>()
        val unused = snapCodes.orEmpty()
        if (codesError != null) {
            val line = getString(R.string.admin_codes_unavailable, codesError)
            renderedLines["admin_codes_unavailable"] = line
            codeLines += line
        } else {
            val line = getString(
                R.string.admin_codes_count,
                (unused.count { it.type == AccessCode.TYPE_STUDENT }).toArabicDigits(),
                (unused.count { it.type == AccessCode.TYPE_GRADUATE }).toArabicDigits(),
                (unused.count { it.type == AccessCode.TYPE_TEACHER }).toArabicDigits()
            )
            renderedLines["admin_codes_count"] = line
            codeLines += line
        }
        // الأكواد اللي اتولدت في التوليد الأخير بس، ومعاها إيميل صاحبها وزرار نسخ.
        // Only the codes from the last generation, with their owner's address and a copy button.
        if (generated.isNotEmpty()) {
            val head = getString(R.string.admin_codes_generated_count, generated.size.toArabicDigits())
            renderedLines["admin_codes_generated_count"] = head
            codeLines += head
            generated.forEach { code ->
                // النوع بيتكتب بالإنجليزي جنب الرقم، مش «كود الطالب» على كل الأكود.
                // The type is written in English next to the number, not "student code" on every code.
                val labelRes = com.maat.legal.util.codeTypeLabelRes(code.type)
                val one = getString(
                    R.string.admin_code_for,
                    if (labelRes != 0) getString(labelRes) else code.type,
                    code.code
                )
                renderedLines["admin_code_${code.code}"] = one
                // صاحب الكود في سطر منفصل بعنوانه: الكود أربعتاشر رقم وبعدهم كلمة نوعه، والبريد مش
                // جزء منه.
                // The code's owner on its own labelled line: the code is fourteen digits and then its type
                // word, and the address is not part of it.
                renderedLines["admin_code_owner_${code.code}"] =
                    getString(R.string.admin_code_owner, code.email)
                val copy = AssignAction(
                    getString(R.string.admin_code_copy),
                    getString(R.string.admin_code_copy_desc, code.code)
                ) { copyCode(code.code) }
                renderedActions["admin_code_copy_${code.code}"] = copy
                codeCards += AssignCard(one, listOf(copy))
            }
        }
        val genSelected = AssignAction(getString(R.string.admin_gen_selected), getString(R.string.admin_gen_selected_desc)) {
            pickStudents(
                students,
                R.string.admin_pick_students,
                R.string.admin_gen_selected,
                R.string.admin_pick_students_none,
                R.string.admin_students_none,
                { u -> (u.name.ifBlank { getString(R.string.admin_no_name) }) + " — " + u.email }
            ) { picked -> generateFor(picked) }
        }
        // توثيق طلاب بعينهم: الأدمن بيختار مين يتوثّق من نفس قايمة الطلاب.
        // Verifying particular students: the admin picks who gets verified from the same student list.
        val verifySelected = AssignAction(
            getString(R.string.admin_verify_selected),
            getString(R.string.admin_verify_selected_desc)
        ) {
            pickStudents(
                students,
                R.string.admin_verify_pick_title,
                R.string.admin_verify_picked,
                R.string.admin_verify_none,
                R.string.admin_students_none,
                { u -> verifyRowLabel(u) }
            ) { picked -> verifyStudents(picked) }
        }
        renderedActions["admin_verify_selected"] = verifySelected
        // نفس الأداتين للمدرّسين: التوليد بيكتب كود نوعه teacher وبادئته ٦٠٠، والتوثيق بيكتب
        // verified لوحده زي الطلاب. الاختيار من قايمة المدرّسين بس.
        // The same two tools for teachers: generation writes a code whose type is teacher with the
        // 600 prefix, and verification writes verified alone, the way it does for students. The
        // picker lists teachers only.
        val genTeachers = AssignAction(
            getString(R.string.admin_gen_teachers),
            getString(R.string.admin_gen_teachers_desc)
        ) {
            pickStudents(
                teachers,
                R.string.admin_pick_teachers,
                R.string.admin_gen_selected,
                R.string.admin_pick_teachers_none,
                R.string.admin_teachers_none,
                { u -> (u.name.ifBlank { getString(R.string.admin_no_name) }) + " — " + u.email }
            ) { picked -> generateFor(picked, teacher = true) }
        }
        val verifyTeachers = AssignAction(
            getString(R.string.admin_verify_teachers),
            getString(R.string.admin_verify_teachers_desc)
        ) {
            pickStudents(
                teachers,
                R.string.admin_verify_pick_teachers,
                R.string.admin_verify_picked,
                R.string.admin_pick_teachers_none,
                R.string.admin_teachers_none,
                { u -> verifyRowLabel(u) }
            ) { picked -> verifyStudents(picked) }
        }
        renderedActions["admin_gen_teachers"] = genTeachers
        renderedActions["admin_verify_teachers"] = verifyTeachers
        val findCode = AssignAction(getString(R.string.admin_find_code), getString(R.string.admin_find_code_desc)) { askCode() }
        val backfill = AssignAction(getString(R.string.admin_backfill), getString(R.string.admin_backfill_desc)) { backfillVerified() }
        renderedActions["admin_gen_selected"] = genSelected
        renderedActions["admin_find_code"] = findCode
        renderedActions["admin_backfill"] = backfill
        codeCards += AssignCard(
            getString(R.string.admin_codes_tools),
            listOf(genSelected, verifySelected, genTeachers, verifyTeachers, findCode, backfill)
        )

        sections.value = listOf(
            AdminSection(getString(R.string.admin_requests_heading), reqLines, reqCards),
            AdminSection(getString(R.string.admin_students_heading), stuLines, stuCards),
            AdminSection(getString(R.string.admin_codes_heading), codeLines, codeCards)
        )
        say(
            then ?: (
                getString(R.string.admin_requests_count, requests.size.toArabicDigits()) + "." +
                    getString(
                        R.string.admin_students_count,
                        students.size.toArabicDigits(), took.toArabicDigits(),
                        (students.size - took).toArabicDigits(), susp.toArabicDigits()
                    )
                )
        )
    }

    /**
     * نافذة اختيار طلاب، واحدة لكل عملية: توليد كود، أو توثيق. السطر بيتكتب باللي العملية محتاجاه،
     * والاختيار متعدد، والاختيار الفاضي مش بيعمل حاجة.
     */
    private fun pickStudents(
        students: List<UserRow>,
        titleRes: Int,
        positiveRes: Int,
        noneRes: Int,
        emptyRes: Int,
        labelOf: (UserRow) -> String,
        onPicked: (List<UserRow>) -> Unit
    ) {
        if (students.isEmpty()) { say(getString(emptyRes)); return }
        val labels = students.map(labelOf).toTypedArray()
        val checked = BooleanArray(students.size)
        // القايمة هي قايمة النافذة نفسها (setAdapter) عشان getListView يرجّعها، والأدابتر أدابترنا:
        // صف بعلامته ومعرّف ثابت، والاختيار متعدد، والمستمع اللي تحت هو اللي بيقلب العلامة والمصفوفة مع بعض.
        // The list is the dialog's own (setAdapter) so getListView returns it, and the adapter is ours:
        // a marked row with a stable id each, in multiple-choice mode, with the listener below flipping
        // the mark and the array together.
        var dlg: AlertDialog? = null
        val rows = CheckedRows(this, labels) { position, value ->
            if (position in checked.indices) {
                checked[position] = value
                dlg?.listView?.setItemChecked(position, value)
            }
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(titleRes)
            .setAdapter(rows, null)
            .setPositiveButton(positiveRes) { _, _ ->
                // الاختيار بيتقري من المصفوفة ومن علامة الصف في القايمة: الضغط بيقلب العلامة في القايمة،
                // والمستمع بيقلب المصفوفة، وأي واحد فيهم بيكفي عشان ما يضيعش اختيار.
                // The choice is read from the array and from the row's mark in the list: a press flips
                // the mark in the list, the listener flips the array, and either one is enough so a
                // choice is never lost.
                val picked = students.filterIndexed { i, _ ->
                    checked[i] || (dlg?.listView?.isItemChecked(i) == true)
                }
                if (picked.isEmpty()) { say(getString(noneRes)); return@setPositiveButton }
                onPicked(picked)
            }
            .setNegativeButton(R.string.admin_pick_cancel, null)
            .create()
        dlg = dialog
        dialog.show()
        dialog.listView?.let { list ->
            list.choiceMode = android.widget.ListView.CHOICE_MODE_MULTIPLE
            list.setOnItemClickListener { _, _, position, _ ->
                if (position !in checked.indices) return@setOnItemClickListener
                checked[position] = !checked[position]
                list.setItemChecked(position, checked[position])
            }
        }
    }

    /**
     * صفوف نافذة اختيار الطلاب: علامة على كل صف، ومعرّف ثابت لكل صف عشان القايمة تفضل عارفة علامة
     * كل صف وهي بتعيد استخدام صفوفها.
     * The student picker's rows: a mark on each row and a stable id per row, so the list keeps each
     * row's mark while it recycles its views.
     */
    private class CheckedRows(
        private val ctx: android.content.Context,
        private val labels: Array<String>,
        private val onToggle: (Int, Boolean) -> Unit
    ) : android.widget.BaseAdapter() {
        private val density = ctx.resources.displayMetrics.density
        override fun getCount(): Int = labels.size
        override fun getItem(position: Int): Any = labels[position]
        override fun getItemId(position: Int): Long = position.toLong()
        override fun hasStableIds(): Boolean = true
        override fun getView(position: Int, convertView: android.view.View?, parent: android.view.ViewGroup): android.view.View {
            val row = convertView as? android.widget.CheckedTextView
                ?: android.widget.CheckedTextView(ctx).apply {
                    setPadding((18 * density).toInt(), (14 * density).toInt(), (18 * density).toInt(), (14 * density).toInt())
                    minHeight = (56 * density).toInt()
                    isFocusable = true
                    setTextAppearance(R.style.Maat_Body)
                }
            row.text = labels[position]
            val list = parent as? android.widget.ListView
            row.isChecked = list?.isItemChecked(position) ?: false
            // الحالة بتتقال بالكلام كمان، مش بالعلامة بس: الدكتور مش شايف العلامة، فلازم يسمع «مختار»
            // أو «غير مختار» بعد كل ضغطة.
            // The state is spoken too, not only drawn: the doctor cannot see the mark, so he has to hear
            // "selected" or "not selected" after every press.
            fun speakState(v: android.widget.CheckedTextView) {
                androidx.core.view.ViewCompat.setStateDescription(
                    v,
                    ctx.getString(if (v.isChecked) R.string.admin_pick_checked else R.string.admin_pick_unchecked)
                )
            }
            speakState(row)
            // الصف نفسه هو اللي بيستقبل اللمس، ومستمع الضغط بتاعه هو اللي بيقلب الحالة. الصف اللي
            // بيتوقف عليه قارئ الشاشة لازم يكون ليه مستمع، وإلا الدبل تاب بينادي performClick على
            // عنصر مالوش مستمع فما بيحصلش حاجة.
            // The row itself takes the touch, and its own click listener flips the state. A row the screen
            // reader stops on must have a listener, or the double tap calls performClick on a view with
            // no listener and nothing happens.
            row.isClickable = true
            row.setOnClickListener {
                val now = !row.isChecked
                row.isChecked = now
                list?.setItemChecked(position, now)
                speakState(row)
                onToggle(position, now)
            }
            return row
        }
    }

    /** سطر الطالب في نافذة التوثيق: الاسم والإيميل والجامعة وحالة التوثيق، مقروء بالكامل. */
    private fun verifyRowLabel(u: UserRow): String {
        val name = u.name.ifBlank { getString(R.string.admin_no_name) }
        val uni = when {
            u.university == com.maat.legal.data.Universities.GRADUATE -> getString(R.string.university_graduate)
            u.university.isBlank() -> getString(R.string.admin_no_university)
            else -> u.university
        }
        val state = getString(if (u.verified) R.string.admin_verified_yes else R.string.admin_verified_no)
        return "$name — ${u.email} — $uni — $state"
    }

    /** توثيق اللي اتحدد بس، والعدد اللي رجع بيتقال. */
    private fun verifyStudents(picked: List<UserRow>) {
        say(getString(R.string.admin_verify_working))
        SubmissionService.backend.adminVerifyStudents(picked.map { it.uid }) { r ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                r.fold(
                    { n -> load(getString(R.string.admin_verify_done, n.toArabicDigits())) },
                    { e -> say(getString(R.string.admin_verify_failed, AdminErrors.code(this, e))) }
                )
            }
        }
    }

    /**
     * جامعة الطالب بتتعدل من هنا، لأنها هي اللي بتحدد بادئة كوده. الاختيار من كل الجامعات، و«خريج»
     * أول اختيار زي شاشة الحساب.
     */
    private fun pickUniversity(u: UserRow) {
        val list = com.maat.legal.data.Universities.choices()
        val current = list.indexOf(u.university)
        try {
            val dlg = AlertDialog.Builder(this)
                .setTitle(R.string.admin_pick_university)
                .setSingleChoiceItems(list.toTypedArray(), current) { d, which ->
                    if (which in list.indices) setUniversity(u, list[which])
                    d.dismiss()
                }
                .setNegativeButton(R.string.admin_pick_cancel, null)
                .create()
            dlg.show()
        } catch (e: Throwable) {
            say(getString(R.string.admin_university_failed, AdminErrors.code(this, e)))
        }
    }

    private fun setUniversity(u: UserRow, university: String) {
        SubmissionService.backend.adminSetStudentUniversity(u.uid, university) { r ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                r.fold(
                    { load(getString(R.string.admin_university_set, u.name.ifBlank { u.email }, university)) },
                    { e -> say(getString(R.string.admin_university_failed, AdminErrors.code(this, e))) }
                )
            }
        }
    }

    private fun generateFor(students: List<UserRow>, teacher: Boolean = false) {
        val adminEmail = SubmissionService.backend.currentUser()?.email.orEmpty()
        // النوع والجامعة من ملف الطالب نفسه: «خريج» بيبقى كود خريج، وغيره كود طالب بجامعته. والمدرّس
        // نوعه teacher وبادئته ٦٠٠ مش جامعة، حتى لو ملفه فيه جامعة.
        // The type and the university come from the student's own file: "graduate" gets a graduate
        // code, anyone else gets a student code with their university. A teacher's type is teacher
        // and the prefix is 600, not a university's, even when the file carries a university.
        val targets = students.map { u ->
            val graduate = u.university == com.maat.legal.data.Universities.GRADUATE
            val type = when {
                teacher -> AccessCode.TYPE_TEACHER
                graduate -> AccessCode.TYPE_GRADUATE
                else -> AccessCode.TYPE_STUDENT
            }
            CodeTarget(
                u.uid,
                u.email,
                type,
                if (type == AccessCode.TYPE_STUDENT) u.university else ""
            )
        }
        say(getString(R.string.admin_gen_working))
        lifecycleScope.launch {
            val r = SubmissionService.backend.adminGenerateCodesFor(targets, adminEmail)
            if (isFinishing || isDestroyed) return@launch
            r.fold(
                { made ->
                    generated = made
                    load(getString(R.string.admin_gen_done, made.size.toArabicDigits()), keepGenerated = true)
                },
                { e -> say(getString(R.string.admin_gen_failed, AdminErrors.code(this@AdminActivity, e))) }
            )
        }
    }

    /**
     * البحث بكود الطالب: خانة كود، والنتيجة اسمها وإيميلها على الشاشة، والكود المش موجود ليه سطره.
     */
    private fun askCode() {
        val box = EditText(this).apply {
            tag = "admin_code_field"; hint = getString(R.string.admin_find_code_hint)
            contentDescription = hint; setSingleLine()
        }
        val msg = TextView(this).apply {
            tag = "admin_code_message"; textSize = 16f; isFocusable = true
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        col.addView(box); col.addView(msg)
        val dlg = AlertDialog.Builder(this)
            .setTitle(R.string.admin_find_code)
            .setView(col)
            .setPositiveButton(R.string.admin_find_code_go, null)
            .setNegativeButton(R.string.admin_pick_cancel, null)
            .create()
        // الزرار بمعالجه عشان النافذة تفضل مفتوحة والنتيجة تظهر جوّاها. المعالج بيتحط بعد show() على
        // طول مش من onShow: onShow بيتنفذ في الطابور، فلو الزرار اتضغط قبلها بيقفل النافذة من غير
        // ما يسأل عن الكود خالص.
        // The button gets its own handler so the window stays open and the answer shows inside it. The
        // handler goes on right after show(), not from onShow: onShow runs through the queue, so a press
        // before it closed the window without looking the code up at all.
        dlg.show()
        dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val typed = box.text.toString().trim()
            if (typed.isEmpty()) { answer(msg, getString(R.string.admin_find_code_empty)); return@setOnClickListener }
            lifecycleScope.launch {
                val r = SubmissionService.backend.adminFindByCode(typed)
                if (isFinishing || isDestroyed) return@launch
                r.fold(
                    { u ->
                        val who = u.name.ifBlank { getString(R.string.admin_no_name) }
                        answer(msg, getString(R.string.admin_find_code_found, typed, who, u.email))
                    },
                    { e ->
                        val code = AdminErrors.code(this@AdminActivity, e)
                        answer(
                            msg,
                            if (code == AccessCode.NOT_FOUND) getString(R.string.admin_find_code_none, typed)
                            else if (code == AccessCode.BAD_CODE) getString(R.string.admin_find_code_shape, typed)
                            else getString(R.string.admin_action_failed, code)
                        )
                    }
                )
            }
        }
        box.requestFocus()
    }

    /** سطر جوّه نافذة البحث، ومقروء بالصوت. / A line inside the search window, read aloud. */
    private fun answer(v: TextView, text: String) {
        v.text = text
        v.announceForAccessibility(text)
    }

    /** نسخ الكود للحافظة عشان الأدمن يبعته للطالب. / Copies a code to the clipboard so the admin can send it. */
    private fun copyCode(code: String) {
        try {
            val cm = getSystemService(android.content.ClipboardManager::class.java)
            cm?.setPrimaryClip(android.content.ClipData.newPlainText(getString(R.string.code_title), code))
            say(getString(R.string.admin_code_copied, code))
        } catch (e: Throwable) {
            say(getString(R.string.admin_code_copy_failed, AdminErrors.code(this, e)))
        }
    }

    /** الحسابات اللي موجودة قبل نظام الأكواد بتتعلم موثّقة من غير كود. */
    private fun backfillVerified() {
        say(getString(R.string.admin_gen_working))
        SubmissionService.backend.adminBackfillVerified { r ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                r.fold(
                    { n -> load(
                        if (n == 0) getString(R.string.admin_backfill_zero)
                        else getString(R.string.admin_backfill_done, n.toArabicDigits())
                    ) },
                    { e -> say(getString(R.string.admin_gen_failed, AdminErrors.code(this, e))) }
                )
            }
        }
    }

    /** The teacher opens one student's file: his lessons, scores, average and last activity.*/
    private fun openStudentFile(u: UserRow) {
        startActivity(
            android.content.Intent(this, StudentFileActivity::class.java)
                .putExtra(StudentFileActivity.EXTRA_UID, u.uid)
                .putExtra(StudentFileActivity.EXTRA_NAME, u.name)
                .putExtra(StudentFileActivity.EXTRA_EMAIL, u.email)
        )
    }

    private fun decide(rq: TeacherRequest, approve: Boolean, lessons: List<String>? = null) {
        // الاعتماد بيسأل عن دروس المعلم الأول: القايمة دي هي اللي بتحدد تسليمات إيه اللي هيشوفها
        // ويصححها. معلم من غير دروس بيتعتمد، بس مابيشوفش أي تسليم لحد ما تتحدد.
        // Approval asks for the teacher's lessons first: that list decides which submissions they see
        // and grade. A teacher with no lessons is approved but sees nothing until lessons are set.
        if (approve && lessons == null) {
            TeacherLessonsDialog.pick(
                this,
                getString(R.string.admin_lessons_pick, rq.name.ifBlank { rq.email }),
                emptyList(),
                { lessons -> decide(rq, true, lessons) },
                { say(getString(R.string.admin_lessons_none_available)) }
            )
            return
        }
        val chosen = lessons.orEmpty()
        val me = SubmissionService.backend.currentUser()?.email.orEmpty()
        SubmissionService.backend.adminDecide(rq, approve, me, chosen) { r ->
            runOnUiThread {
                r.fold({
                    val who = rq.name.ifBlank { rq.email }
                    val line = if (approve && TeacherLessons.isTeacherOfNothing(chosen)) {
                        getString(R.string.admin_approved_no_lessons, who)
                    } else {
                        getString(if (approve) R.string.admin_approved_done else R.string.admin_rejected_done, who)
                    }
                    load(line)
                }, { say(getString(R.string.admin_action_failed, AdminErrors.code(this, it))) })
            }
        }
    }

    private fun suspend(u: UserRow, on: Boolean) {
        SubmissionService.backend.adminSetSuspended(u.uid, on) { r ->
            runOnUiThread {
                r.fold({
                    val who = u.name.ifBlank { u.email }
                    load(getString(if (on) R.string.admin_suspended_done else R.string.admin_unsuspended_done, who))
                }, { say(getString(R.string.admin_action_failed, AdminErrors.code(this, it))) })
            }
        }
    }

    private fun confirmDelete(u: UserRow) {
        val who = u.name.ifBlank { u.email }
        AlertDialog.Builder(this)
            .setMessage(getString(R.string.admin_delete_ask, who))
            .setPositiveButton(R.string.admin_delete_yes) { _, _ ->
                SubmissionService.backend.adminDeleteStudent(u.uid, u.email) { r ->
                    runOnUiThread {
                        r.fold({ load(getString(R.string.admin_deleted_done, who)) },
                            { say(getString(R.string.admin_action_failed, AdminErrors.code(this, it))) })
                    }
                }
            }
            .setNegativeButton(R.string.admin_delete_no, null)
            .show()
    }
}