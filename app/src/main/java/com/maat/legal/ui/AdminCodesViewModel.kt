package com.maat.legal.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maat.legal.lessons.AccessCode
import com.maat.legal.lessons.SubmissionBackend
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * اللي استماع الأكواد بيرجّعه: الأكواد اللي لسه مااستعملتش، وإيميلات المعلمين المعتمدين. القيمة
 * `null` معناها الاستماع لسه ماجابش أول نتيجة، والشاشة بتستنى.
 *
 * What the codes watch brings back: the codes not used yet, and the approved teacher emails. A `null`
 * means the watch has not brought its first answer yet, and the screen waits for it.
 */
data class AdminCodesState(
    val codes: Result<List<AccessCode>>? = null,
    val teacherEmails: Result<Set<String>>? = null
)

/**
 * صاحب استماع الأكواد في لوحة الأدمن: بيجمع الـFlowين ويحفظهم في StateFlow، والشاشة بتترسم لما
 * يوصلوا ومابتسمعش السحابة بنفسها.
 *
 * The owner of the codes watch in the admin dashboard: it collects the two Flows and keeps them in a
 * StateFlow, and the screen draws when they arrive, never listening to the cloud itself.
 */
@HiltViewModel
class AdminCodesViewModel @Inject constructor(
    private val backend: SubmissionBackend
) : ViewModel() {

    private val _state = MutableStateFlow(AdminCodesState())
    val state: StateFlow<AdminCodesState> = _state.asStateFlow()

    /** الاستماعات الشغالة، عشان إعادة التحميل تقفلها وتبدأ من الأول بدل ما يبقى اتنين. */
    /** The watches running now, so a reload closes them and starts over instead of running two. */
    private var watching: List<Job> = emptyList()

    /**
     * بيبدأ الاستماع من الأول: الحالة بتترجع فاضية، فالرسم مايستناش نتيجة قديمة من تحميل فات.
     * Starts the watch over: the state goes back to empty, so a draw never waits on an old load's
     * answer.
     */
    fun start() {
        watching.forEach { it.cancel() }
        _state.value = AdminCodesState()
        watching = listOf(
            viewModelScope.launch {
                backend.watchAdminCodes().collect { result ->
                    _state.value = _state.value.copy(codes = result)
                }
            },
            viewModelScope.launch {
                backend.watchAdminTeacherEmails().collect { result ->
                    _state.value = _state.value.copy(teacherEmails = result)
                }
            }
        )
    }
}
