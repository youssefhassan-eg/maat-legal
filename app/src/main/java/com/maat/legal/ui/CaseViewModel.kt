package com.maat.legal.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maat.legal.data.Db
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
 * القضية: عنوانها ومحكمتها ورقمها، وشرح القضية، وخانة الملاحظات. الخانتين الطويلتين بيتحفظوا لوحدهم،
 * والقصيرتين كمان، كله في نفس السطر بعد وقفة قصيرة من الكتابة.
 *
 * A case: its title, court and number, the case description, and the notes field. Both long fields
 * save themselves, and so do the short ones, all on the same row after a short pause in typing.
 */
@HiltViewModel
class CaseViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    /**
     * حالة القضية زي ما الشاشة شايفاها. الشاشة بتكتب فيها، والكتابة على القاعدة بعد وقفة.
     *
     * The case as the screen sees it. The screen writes into it, and the database write waits for a
     * pause.
     */
    data class UiState(
        val caseId: String = "",
        val title: String = "",
        val caseType: String = "",
        val court: String = "",
        val number: String = "",
        val description: String = "",
        val note: String = "",
        val loading: Boolean = true,
        val missing: Boolean = false
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var saveJob: Job? = null

    fun start(id: String) {
        if (_state.value.caseId == id && !_state.value.loading) return
        _state.value = UiState(caseId = id)
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) { Db.lawyer(context).caseFile(id) }
            if (file == null) {
                _state.value = _state.value.copy(loading = false, missing = true)
                return@launch
            }
            _state.value = UiState(
                caseId = file.id,
                title = file.title,
                caseType = file.caseType,
                court = file.court,
                number = file.number,
                description = file.description,
                note = file.note,
                loading = false,
                missing = false
            )
        }
    }

    fun onTitleChange(text: String) = edit { it.copy(title = text) }
    fun onCaseTypeChange(text: String) = edit { it.copy(caseType = text) }
    fun onCourtChange(text: String) = edit { it.copy(court = text) }
    fun onNumberChange(text: String) = edit { it.copy(number = text) }
    fun onDescriptionChange(text: String) = edit { it.copy(description = text) }
    fun onNoteChange(text: String) = edit { it.copy(note = text) }

    /** بيحفظ اللي على الشاشة دلوقتي، للخروج من غير ما نستنى الوقفة. */
    /** Writes what is on the screen now, for leaving without waiting for the pause. */
    fun saveNow() {
        val s = _state.value
        if (s.caseId.isEmpty()) return
        saveJob?.cancel()
        viewModelScope.launch { write(s) }
    }

    private fun edit(change: (UiState) -> UiState) {
        val next = change(_state.value)
        _state.value = next
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(SAVE_PAUSE_MS)
            write(next)
        }
    }

    private suspend fun write(s: UiState) {
        withContext(Dispatchers.IO) {
            Db.lawyer(context).updateCase(
                id = s.caseId,
                draft = com.maat.legal.lawyer.CaseDraft(
                    title = s.title,
                    caseType = s.caseType,
                    court = s.court,
                    number = s.number,
                    description = s.description,
                    note = s.note
                )
            )
        }
    }

    private companion object {
        const val SAVE_PAUSE_MS = 400L
    }
}
