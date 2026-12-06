package com.maat.legal.ui

import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.compose.ui.platform.ComposeView
import com.maat.legal.R
import com.maat.legal.data.LegalDatabaseHelper
import com.maat.legal.lessons.*
import com.maat.legal.ui.compose.MaatTheme
import com.maat.legal.ui.compose.NewAssignmentActions
import com.maat.legal.ui.compose.NewAssignmentScreen
import com.maat.legal.ui.compose.NewAssignmentUiState
import com.maat.legal.util.AccessibilityHelper
import com.maat.legal.util.toArabicDigits
import com.maat.legal.util.toArabicDigitsOf
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** The teacher's form: a title, a lesson or the favorite articles, a due date and the students it goes to. */
class NewAssignmentActivity : BaseActivity() {

    /** الحالة اللي الشاشة بترسمها. / The state the screen draws. */
    internal lateinit var uiState: NewAssignmentUiState

    /** الأفعال اللي الشاشة بتطلبها. / The actions the screen asks for. */
    internal lateinit var actions: NewAssignmentActions

    private var kind = Assignment.KIND_LESSON
    private var lessonId = ""
    private var due = 0L
    private var students: List<UserRow> = emptyList()
    private val chosen = HashSet<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.assign_new)
        val user = SubmissionService.backend.currentUser()
        uiState = NewAssignmentUiState(
            teacherOnlyLine = getString(R.string.assign_teacher_only),
            titleHint = getString(R.string.assign_title_hint),
            saveLabel = getString(R.string.assign_save)
        )
        actions = Actions()
        setContentView(ComposeView(this).also { view ->
            view.setContent { MaatTheme { NewAssignmentScreen(uiState, actions) } }
        })
        // «تكليف جديد» مكتوبة في الشريط فوق، فوسم العنوان على الشريط مش عنوان تاني في الصفحة.
        // The bar above already says "new assignment", so the heading tag sits on the bar.
        findViewById<android.widget.TextView?>(R.id.topTitle)?.tag = "new_heading"
        if (!Accounts.isTeacher(this, user?.email)) { uiState.teacherOnly = true; return }
        // المفضلة بتتقرا بره الخيط الرئيسي مرة واحدة، وبعدها السطور بتتحدث.
        // The favourites are read off the main thread once, then the labels refresh.
        com.maat.legal.util.AppExecutors.diskIO.execute {
            val n = favs().size
            com.maat.legal.util.AppExecutors.main {
                if (isFinishing || isDestroyed) return@main
                favouriteCount = n
                refreshLabels()
            }
        }
        refreshLabels()
        SubmissionService.backend.adminListUsers { r -> runOnUiThread {
            r.onSuccess {
                val me = SubmissionService.backend.currentUser()?.uid
                students = it.filter { u -> u.uid != me }.sortedBy { u -> u.email.lowercase() }
                refreshLabels()
            }
            r.onFailure { uiState.status = getString(R.string.admin_load_failed, failureCode(it)) }
        } }
    }

    private fun fmt(ms: Long) = SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date(ms)).toArabicDigits()
    private fun lessons() = LessonGate.curriculumLessons(this).filter { it.available }
    private fun favs() = try { LegalDatabaseHelper.getInstance(this).getFavorites() } catch (e: Exception) { emptyList() }

    /** عدد المفضلة اللي اتقرا مرة واحدة بره الخيط الرئيسي، عشان السطر مايقراش القاعدة كل مرة. */
    /** The favourite count, read once off the main thread, so the line does not hit the database each time. */
    private var favouriteCount: Int = 0

    private fun refreshLabels() {
        uiState.kindLabel = getString(R.string.assign_kind_btn, getString(if (kind ==Assignment.KIND_LESSON) R.string.assign_kind_lesson else R.string.assign_kind_articles))
        uiState.targetLabel = if (kind == Assignment.KIND_LESSON)
            getString(R.string.assign_target_lesson, lessons().firstOrNull { it.lessonId ==lessonId }?.let { it.label + " " + it.title } ?: getString(R.string.assign_not_chosen))
        else getString(R.string.assign_target_articles, toArabicDigitsOf(favouriteCount))
        uiState.dueLabel = getString(R.string.assign_due_btn, if (due == 0L) getString(R.string.assign_not_chosen) else fmt(due))
        // «من ٠» مش مفهومة: بنقول «لم يُختر أحد»، ولو مفيش طلبة أصلًا بنقول كده ٠.
        // "0 of 0" is not clear: the line says nobody is chosen, or that there are no students yet.
        uiState.studentsLabel = when {
            students.isEmpty() -> getString(R.string.assign_students_empty)
            chosen.isEmpty() -> getString(R.string.assign_students_none_chosen)
            else -> getString(R.string.assign_students_btn, toArabicDigitsOf(chosen.size), toArabicDigitsOf(students.size))
        }
    }

    private fun pickKind() {
        val names = arrayOf(getString(R.string.assign_kind_lesson), getString(R.string.assign_kind_articles))
        AlertDialog.Builder(this).setTitle(R.string.assign_kind_title).setSingleChoiceItems(names, if (kind == Assignment.KIND_LESSON) 0 else 1) { d, w ->
            kind = if (w == 0) Assignment.KIND_LESSON else Assignment.KIND_ARTICLES; d.dismiss(); refreshLabels()
        }.setNegativeButton(R.string.close, null).show()
    }

    private fun pickTarget() {
        if (kind == Assignment.KIND_ARTICLES) { uiState.status =getString(R.string.assign_articles_hint); return }
        val ls = lessons()
        AlertDialog.Builder(this).setTitle(R.string.assign_lesson_title)
            .setSingleChoiceItems(ls.map { it.label + " " + it.title }.toTypedArray(), ls.indexOfFirst { it.lessonId == lessonId }) { d, w ->
                lessonId = ls[w].lessonId.orEmpty(); d.dismiss(); refreshLabels()
            }.setNegativeButton(R.string.close, null).show()
    }

    private fun pickDue() {
        val c = Calendar.getInstance().apply { if (due != 0L) timeInMillis = due }
        android.app.DatePickerDialog(this, { _, y, m, d ->
            val cc = Calendar.getInstance().apply { set(y, m, d, 23, 59, 0) }
            due = cc.timeInMillis; refreshLabels()
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun pickStudents() {
        if (students.isEmpty()) { uiState.status = getString(R.string.admin_students_none); return }
        val names = students.map { it.name.ifBlank { it.email } + " (" + it.email + ")" }.toTypedArray()
        val checked = BooleanArray(students.size) { students[it].uid in chosen }
        AlertDialog.Builder(this).setTitle(R.string.assign_students_title)
            .setMultiChoiceItems(names, checked) { _, w, on -> if (on) chosen.add(students[w].uid) else chosen.remove(students[w].uid) }
            .setPositiveButton(R.string.assign_students_ok) { _, _ -> refreshLabels() }
            .show()
    }

    private fun save() {
        // المفضلة بتتقرا بره الخيط الرئيسي قبل ما التكليف يتكتب، فالحفظ مش بيقفل الشاشة.
        // The favourites are read off the main thread before the assignment is written, so saving
        // never freezes the screen.
        if (kind == Assignment.KIND_ARTICLES) {
            com.maat.legal.util.AppExecutors.diskIO.execute {
                val arts = favs().map { it.lawId + "|" + it.articleNumber }
                com.maat.legal.util.AppExecutors.main {
                    if (isFinishing || isDestroyed) return@main
                    saveWith(arts)
                }
            }
            return
        }
        saveWith(emptyList())
    }

    private fun saveWith(arts: List<String>) {
        val t = uiState.title.trim()
        val problem = when {
            t.isEmpty() -> R.string.assign_need_title
            kind == Assignment.KIND_LESSON && lessonId.isEmpty() -> R.string.assign_need_lesson
            kind == Assignment.KIND_ARTICLES && arts.isEmpty() -> R.string.assign_articles_hint
            due == 0L -> R.string.assign_need_due
            chosen.isEmpty() -> R.string.assign_need_students
            else -> 0
        }
        if (problem != 0) { uiState.status = getString(problem); return }
        val me = SubmissionService.backend.currentUser()?.email.orEmpty()
        val a = Assignment("", t, kind, lessonId, arts, due, chosen.toList())
        SubmissionService.backend.createAssignment(a, me) { r -> runOnUiThread {
            r.fold({ finish() }, { uiState.status = getString(R.string.admin_action_failed, failureCode(it)) })
        } }
    }

    /** الأفعال اللي الشاشة بتنادي عليها. / The actions the screen calls. */
    private inner class Actions : NewAssignmentActions {
        override fun onTitleChange(title: String) { uiState.title = title }
        override fun onPickKind() = pickKind()
        override fun onPickTarget() = pickTarget()
        override fun onPickDue() = pickDue()
        override fun onPickStudents() = pickStudents()
        override fun onSave() = save()
    }
}
