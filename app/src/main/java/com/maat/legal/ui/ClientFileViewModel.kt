package com.maat.legal.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maat.legal.data.Db
import com.maat.legal.lawyer.CaseRow
import com.maat.legal.lawyer.ClientFile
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
 * ملف الموكل: بياناته، ونوتة المحامي عليه، وقضاياه. النوتة بتتحفظ لوحدها بعد وقفة قصيرة من الكتابة،
 * فمفيش زرار حفظ ومفيش نص بيضيع.
 *
 * A client's file: their details, the lawyer's note on them, and their cases. The note saves itself
 * after a short pause in typing, so there is no save button and no text gets lost.
 */
@HiltViewModel
class ClientFileViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    data class UiState(
        val client: ClientFile? = null,
        val cases: List<CaseRow> = emptyList(),
        val note: String = "",
        val loading: Boolean = true,
        val missing: Boolean = false,
        val needsCaseTitle: Boolean = false
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var clientId: String = ""
    private var noteJob: Job? = null

    fun start(id: String) {
        if (clientId == id && _state.value.client != null) return
        clientId = id
        load()
    }

    fun refresh() = load()

    /**
     * كتابة في نوتة الموكل: النص بيظهر على الشاشة فورًا، والكتابة على القاعدة بعد وقفة. الحفظ
     * المؤجل بيتلغي مع كل حرف جديد، فالقاعدة بتتكتب مرة واحدة بعد ما المحامي يخلص جملته.
     *
     * Writing in the client's note: the text shows at once and the database write waits for a pause.
     * The pending save is cancelled with every new letter, so the database is written once after the
     * lawyer finishes the sentence.
     */
    fun onNoteChange(text: String) {
        _state.value = _state.value.copy(note = text)
        noteJob?.cancel()
        noteJob = viewModelScope.launch {
            delay(SAVE_PAUSE_MS)
            withContext(Dispatchers.IO) { Db.lawyer(context).updateClientNote(clientId, text) }
        }
    }

    /** بيحفظ النوتة اللي على الشاشة دلوقتي، للخروج من الشاشة من غير ما نستنى الوقفة. */
    /** Writes the note that is on the screen now, for leaving the screen without waiting for the pause. */
    fun saveNoteNow() {
        val text = _state.value.note
        if (clientId.isEmpty()) return
        noteJob?.cancel()
        viewModelScope.launch {
            withContext(Dispatchers.IO) { Db.lawyer(context).updateClientNote(clientId, text) }
        }
    }

    fun addCase(title: String, caseType: String, court: String, number: String, onCreated: (String) -> Unit) {
        if (title.isBlank()) {
            _state.value = _state.value.copy(needsCaseTitle = true)
            return
        }
        viewModelScope.launch {
            val id = withContext(Dispatchers.IO) {
                Db.lawyer(context).addCase(
                    clientId,
                    com.maat.legal.lawyer.CaseDraft(
                        title = title,
                        caseType = caseType,
                        court = court,
                        number = number
                    )
                )
            }
            _state.value = _state.value.copy(needsCaseTitle = false)
            load()
            onCreated(id)
        }
    }

    private fun load() {
        viewModelScope.launch {
            val client = withContext(Dispatchers.IO) { Db.lawyer(context).client(clientId) }
            val cases = withContext(Dispatchers.IO) { Db.lawyer(context).cases(clientId) }
            _state.value = _state.value.copy(
                client = client,
                cases = cases,
                // النص اللي المحامي بيكتبه دلوقتي هو اللي بيفضل على الشاشة، مش اللي في القاعدة.
                // What the lawyer is typing now is what stays on the screen, not what is in the database.
                note = if (_state.value.note.isNotEmpty()) _state.value.note else client?.note.orEmpty(),
                loading = false,
                missing = client == null
            )
        }
    }

    private companion object {
        const val SAVE_PAUSE_MS = 400L
    }
}
