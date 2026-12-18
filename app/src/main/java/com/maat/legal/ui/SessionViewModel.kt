package com.maat.legal.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maat.legal.R
import com.maat.legal.data.Db
import com.maat.legal.lawyer.deadlines.CivilDates
import com.maat.legal.lawyer.sessions.Session
import com.maat.legal.lawyer.sessions.SessionDraft
import com.maat.legal.lawyer.sessions.SessionReminders
import com.maat.legal.lawyer.sessions.SessionRow
import com.maat.legal.lawyer.sessions.SessionText
import com.maat.legal.lawyer.sessions.SessionTimes
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * جدول الجلسات: إضافة وتعديل وحذف، والترتيب اللي بيحط الجاي الأول. الحفظ والتنبيه بيتظبطوا مع بعض:
 * الجلسة بتتحفظ الأول، وبعدها التنبيه، فأي عطل في التنبيه مايضيّعش الجلسة.
 *
 * The session table: add, edit and delete, with the order that puts the coming sessions first. Saving
 * and the reminder go together: the session is saved first and the reminder after it, so a problem
 * with the reminder never loses the session.
 */
@HiltViewModel
class SessionViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    /**
     * [form] هي الخانات اللي المحامي بيكتب فيها، وبتتبعت كلها مرة واحدة. [error] و[notice] مفاتيح
     * نصوص والشاشة هي اللي بتترجمها. [askingDelete] هو معرّف الجلسة اللي بتتأكد قبل حذفها.
     *
     * [form] is what the lawyer types, sent as a whole. [error] and [notice] are string keys the
     * screen translates. [askingDelete] is the session waiting for its delete confirmation.
     */
    data class UiState(
        val rows: List<SessionRow> = emptyList(),
        val editingId: String = "",
        val form: SessionDraft = SessionDraft(),
        val error: Int = 0,
        val notice: Int = 0,
        val askingDelete: String = "",
        val askingDeleteLabel: String = "",
        val loading: Boolean = true
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        load()
    }

    /** كل تغيير في الخانات بيمسح رسالة الخطأ القديمة. / Every change clears the old error. */
    fun onFormChange(form: SessionDraft) {
        _state.value = _state.value.copy(form = form, error = 0)
    }

    /** فتح جلسة للتعديل: خاناتها بتتملي من المحفوظ. / Opening a session for editing fills the fields. */
    fun startEdit(session: Session) {
        _state.value = _state.value.copy(
            editingId = session.id,
            form = SessionDraft(
                clientName = session.clientName,
                court = session.court,
                day = session.day,
                time = session.time,
                note = session.note,
                remindMinutes = session.remindMinutes
            ),
            error = 0,
            notice = 0
        )
    }

    fun cancelEdit() {
        _state.value = _state.value.copy(editingId = "", form = SessionDraft(), error = 0)
    }

    /**
     * الحفظ: بيشتغل للإضافة والتعديل. التاريخ والوقت والمحكمة مطلوبين، والموكل والملاحظة اختياريين.
     *
     * Saving works for both adding and editing. The day, the time and the court are required; the
     * client and the note are optional.
     */
    fun save() {
        val current = _state.value
        val day = SessionTimes.parseDay(current.form.day)
        val minutes = SessionTimes.parseMinutes(current.form.time)
        val problem = when {
            day == null -> R.string.session_day_required
            minutes == null -> R.string.session_time_required
            current.form.court.isBlank() -> R.string.session_court_required
            else -> 0
        }
        if (problem != 0) {
            _state.value = current.copy(error = problem)
            return
        }
        val draft = current.form.copy(
            day = CivilDates.iso(day!!),
            time = twoDigits(minutes!! / 60) + ":" + twoDigits(minutes % 60)
        )
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { write(current.editingId, draft) }
            withContext(Dispatchers.IO) { setReminder(saved) }
            _state.value = _state.value.copy(
                editingId = "",
                form = SessionDraft(),
                notice = R.string.session_saved,
                error = 0
            )
            load()
        }
    }

    fun askDelete(session: Session) {
        _state.value = _state.value.copy(
            askingDelete = session.id,
            askingDeleteLabel = SessionText.dayLine(session.day) + "، " + SessionText.timeLine(session.time)
        )
    }

    fun cancelDelete() {
        _state.value = _state.value.copy(askingDelete = "", askingDeleteLabel = "")
    }

    /** الحذف بعد التأكيد: التنبيه بيتلغي مع الجلسة. / Deleting after the confirmation cancels the reminder. */
    fun confirmDelete() {
        val id = _state.value.askingDelete
        if (id.isEmpty()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { Db.sessions(context).delete(id) }
            withContext(Dispatchers.IO) { SessionReminders.cancel(context, id) }
            val before = _state.value
            _state.value = before.copy(
                askingDelete = "",
                askingDeleteLabel = "",
                editingId = if (before.editingId == id) "" else before.editingId,
                notice = R.string.session_deleted
            )
            load()
        }
    }

    fun refresh() = load()

    /** الكتابة: إضافة جديدة بترجع معرّفها، وتعديل بيرجع معرّف الجلسة نفسها. / Add returns the new id, an edit its own. */
    private fun write(editingId: String, draft: SessionDraft): String {
        val store = Db.sessions(context)
        if (editingId.isEmpty()) return store.add(draft)
        store.update(editingId, draft)
        return editingId
    }

    /** التنبيه بعد الحفظ، على الجلسة المحفوظة نفسها. / The reminder after the save, on the saved session. */
    private fun setReminder(id: String) {
        val saved = Db.sessions(context).session(id) ?: return
        SessionReminders.ensureChannel(context)
        SessionReminders.schedule(context, saved)
    }

    private fun load() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val rows = withContext(Dispatchers.IO) {
                SessionTimes.ordered(Db.sessions(context).sessions(), now)
            }
            _state.value = _state.value.copy(rows = rows, loading = false)
        }
    }

    private fun twoDigits(value: Int): String = if (value < 10) "0" + value else value.toString()
}
