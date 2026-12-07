package com.maat.legal.ui

import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.maat.legal.ui.compose.AssignAction
import com.maat.legal.ui.compose.AssignCard
import com.maat.legal.ui.compose.AssignmentsScreen
import com.maat.legal.ui.compose.MaatTheme
import com.maat.legal.R
import com.maat.legal.lessons.*
import com.maat.legal.util.toArabicDigits
import com.maat.legal.util.toArabicDigitsOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Assignments. A teacher sees every assignment with who finished and who did not, and can create or delete one.
 * A student sees the work given to them with the due date and can open it or mark it done.
 */
class AssignmentsActivity : BaseActivity() {

    private var teacher = false
    private var busy = false
    /** الشاشة بترسم: سطر الحالة، أزرار فوق، وكروت الواجبات. */
    /** What the screen draws: the status line, the buttons on top, and the assignment cards.*/
    private val status = mutableStateOf("")
    private val topActions = mutableStateOf<List<AssignAction>>(emptyList())
    private val cards = mutableStateOf<List<AssignCard>>(emptyList())
    private val emptyLine = mutableStateOf<String?>(null)
    /** سطور وأزرار الشاشة بالاسم، عشان الاختبارات تقرا اللي قارئ الشاشة بيقراه. */
    /** The screen's lines and buttons by name, so tests read what a screen reader reads. */
    val renderedLines = LinkedHashMap<String, String>()
    val renderedActions = LinkedHashMap<String, AssignAction>()

    // الشغل اللي على الخيط التاني بيتلغي مع الشاشة، فمايقدرش يفتح قاعدة البيانات بعد ما تقفل.
    // The work on the other thread is cancelled with the screen, so it cannot open the database
    // after the screen has closed.
    private val diskJobs = java.util.concurrent.CopyOnWriteArrayList<java.util.concurrent.Future<*>>()

    override fun onDestroy() {
        diskJobs.forEach { it.cancel(true) }
        diskJobs.clear()
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(ComposeView(this).apply {

setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MaatTheme {
                    AssignmentsScreen(
                        status = status.value,
                        topActions = topActions.value,
                        cards = cards.value,
                        emptyLine = emptyLine.value
                    )
                }
            }
        })
        val user = SubmissionService.backend.currentUser()
        teacher = Accounts.isTeacher(this, user?.email)
        title = getString(if (teacher) R.string.assign_teacher_heading else R.string.assign_student_heading)
        if (user == null) {
            status.value = getString(R.string.assign_need_signin)
            renderedLines["assign_signin"] = status.value
            return
        }
        status.value = getString(R.string.assign_loading)
        val actions = ArrayList<AssignAction>()
        if (teacher) {
            val label = getString(R.string.assign_new)
            actions += AssignAction(label, label) { startActivity(android.content.Intent(this, NewAssignmentActivity::class.java)) }
        }
        val refresh = getString(R.string.admin_refresh)
        actions += AssignAction(refresh, refresh) { load() }
        topActions.value = actions
    }

    override fun onResume() {
        super.onResume()
        if (status.value.isNotEmpty() && SubmissionService.backend.currentUser() != null) load()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun fmt(ms: Long) = SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date(ms)).toArabicDigits()
    /** سطر الحالة بيتعلن لوحده لما يتغير. */
    /** The status line is announced on its own when it changes. */
    private fun say(s: String) { status.value = s }

    private fun load() {
        if (busy) return
        val user = SubmissionService.backend.currentUser() ?: return
        if (!SubmissionService.isOnline(this)) { say(getString(R.string.assign_offline)); return }
        busy = true
        say(getString(R.string.assign_loading))
        val b = SubmissionService.backend
        // التكليفات والعلامات والمستخدمين والتسليمات بتتجاب مع بعض، مش واحدة مستنية التانية.
        // The assignments, the done marks, the users and the submissions are fetched side by side.
        if (teacher) {
            val ra = com.maat.legal.util.WhenAll.start { b.listAssignments(it) }
            val rd = com.maat.legal.util.WhenAll.start { b.listAllDone(it) }
            val ru = com.maat.legal.util.WhenAll.start { b.adminListUsers(it) }
            val rs = com.maat.legal.util.WhenAll.start { b.listSubmissions(it) }
            com.maat.legal.util.WhenAll.allOf(ra, rd, ru, rs).thenAccept {
                val a = com.maat.legal.util.WhenAll.resultOf(ra)
                val d = com.maat.legal.util.WhenAll.resultOf(rd)
                val u = com.maat.legal.util.WhenAll.resultOf(ru)
                val sub = com.maat.legal.util.WhenAll.resultOf(rs)
                runOnUiThread {
                    busy = false
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    val failed = ArrayList<String>()
                    if (a.isFailure) failed += getString(R.string.assign_part_assignments)
                    if (d.isFailure) failed += getString(R.string.assign_part_done)
                    if (u.isFailure) failed += getString(R.string.admin_part_users)
                    if (sub.isFailure) failed += getString(R.string.admin_part_submissions)
                    if (failed.isNotEmpty()) {
                        val err = a.exceptionOrNull() ?: d.exceptionOrNull() ?:u.exceptionOrNull() ?: sub.exceptionOrNull()
                        say(getString(
                            R.string.admin_load_failed_parts,
                            failed.joinToString(getString(R.string.admin_parts_sep)),
                            failureCode(err ?: IllegalStateException("UNKNOWN"))
                        ))
                        return@runOnUiThread
                    }
                    renderTeacher(a.getOrThrow(), d.getOrThrow(), u.getOrThrow(), sub.getOrThrow())
                }
            }
        } else {
            val ra = com.maat.legal.util.WhenAll.start { b.listMyAssignments(user, it) }
            val rd = com.maat.legal.util.WhenAll.start { b.listMyDone(user, it) }
            com.maat.legal.util.WhenAll.allOf(ra, rd).thenAccept {
                val a = com.maat.legal.util.WhenAll.resultOf(ra)
                val d = com.maat.legal.util.WhenAll.resultOf(rd)
                runOnUiThread {
                    busy = false
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    val failed = ArrayList<String>()
                    if (a.isFailure) failed += getString(R.string.assign_part_assignments)
                    if (d.isFailure) failed += getString(R.string.assign_part_done)
                    if (failed.isNotEmpty()) {
                        val err = a.exceptionOrNull() ?: d.exceptionOrNull()
                        say(getString(
                            R.string.admin_load_failed_parts,
                            failed.joinToString(getString(R.string.admin_parts_sep)),
                            failureCode(err ?: IllegalStateException("UNKNOWN"))
                        ))
                        return@runOnUiThread
                    }
                    renderStudent(user, a.getOrThrow(), d.getOrThrow())
                }
            }
        }
    }

    private fun lessonName(id: String): String = try { LessonRepository.lesson(this, id)?.title?.takeIf { it.isNotBlank() } ?: id } catch (e: Throwable) { id }

    private fun what(a: Assignment): String =
        if (a.kind == Assignment.KIND_LESSON) getString(R.string.assign_what_lesson, lessonName(a.lessonId))
        else getString(R.string.assign_what_articles, toArabicDigitsOf(a.articles.size))

    /** Who finished: a lesson assignment is finished by submitting that lesson's exam, an articles assignment by the done mark. */
    private fun finishedUids(a: Assignment, doneMarks: Set<String>, subs:List<SubmissionRow>): Set<String> =
        if (a.kind == Assignment.KIND_LESSON) subs.filter { it.lessonId == a.lessonId &&it.answers.isNotEmpty() }.map { it.userId }.toSet()
        else a.assignedTo.filter { "${a.id}|$it" in doneMarks }.toSet()

    /**
     * أسماء المواد بتتقرا من قاعدة البيانات بره الخيط الرئيسي، والبطاقات بتترسم لما توصل. قبل كده
     * كل مادة كانت بتتقرا على الخيط الرئيسي وقت الرسم.
     *
     * The article labels are read from the database off the main thread, and the cards are drawn when
     * they arrive. Every article used to be read on the main thread while drawing.
     */
    private fun renderTeacher(items: List<Assignment>, doneMarks: Set<String>, users:List<UserRow>, subs: List<SubmissionRow>) {
        val keys = items
            .filter { it.kind != Assignment.KIND_LESSON }
            .flatMap { it.articles }
            .distinct()
        if (keys.isEmpty()) { renderTeacherNow(items, doneMarks, users, subs, emptyMap()); return }
        diskJobs += com.maat.legal.util.AppExecutors.diskIO.submit(java.lang.Runnable {
            val db = com.maat.legal.data.Db.content(this)
            val found = HashMap<String, com.maat.legal.model.LawArticle?>()
            keys.forEach { key ->
                val p = key.split("|")
                found[key] = if (p.size == 2) try { db.getArticleByNumber(p[0], p[1]) } catch (e: Exception) { null } else null
            }
            com.maat.legal.util.AppExecutors.main {
                if (isFinishing || isDestroyed) return@main
                renderTeacherNow(items, doneMarks, users, subs, found)
            }
        })
    }

    private fun renderTeacherNow(
        items: List<Assignment>,
        doneMarks: Set<String>,
        users: List<UserRow>,
        subs: List<SubmissionRow>,
        articles: Map<String, com.maat.legal.model.LawArticle?>
    ) {
        val byUid = users.associateBy { it.uid }
        fun nameOf(uid: String) = byUid[uid]?.let { it.name.ifBlank { it.email } } ?:getString(R.string.assign_unknown_student)
        renderedLines.clear(); renderedActions.clear()
        val out = ArrayList<AssignCard>()
        items.forEach { a ->
            val fin = finishedUids(a, doneMarks, subs)
            val doneCount = a.assignedTo.count { it in fin }
            val line = getString(R.string.assign_teacher_line, a.title, what(a), fmt(a.dueMillis), toArabicDigitsOf(doneCount), toArabicDigitsOf(a.assignedTo.size))
            renderedLines["assign_line_${a.id}"] = line
            val details = AssignAction(getString(R.string.assign_details), getString(R.string.assign_details_desc, a.title)) {
                val done = a.assignedTo.filter { it in fin }.map { nameOf(it) }
                val notDone = a.assignedTo.filter { it !in fin }.map { nameOf(it) }
                AlertDialog.Builder(this).setTitle(a.title)
                    .setMessage(getString(R.string.assign_details_body,
                        toArabicDigitsOf(done.size), done.joinToString("، ").ifBlank { getString(R.string.assign_nobody) },
                        toArabicDigitsOf(notDone.size), notDone.joinToString("، ").ifBlank { getString(R.string.assign_nobody) }))
                    .setNegativeButton(R.string.close, null).show()
            }
            val delete = AssignAction(getString(R.string.admin_delete), getString(R.string.assign_delete_desc, a.title)) {
                AlertDialog.Builder(this).setMessage(getString(R.string.assign_delete_ask, a.title))
                    .setPositiveButton(R.string.assign_delete_yes) { _, _ ->
                        SubmissionService.backend.deleteAssignment(a.id) { r -> runOnUiThread {
                            r.fold({ load() }, { say(getString(R.string.admin_action_failed, failureCode(it))) })
                        } }
                    }.setNegativeButton(R.string.admin_delete_no, null).show()
            }
            renderedActions["assign_details_${a.id}"] = details
            renderedActions["assign_delete_${a.id}"] = delete
            out += AssignCard(line, listOf(details, delete))
        }
        cards.value = out
        emptyLine.value = if (items.isEmpty()) getString(R.string.assign_none_teacher) else null
        say(getString(R.string.assign_count, toArabicDigitsOf(items.size)))
    }

    /**
     * نفس مسار المدرّس للطالب: أسماء المواد بتتقرا من قاعدة البيانات بره الخيط الرئيسي، والبطاقات
     * بتترسم لما توصل. قبل كده البلوك ده كان بيستخدم map اسمه articles مش موجود في الـscope خالص،
     * فالكود ماكانش بيترجم.
     *
     * The same path the teacher view takes, for the student: the article labels are read from the
     * database off the main thread and the cards are drawn when they arrive. The block used to
     * reference a map called `articles` that was not in scope at all, so it did not compile.
     */
    private fun renderStudent(user: SignedInUser, items: List<Assignment>, doneMarks: Set<String>) {
        val keys = items
            .filter { it.kind != Assignment.KIND_LESSON }
            .flatMap { it.articles }
            .distinct()
        if (keys.isEmpty()) { renderStudentNow(user, items, doneMarks, emptyMap()); return }
        diskJobs += com.maat.legal.util.AppExecutors.diskIO.submit(java.lang.Runnable {
            val db = com.maat.legal.data.Db.content(this)
            val found = HashMap<String, com.maat.legal.model.LawArticle?>()
            keys.forEach { key ->
                val p = key.split("|")
                found[key] = if (p.size == 2) try { db.getArticleByNumber(p[0], p[1]) } catch (e: Exception) { null } else null
            }
            com.maat.legal.util.AppExecutors.main {
                if (isFinishing || isDestroyed) return@main
                renderStudentNow(user, items, doneMarks, found)
            }
        })
    }

    private fun renderStudentNow(
        user: SignedInUser,
        items: List<Assignment>,
        doneMarks: Set<String>,
        articles: Map<String, com.maat.legal.model.LawArticle?>
    ) {
        val now = System.currentTimeMillis()
        renderedLines.clear(); renderedActions.clear()
        val out = ArrayList<AssignCard>()
        items.forEach { a ->
            val finished = if (a.kind == Assignment.KIND_LESSON) ExamStore(this, user.uid, a.lessonId).finished else a.id in doneMarks
            val state = when {
                finished -> getString(R.string.assign_state_done)
                a.dueMillis in 1 until now -> getString(R.string.assign_state_late)
                else -> getString(R.string.assign_state_todo)
            }
            val line = getString(R.string.assign_student_line, a.title, what(a), fmt(a.dueMillis), state)
            renderedLines["assign_line_${a.id}"] = line
            val actions = ArrayList<AssignAction>()
            if (a.kind == Assignment.KIND_LESSON) {
                val open = AssignAction(getString(R.string.assign_open_lesson), getString(R.string.assign_open_lesson_desc, lessonName(a.lessonId))) {
                    startActivity(android.content.Intent(this, LessonActivity::class.java).putExtra(LessonActivity.EXTRA_LESSON_ID, a.lessonId))
                }
                renderedActions["assign_open_${a.id}"] = open
                actions += open
            } else {
                a.articles.forEachIndexed { i, key ->
                    val art = articles[key]
                    val label = if (art != null) "${art.lawTitle} - ${art.displayNumber}" else getString(R.string.assign_article_missing)
                    val open = AssignAction(label, getString(R.string.assign_open_article_desc, label)) { art?.let { ArticleActions.showArticle(this, it) } }
                    renderedActions["assign_art_${a.id}_$i"] = open
                    actions += open
                }
                if (!finished) {
                    val done = AssignAction(getString(R.string.assign_mark_done), getString(R.string.assign_mark_done_desc, a.title)) {
                        SubmissionService.backend.markAssignmentDone(a, user) { r -> runOnUiThread {
                            r.fold({ load() }, { say(getString(R.string.admin_action_failed, failureCode(it))) })
                        } }
                    }
                    renderedActions["assign_done_${a.id}"] = done
                    actions += done
                }
            }
            out += AssignCard(line, actions)
        }
        cards.value = out
        emptyLine.value = if (items.isEmpty()) getString(R.string.assign_none_student) else null
        say(getString(R.string.assign_count, toArabicDigitsOf(items.size)))
    }
}
