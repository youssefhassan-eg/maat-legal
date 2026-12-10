package com.maat.legal.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.maat.legal.R
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.TeacherCard
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.compose.TeacherRowUi
import com.maat.legal.ui.compose.TeachersActions
import com.maat.legal.ui.compose.TeachersScreen
import com.maat.legal.ui.compose.TeachersUiState
import com.maat.legal.util.toArabicDigits

/**
 * قايمة المعلمين عند الطالب: كل حساب معلم، بالاسم، وتحته الكلية اللي هو كتبها على كارته، والضغط على
 * الاسم بيفتح محادثة معاه، وفي المحادثة زرار المكالمة زي ما هو. القايمة من نفس دليل المعلمين اللي
 * المعلم بينشر فيه كارته — مفيش قايمة تانية ولا نسخة تانية من الأسماء، ومفيش فلترة بكلية: كل المعلمين
 * زي ما هما.
 *
 * The teachers list for a student: every teacher account by name, with the faculty they wrote on their
 * own card underneath, and picking a name opens a conversation with them where the call button already
 * is. The list comes from the same teachers' directory a teacher publishes their card into — no second
 * list and no second copy of the names, and no faculty filter: every teacher, as they are.
 */
class TeachersActivity : BaseActivity() {

    internal lateinit var uiState: TeachersUiState
    internal lateinit var actions: TeachersActions

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.teachers_title)
        uiState = TeachersUiState(
            heading = getString(R.string.teachers_title),
            emptyLine = getString(R.string.teachers_empty),
            openHint = getString(R.string.teachers_open_hint)
        )
        actions = Actions()
        // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: backdrop, bar and content in a single composition.
        setScreenContent { TeachersScreen(uiState, actions) }
        val user = SubmissionService.backend.currentUser()
        if (user == null) {
            uiState.status = getString(R.string.msg_signed_out)
            return
        }
        SubmissionService.backend.listTeachers { r ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                r.fold({ cards ->
                    // نفس الحساب مش بيترن عليه من نفسه، واللي مالوش معرّف مايتعرضش.
                    // The account never lists itself, and a card with no id is not shown.
                    val rows = cards
                        .filter { it.uid.isNotBlank() && it.uid != user.uid }
                        .sortedBy { it.name }
                        .map { row(it) }
                    uiState.rows = rows
                    uiState.status = if (rows.isEmpty()) "" else getString(R.string.teachers_count, rows.size.toArabicDigits())
                }, { error ->
                    uiState.rows = emptyList()
                    uiState.status = getString(R.string.contacts_load_failed, com.maat.legal.lessons.failureCode(error))
                })
            }
        }
    }

    /**
     * صف واحد: الاسم، وتحته الكلية، والكلية الفاضية بتقول حالتها بدل ما تختفي — الطالب لازم يعرف إن
     * الحقل ناقص مش إن المعلم مالوش كلية. والجملة اللي قارئ الشاشة بيقولها بتحكي نفس الحكاية.
     *
     * One row: the name, the faculty under it, and an empty faculty says its own state instead of
     * vanishing — the student needs to know the field is missing, not that the teacher has no faculty.
     * The sentence the screen reader says tells the same story.
     */
    private fun row(card: TeacherCard): TeacherRowUi {
        val name = card.name.ifBlank { getString(R.string.contacts_no_name) }
        val line = card.faculty.ifBlank { getString(R.string.teachers_no_faculty) }
        val spoken = listOf(name, line, getString(R.string.teachers_open_hint))
            .filter { it.isNotBlank() }
            .joinToString(". ")
        return TeacherRowUi(uid = card.uid, name = name, line = line, spoken = spoken)
    }

    /** الضغط على الاسم بيفتح المحادثة معاه بالاسم، وزرار المكالمة جوه المحادثة. */
    /** Picking a name opens the conversation with them, by name, and the call button is inside it. */
    private inner class Actions : TeachersActions {
        override fun onOpen(uid: String, name: String) {
            startActivity(MessagesActivity.intentForStudent(this@TeachersActivity, uid, name, ""))
        }
    }

    companion object {
        /** بيفتح قايمة المعلمين. / Opens the teachers list. */
        fun intent(context: Context): Intent = Intent(context, TeachersActivity::class.java)
    }
}
