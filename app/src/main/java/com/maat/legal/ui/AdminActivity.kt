package com.maat.legal.ui

import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.maat.legal.ui.compose.AdminScreen
import com.maat.legal.ui.compose.AdminSection
import com.maat.legal.ui.compose.AssignAction
import com.maat.legal.ui.compose.AssignCard
import com.maat.legal.ui.compose.MaatTheme
import com.maat.legal.R
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.SubmissionRow
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.TeacherRequest
import com.maat.legal.lessons.UserRow
import com.maat.legal.lessons.failureCode
import com.maat.legal.util.toArabicDigitsOf

/**
 * The admin dashboard: pending teacher requests (approve or reject) and every registered student with
 * their exam state, a suspend switch and a delete. Only the admin account can use it; the Firestore rules enforce that.
 */
class AdminActivity : BaseActivity() {

    private var busy = false
    /** الشاشة بترسم: سطر الحالة، زرار التحديث، وقسمين. */
    /** What the screen draws: the status line, the refresh button, and two sections. */
    private val status = mutableStateOf("")
    private val note = mutableStateOf<String?>(null)
    private val topActions = mutableStateOf<List<AssignAction>>(emptyList())
    private val sections = mutableStateOf<List<AdminSection>>(emptyList())
    /** سطور وأزرار الشاشة بالاسم، عشان الاختبارات تقرا اللي قارئ الشاشة بيقراه. */
    /** The screen's lines and buttons by name, so tests read what a screen reader reads. */
    val renderedLines = LinkedHashMap<String, String>()
    val renderedActions = LinkedHashMap<String, AssignAction>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(ComposeView(this).apply {

setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MaatTheme {
                    AdminScreen(
                        note = note.value,
                        status = status.value,
                        topActions = topActions.value,
                        sections = sections.value
                    )
                }
            }
        })
        title = getString(R.string.admin_heading)
        val user = SubmissionService.backend.currentUser()
        if (!Accounts.isAdmin(this, user?.uid)) {
            renderedLines["admin_denied"] = getString(R.string.admin_denied)
            status.value = getString(R.string.admin_denied)
            return
        }
        val adminNote = getString(R.string.admin_note)
        renderedLines["admin_note"] = adminNote
        note.value = adminNote
        say(getString(R.string.admin_loading))
        val refresh = getString(R.string.admin_refresh)
        topActions.value = listOf(AssignAction(refresh, refresh) { load() })
        load()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    /** سطر الحالة بيتعلن لوحده لما يتغير. */
    /** The status line is announced on its own when it changes. */
    private fun say(s: String) {
        status.value = s
        renderedLines["admin_status"] = s
    }

    /**
     * الشاشة بتسمع على Firestore بدل ما تقرا مرة واحدة: الأربع مجموعات (الطلاب، التسليمات،
     * طلبات المعلمين، المعلمين) كلها مستمعات، وأي تغيير بيوصل لوحده. الرسم بيحصل لما الأربعة
     * يكون عندهم نسخة، وبعد كده مع كل تحديث من أي واحد فيهم.
     *
     * The screen listens to Firestore instead of reading once: all four collections (students,
     * submissions, teacher requests, teachers) are listeners, and any change arrives on its own.
     * It draws once all four have a copy, and after that on every update from any of them.
     */
    private var detach: List<() -> Unit> = emptyList()
    private var pendingThen: String? = null
    private var snapRequests: List<TeacherRequest>? = null
    private var snapUsers: List<UserRow>? = null
    private var snapSubs: List<SubmissionRow>? = null
    private var snapTeachers: Set<String>? = null
    private val failedParts = LinkedHashSet<String>()
    private var lastError: Throwable? = null

    private fun load(then: String? = null) {
        if (busy) return
        busy = true
        pendingThen = then
        say(getString(R.string.admin_loading))
        detachAll()
        snapRequests = null; snapUsers = null; snapSubs = null; snapTeachers = null
        failedParts.clear(); lastError = null
        val b = SubmissionService.backend
        detach = listOf(
            b.watchAdminRequests { r -> onPart(r, R.string.admin_part_requests) { snapRequests = it } },
            b.watchAdminUsers { r -> onPart(r, R.string.admin_part_users) { snapUsers = it } },
            b.watchAdminSubmissions { r -> onPart(r, R.string.admin_part_submissions) { snapSubs = it } },
            b.watchAdminTeacherEmails { r -> onPart(r, R.string.admin_part_teachers) { snapTeachers = it } }
        )
    }

    private fun detachAll() {
        detach.forEach { d -> try { d() } catch (e: Throwable) { } }
        detach = emptyList()
    }

    override fun onDestroy() {
        detachAll()
        super.onDestroy()
    }

    /** جزء وصل (أو فشل): بيتسجل، والرسم بيحصل لما الأربعة يوصلوا. / One part arrived or failed; drawing waits for all four. */
    private fun <T> onPart(r: Result<T>, partName: Int, keep: (T) -> Unit) {
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            r.fold({ keep(it) }, { failedParts += getString(partName); lastError = it })
            maybeRender()
        }
    }

    private fun maybeRender() {
        val requests = snapRequests ?: return
        val users = snapUsers ?: return
        val subs = snapSubs ?: return
        val teachers = snapTeachers ?: return
        busy = false
        if (failedParts.isNotEmpty()) {
            val err = lastError ?: IllegalStateException("UNKNOWN")
            say(getString(
                R.string.admin_load_failed_parts,
                failedParts.joinToString(getString(R.string.admin_parts_sep)),
                failureCode(err)
            ))
            return
        }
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
            reqLines += getString(R.string.admin_requests_count, toArabicDigitsOf(requests.size))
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
                toArabicDigitsOf(students.size), toArabicDigitsOf(took),
                toArabicDigitsOf(students.size - took), toArabicDigitsOf(susp)
            )
            renderedLines["admin_students_count"] = count
            stuLines += count
            students.forEach { u ->
                val who = u.name.ifBlank { u.email }
                val exam = getString(if (u.uid in tookExam) R.string.admin_exam_yes else R.string.admin_exam_no)
                val state = getString(if (u.suspended) R.string.admin_state_suspended else R.string.admin_state_active)
                val line = getString(R.string.admin_student_line, u.name.ifBlank { getString(R.string.admin_no_name) }, u.email, exam, state)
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
                val del = AssignAction(getString(R.string.admin_delete), getString(R.string.admin_delete_desc, who)) { confirmDelete(u) }
                renderedActions["stu_delete_${u.uid}"] = del
                actions += del
                stuCards += AssignCard(line, actions)
            }
        }

        sections.value = listOf(
            AdminSection(getString(R.string.admin_requests_heading), reqLines, reqCards),
            AdminSection(getString(R.string.admin_students_heading), stuLines, stuCards)
        )
        say(
            then ?: (
                getString(R.string.admin_requests_count, toArabicDigitsOf(requests.size)) + "." +
                    getString(
                        R.string.admin_students_count,
                        toArabicDigitsOf(students.size), toArabicDigitsOf(took),
                        toArabicDigitsOf(students.size - took), toArabicDigitsOf(susp)
                    )
                )
        )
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

    private fun decide(rq: TeacherRequest, approve: Boolean) {
        val me = SubmissionService.backend.currentUser()?.email.orEmpty()
        SubmissionService.backend.adminDecide(rq, approve, me) { r ->
            runOnUiThread {
                r.fold({
                    val who = rq.name.ifBlank { rq.email }
                    load(getString(if (approve) R.string.admin_approved_done else R.string.admin_rejected_done, who))
                }, { say(getString(R.string.admin_action_failed, failureCode(it))) })
            }
        }
    }

    private fun suspend(u: UserRow, on: Boolean) {
        SubmissionService.backend.adminSetSuspended(u.uid, on) { r ->
            runOnUiThread {
                r.fold({
                    val who = u.name.ifBlank { u.email }
                    load(getString(if (on) R.string.admin_suspended_done else R.string.admin_unsuspended_done, who))
                }, { say(getString(R.string.admin_action_failed, failureCode(it))) })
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
                            { say(getString(R.string.admin_action_failed, failureCode(it))) })
                    }
                }
            }
            .setNegativeButton(R.string.admin_delete_no, null)
            .show()
    }
}
