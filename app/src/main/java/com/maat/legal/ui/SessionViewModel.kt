package com.maat.legal.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maat.legal.R
import com.maat.legal.data.Db
import com.maat.legal.lawyer.deadlines.CivilDates
import com.maat.legal.lawyer.sessions.Session
import com.maat.legal.lawyer.sessions.SessionLead
import com.maat.legal.lawyer.sessions.SessionReminders
import com.maat.legal.lawyer.sessions.SessionRow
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
     * [error] و[notice] مفاتيح نصوص، والشاشة هي اللي بتترجمها. [askingDelete] هو معرّف الجلسة اللي
     * بتتأكد قبل حذفها، و[askingDeleteLabel] اسمها اللي بيتقال في السؤال.
     *
     * [error] and [notice] are string keys and the screen translates them. [askingDelete] is the id of
     * the session waiting for its delete confirmation, and [askingDeleteLabel] is the name read in the
     * question.
     */
    data class UiState(
        val rows: List<SessionRow> = emptyList(),
        val editingId: String = "",
        val day: String = "",
        val time: String = "",
        val court: String = "",
        val client: String = "",
        val note: String = "",
        val leadMinutes: Int = SessionLead.HOUR.minutes,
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

    fun onDayChange(text: String) {
        _state.value = _state.value.copy(day = text, error = 0)
    }

    fun onTimeChange(text: String) {
        _state.value = _state.value.copy(time = text, error = 0)
    }

    fun onCourtChange(text: String) {
        _state.value = _state.value.copy(court = text, error = 0)
    }

    fun onClientChange(text: String) {
        _state.value = _state.value.copy(client = text, error = 0)
    }

    fun onNoteChange(text: String) {
        _state.value = _state.value.copy(note = text)
    }

    fun onLeadChange(minutes: Int) {
        _state.value = _state.value.copy(leadMinutes = minutes)
    }

    /** فتح جلسة للتعديل: خاناتها بتتملي من المحفوظ. / Opening a session for editing fills the fields. */
    fun startEdit(session: Session) {
        _state.value = _state.value.copy(
            editingId = session.id,
            day = session.day,
            time = session.time,
            court = session.court,
            client = session.clientName,
            note = session.note,
            leadMinutes = session.remindMinutes,
            error = 0,
            notice = 0
        )
    }

    fun cancelEdit() {
        _state.value = _state.value.copy(
            editingId = "", day = "", time = "", court = "", client = "", note = "", error = 0
        )
    }

    /**
     * الحفظ: بيشتغل للإضافة والتعديل. التاريخ والوقت والمحكمة مطلوبين، والموكل والملاحظة اختياريين.
     *
     * Saving works for both adding and editing. The day, the time and the court are required; the
     * client and the note are optional.
     */
    fun save() {
        val current = _state.value
        val day = SessionTimes.parseDay(current.day)
        val minutes = SessionTimes.parseMinutes(current.time)
        if (day == null) {
            _state.value = current.copy(error = R.string.session_day_required)
            return
        }
        if (minutes == null) {
            _state.value = current.copy(error = R.string.session_time_required)
            return
        }
        if (current.court.isBlank()) {
            _state.value = current.copy(error = R.string.session_court_required)
            return
        }
        val storedDay = CivilDates.iso(day)
        val storedTime = twoDigits(minutes / 60) + ":" + twoDigits(minutes % 60)
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                val store = Db.lawyer(context)
                if (current.editingId.isEmpty()) {
                    store.addSession(
                        clientName = current.client,
                        court = current.court,
                        day = storedDay,
                        time = storedTime,
                        note = current.note,
                        remindMinutes = current.leadMinutes
                    )
                } else {
                    store.updateSession(
                        id = current.editingId,
                        clientName = current.client,
                        court = current.court,
                        day = storedDay,
                        time = storedTime,
                        note = current.note,
                        remindMinutes = current.leadMinutes
                    )
                    // التعديل بيرجع معرّف الجلسة نفسه، فالتنبيه بيتظبط عليها، والفرعين بيرجعوا نص واحد.
                    // An edit returns the session's own id, so the reminder is set on it, and both
                    // branches return one type.
                    current.editingId
                }
            }
            // التنبيه بعد الحفظ: لو ظبط التنبيه فشل، الجلسة محفوظة زي ما هي.
            // The reminder after the save: if setting it fails, the session stays saved as it is.
            withContext(Dispatchers.IO) {
                val savedSession = Db.lawyer(context).session(saved)
                if (savedSession != null) {
                    SessionReminders.ensureChannel(context)
                    SessionReminders.schedule(context, savedSession)
                }
            }
            _state.value = _state.value.copy(
                editingId = "",
                day = "",
                time = "",
                court = "",
                client = "",
                note = "",
                notice = R.string.session_saved,
                error = 0
            )
            load()
        }
    }

    fun askDelete(session: Session) {
        _state.value = _state.value.copy(
            askingDelete = session.id,
            askingDeleteLabel = SessionTimes.dayLine(session.day) + "، " + SessionTimes.timeLine(session.time)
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
            withContext(Dispatchers.IO) { Db.lawyer(context).deleteSession(id) }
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

    private fun load() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val rows = withContext(Dispatchers.IO) {
                SessionTimes.ordered(Db.lawyer(context).sessions(), now)
            }
            _state.value = _state.value.copy(rows = rows, loading = false)
        }
    }

    private fun twoDigits(value: Int): String = if (value < 10) "0" + value else value.toString()
}
