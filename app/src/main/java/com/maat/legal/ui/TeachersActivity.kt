package com.maat.legal.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.maat.legal.R
import com.maat.legal.lessons.TeacherCard
import com.maat.legal.ui.compose.TeacherRowUi
import com.maat.legal.ui.compose.TeachersActions
import com.maat.legal.ui.compose.TeachersScreen
import com.maat.legal.ui.compose.TeachersUiState
import com.maat.legal.util.toArabicDigits
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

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
@AndroidEntryPoint
class TeachersActivity : BaseActivity() {

    internal lateinit var uiState: TeachersUiState
    internal lateinit var actions: TeachersActions

    /** صاحب الحالة: بيقرا الدليل وبيفلتر وبيحفظ، والشاشة بترسم اللي بيوصله. */
    /** The owner of the state: it reads the directory, filters and keeps it, and the screen draws it. */
    private val viewModel: TeachersViewModel by viewModels()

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
        // القايمة بتتقرا تاني كل مرة الشاشة تتبني، وإلا الشاشة اللي اتعادت (تغيير خط أو ثيم أو
        // رجوع من الخلفية) بتفضل شايلة حالة أول قراءة حتى لو القايمة اتغيرت.
        // The list is read again every time the screen is built; otherwise a recreated screen
        // (font or theme change, coming back from the background) keeps the first read's state
        // even when the list changed.
        viewModel.load()
        // الحالة اللي الـViewModel وصلها قبل ما الشاشة تبدأ تسمع بتترسم فورًا، وبعدها كل تغيير
        // بيوصل من الـStateFlow وهو حي.
        // The state the ViewModel already holds is drawn at once, before the screen starts listening,
        // and every change after that arrives from the live StateFlow.
        render(viewModel.state.value)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { render(it) }
            }
        }
    }

    /**
     * تحويل الحالة لنصوص الشاشة: اللغة والحروف والجُمَل اللي قارئ الشاشة بيقولها كلها هنا، والـ
     * ViewModel مالوش دعوة بيها.
     *
     * Turning the state into the screen's text: the language, the digits and the sentences the screen
     * reader says all live here, and the ViewModel has nothing to do with them.
     */
    private fun render(state: TeachersState) {
        if (state.signedOut) {
            uiState.status = getString(R.string.msg_signed_out)
            return
        }
        state.failure?.let { code ->
            uiState.rows = emptyList()
            uiState.status = getString(R.string.contacts_load_failed, code)
            return
        }
        if (state.loading) return
        val rows = state.cards.map { row(it) }
        uiState.rows = rows
        uiState.status = if (rows.isEmpty()) "" else getString(R.string.teachers_count, rows.size.toArabicDigits())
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
