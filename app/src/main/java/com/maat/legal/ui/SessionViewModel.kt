package com.maat.legal.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maat.legal.R
import com.maat.legal.data.Db
import com.maat.legal.lawyer.ClientRow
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
 *
 * الموكل بيتبحث في أرشيف المحامي ويتختار منه، فالاسم والكود بيجوا من ملفه مش من الذاكرة. والاسم
 * المكتوب بالإيد بيفضل شغال: جلسة من غير اختيار بتتحفظ باسمها زي الأول.
 *
 * The client is searched in the lawyer's archive and picked from it, so the name and the code come
 * from the file and not from memory. A name typed by hand still works: a session with no pick is
 * saved with its name as before.
 */
@HiltViewModel
class SessionViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    /**
     * [form] هي الخانات اللي المحامي بيكتب فيها، وبتتبعت كلها مرة واحدة. [clientQuery] هو بحث
     * الموكل، و[clientMatches] نتايجه، و[selectedClient] هو الموكل المختار من الأرشيف.
     *
     * [form] is what the lawyer types, sent as a whole. [clientQuery] is the client search,
     * [clientMatches] its results, and [selectedClient] the client picked from the archive.
     */
    data class UiState(
        val rows: List<SessionRow> = emptyList(),
        val editingId: String = "",
        val form: SessionDraft = SessionDraft(),
        val clientQuery: String = "",
        val clientMatches: List<ClientRow> = emptyList(),
        /** البحث رجّع الحد الأقصى، فالشاشة بتقول إنه بحث مش الأرشيف. / The search hit its cap. */
        val clientSearchCapped: Boolean = false,
        val selectedClient: ClientRow? = null,
        val error: Int = 0,
        val notice: Int = 0,
        val askingDelete: String = "",
        val askingDeleteLabel: String = "",
        /** الحفظ شغال: الزرار مقفول عشان الضغطتين مايعملوش جلستين. / Saving: the button is off so two taps never make two sessions. */
        val saving: Boolean = false,
        /** ملف الموكل بيتحمّل: الاسم ما يتكتبش قبل ما الصف يوصل. / The client file is loading: the name waits for it. */
        val clientLoading: Boolean = false,
        val loading: Boolean = true
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var searchJob: Job? = null

    init {
        load()
    }

    /**
     * كل تغيير في الخانات بيمسح رسالة الخطأ القديمة. والاسم في الجلسة المربوطة بملف موكل تاريخي:
     * هو اللي اتسجل وقت الجلسة، ومش بيتكتب بالإيد ومش بيتبع تغيّر اسم الملف بعد كده. أي محاولة تكتب
     * اسم تاني بترجع للاسم المسجل، فمستحيل تتحفظ جلسة باسم حد وربط حد تاني.
     *
     * Every change clears the old error. On a session linked to a client file the name is historical:
     * it is what was recorded when the session was made, it is not typed by hand, and it does not
     * follow a later change to the file's name. An attempt to write another name falls back to the
     * recorded one, so a session can never be saved with one person's name and another person's link.
     */
    fun onFormChange(form: SessionDraft) {
        val current = _state.value
        val linked = current.selectedClient
        val nameIsFixed = current.clientLoading ||
            (linked != null && form.clientId == linked.id)
        val safe = if (nameIsFixed && form.clientName != current.form.clientName) {
            form.copy(clientName = current.form.clientName)
        } else {
            form
        }
        _state.value = current.copy(form = safe, error = 0)
    }

    /** بحث الموكل: بعد وقفة قصيرة، لأن المحامي بيكتب بالصوت أو بالإيد. */
    /** The client search, after a short pause, because the lawyer types by voice or by hand. */
    fun onClientQueryChange(text: String) {
        searchJob?.cancel()
        // خانة فاضية مش بحث: الأرشيف كله مش نتيجة، والبحث بيتوقف لحد ما يتكتب اسم أو كود.
        // An empty box is not a search: the whole archive is not an answer, so the search waits for
        // a name or a code.
        if (text.isBlank()) {
            _state.value = _state.value.copy(clientQuery = text, clientMatches = emptyList(), error = 0)
            return
        }
        _state.value = _state.value.copy(clientQuery = text, error = 0)
        searchJob = viewModelScope.launch {
            delay(SEARCH_PAUSE_MS)
            val matches = withContext(Dispatchers.IO) {
                Db.lawyer(context).search(text, limit = MAX_CLIENT_MATCHES)
            }
            // البحث بيرجع عشرين نتيجة كتير على شاشة واحدة: المحامي بيكتب حرفين وبيلاقي اللي هو عايزه.
            // The search returns twenty at most: one screenful, and two letters usually find the file.
            _state.value = _state.value.copy(
                clientMatches = matches.take(MAX_CLIENT_MATCHES),
                clientSearchCapped = matches.size >= MAX_CLIENT_MATCHES
            )
        }
    }

    /** اختيار موكل من نتايج البحث: معرّفه واسمه بيروحوا للجلسة. / Picking a client puts its id and name on the session. */
    fun pickClient(id: String) {
        viewModelScope.launch {
            val client = withContext(Dispatchers.IO) { clientRow(id) }
            if (client == null) {
                // الموكل اختفى بين النتايج والاختيار: الشاشة بتقول بدل ما ترجع صامتة.
                // The client went between the results and the pick: the screen says so instead of
                // coming back silent.
                _state.value = _state.value.copy(
                    clientMatches = emptyList(),
                    error = R.string.session_client_pick_missing
                )
                return@launch
            }
            val current = _state.value
            _state.value = current.copy(
                selectedClient = client,
                form = current.form.copy(clientId = client.id, clientName = client.name),
                clientQuery = "",
                clientMatches = emptyList(),
                error = 0
            )
        }
    }

    /** شيل الاختيار: الجلسة ترجع لاسم مكتوب بالإيد. / Clearing the pick returns the session to a typed name. */
    fun clearClient() {
        // «شيل الاختيار» بيفكّ الربط بس. الاسم المسجل بيفضل في خانته، والخانة بترجع قابلة للكتابة،
        // فالمحامي لو عايز يغيّره يغيّره بإيده. الاسم التاريخي ما بيضيعش بمجرد فكّ ربط.
        // "Clear the pick" only unlinks. The recorded name stays in its field and the field becomes
        // writable again, so changing it is a deliberate edit. The historical name is never lost just
        // by unlinking.
        val current = _state.value
        _state.value = current.copy(
            selectedClient = null,
            form = current.form.copy(clientId = "")
        )
    }

    /**
     * تسجيل موكل جديد من نص البحث: بيتضاف للأرشيف بكود متولّد، وبيتختار للجلسة على طول. الاسم لازم،
     * والتكرار مش المفروض يحصل، فلو حصل الشاشة بتقول.
     *
     * Registering a new client from the search text: it is added to the archive with a generated code
     * and picked for the session at once. The name is required, and a duplicate should never happen,
     * so the screen says so when it does.
     */
    fun createClient() {
        val name = _state.value.clientQuery.ifBlank { _state.value.form.clientName }
        if (name.isBlank()) {
            _state.value = _state.value.copy(error = R.string.session_client_needs_name)
            return
        }
        viewModelScope.launch {
            val id = withContext(Dispatchers.IO) { Db.lawyer(context).addClient(name.trim(), "", "") }
            if (id == null) {
                _state.value = _state.value.copy(error = R.string.session_client_duplicate)
                return@launch
            }
            val client = withContext(Dispatchers.IO) { clientRow(id) } ?: return@launch
            val current = _state.value
            _state.value = current.copy(
                selectedClient = client,
                form = current.form.copy(clientId = client.id, clientName = client.name),
                clientQuery = "",
                clientMatches = emptyList(),
                error = 0,
                notice = R.string.session_client_created
            )
        }
    }

    /** فتح جلسة للتعديل: خاناتها بتتملي من المحفوظ، وموكلها بيرجع مختار لو مربوط بملف. */
    /** Opening a session for editing fills its fields, and its client comes back picked when it is linked. */
    fun startEdit(session: Session) {
        _state.value = _state.value.copy(
            editingId = session.id,
            form = SessionDraft(
                clientId = session.clientId,
                clientName = session.clientName,
                court = session.court,
                day = session.day,
                time = session.time,
                note = session.note,
                remindMinutes = session.remindMinutes
            ),
            selectedClient = null,
            clientQuery = "",
            clientMatches = emptyList(),
            clientLoading = session.clientId.isNotEmpty(),
            error = 0,
            notice = 0
        )
        if (session.clientId.isEmpty()) return
        viewModelScope.launch {
            val client = withContext(Dispatchers.IO) { clientRow(session.clientId) }
            if (_state.value.editingId != session.id) return@launch
            if (client == null) {
                // الموكل اتشال من الأرشيف: الجلسة بتفتح باسمها من غير ربط، ومفيش ربط ميت بيفضل مخزَّن.
                // The client is gone from the archive: the session opens with its name and no link,
                // and no dead link stays stored.
                _state.value = _state.value.copy(
                    form = _state.value.form.copy(clientId = ""),
                    selectedClient = null,
                    clientLoading = false,
                    notice = R.string.session_client_missing
                )
                return@launch
            }
            _state.value = _state.value.copy(selectedClient = client, clientLoading = false)
        }
    }

    fun cancelEdit() {
        _state.value = _state.value.copy(
            editingId = "",
            form = SessionDraft(),
            selectedClient = null,
            clientQuery = "",
            clientMatches = emptyList(),
            clientLoading = false,
            error = 0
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
        // ضغطة تانية والزرار شغال؟ مفيش جلستين. الضغط المتكرر بيقفل على أول مرة.
        // A second tap while the first save runs? Never two sessions. A repeat stops at the first.
        if (current.saving) return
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
        _state.value = current.copy(saving = true, error = 0)
        viewModelScope.launch {
            // الربط بيتأكد قبل الحفظ: لو الموكل اتشال من الأرشيف، الجلسة بتتحفظ باسمها من غير ربط
            // بدل ما تفضل شايلة معرّف موكل مش موجود. والخزن نفسه بيتأكد تاني في نفس المعاملة، فمفيش
            // فجوة بين القراءة والكتابة لو شاشتين بيحفظوا في نفس اللحظة.
            // The link is checked before saving: if the client is gone from the archive, the session
            // is saved with its name and no link instead of keeping a missing client's id. The store
            // checks again inside its own transaction, so there is no gap between the read and the
            // write when two screens save at the same moment.
            var linkedClient = true
            val savedId: String
            try {
                linkedClient = withContext(Dispatchers.IO) { linkedClientExists(draft) }
                val toSave = if (linkedClient) draft else draft.copy(clientId = "")
                savedId = withContext(Dispatchers.IO) { write(current.editingId, toSave) }
            } catch (e: Exception) {
                // الجلسة ما اتخزنتش: الشاشة بتقول وتفضل شغالة، ومفيش حالة معلّقة.
                // The session was not stored: the screen says so and stays usable, with nothing
                // left hanging.
                com.maat.legal.util.ErrorLog.record(context, "session_save", e)
                _state.value = _state.value.copy(saving = false, error = R.string.session_save_failed)
                return@launch
            }
            // الجلسة اتخزنت خلاص. لو التنبيه هو اللي فشل، الرسالة بتقول كده، مش «الحفظ فشل».
            // The session is stored. If the reminder is what failed, the message says so, and never
            // "the save failed".
            var reminderOk = true
            try {
                reminderOk = withContext(Dispatchers.IO) { setReminder(savedId) }
            } catch (e: Exception) {
                reminderOk = false
                com.maat.legal.util.ErrorLog.record(context, "session_reminder", e)
            }
            _state.value = _state.value.copy(
                editingId = "",
                form = SessionDraft(),
                selectedClient = null,
                clientQuery = "",
                clientMatches = emptyList(),
                clientLoading = false,
                notice = when {
                    !reminderOk -> R.string.session_saved_no_reminder
                    linkedClient -> R.string.session_saved
                    else -> R.string.session_client_missing
                },
                saving = false,
                error = 0
            )
            load()
        }
    }

    /** هل الموكل المربوط لسه في الأرشيف؟ / Is the linked client still in the archive? */
    private fun linkedClientExists(draft: SessionDraft): Boolean {
        if (draft.clientId.isEmpty()) return true
        return clientRow(draft.clientId) != null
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

    /**
     * بيظبط التنبيه، وبيرجع إنه هيشتغل فعلًا: المنبّه اتظبط، والإشعارات مش مقفولة على الموبايل.
     * المنبّه بيتظبط حتى لو الإشعارات مقفولة، والساعة هتصحّي النظام، بس مفيش حاجة هتظهر، فالشاشة
     * لازم تقول كده بدل ما تسيب المحامي مستني تنبيه مش جاي.
     *
     * Sets the reminder, and returns whether it will actually reach the lawyer: the alarm is set and
     * notifications are not switched off. The alarm is set even with notifications off, and the clock
     * still wakes the system, but nothing appears, so the screen has to say so instead of leaving the
     * lawyer waiting for a reminder that never comes.
     */
    private fun setReminder(id: String): Boolean {
        val saved = Db.sessions(context).session(id) ?: return true
        SessionReminders.ensureChannel(context)
        val scheduled = SessionReminders.schedule(context, saved)
        if (!scheduled) return false
        if (saved.remindMinutes <= 0) return true
        return androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** ملف الموكل كصف للاختيار، أو null لو الملف اتشال من الأرشيف. */
    /** The client's file as a pick row, or null when the file is gone from the archive. */
    private fun clientRow(id: String): ClientRow? {
        val file = Db.lawyer(context).client(id) ?: return null
        return ClientRow(
            id = file.id,
            name = file.name,
            code = file.code,
            phone = file.phone,
            caseCount = 0,
            updatedAt = file.updatedAt
        )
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

    private companion object {
        /** وقفة البحث: واحدة لكل حرف بتبقى قراءة زيادة على الفاضي. / One search per letter is a wasted read. */
        const val SEARCH_PAUSE_MS = 200L

        /** أقصى عدد نتايج لبحث الموكل في الشاشة. / The most client results the screen lists. */
        const val MAX_CLIENT_MATCHES = 20
    }
}
