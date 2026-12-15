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
    /** رقم التحميل اللي الحالة دي بتاعته: نتيجة استماع قديم مالهاش دعوة تترسم على تحميل جديد. */
    /** The number of the load this state belongs to: an old watch's answer has no business being drawn on a new load. */
    val generation: Int = 0,
    val codes: Result<List<AccessCode>>? = null,
    val teacherEmails: Result<Set<String>>? = null
) {
    /** الحالة دي بتاعة التحميل ده؟ / Whether this state belongs to that load. */
    internal fun belongsTo(gen: Int): Boolean = generation == gen
}

/**
 * نتيجة أكواد جاية من استماع جيله [gen]: بتتحط على الحالة بس لو الحالة بتاعة نفس الجيل، وغير كده
 * الحالة بترجع زي ما هي ونتيجة الاستماع القديم بتترمي.
 * An answer from the watch of generation [gen]: it lands on the state only when the state belongs to
 * that same generation; otherwise the state comes back unchanged and the old watch's answer is dropped.
 */
internal fun AdminCodesState.codesFrom(gen: Int, r: Result<List<AccessCode>>): AdminCodesState =
    if (belongsTo(gen)) copy(codes = r) else this

/** نفس الحكاية لإيميلات المعلمين. / The same for the teacher emails. */
internal fun AdminCodesState.teacherEmailsFrom(gen: Int, r: Result<Set<String>>): AdminCodesState =
    if (belongsTo(gen)) copy(teacherEmails = r) else this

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

    /**
     * رقم التحميل الشغال دلوقتي. لازم يتقرا وقت الحاجة مش يتخزن في الشاشة: [start] بترفع الرقم وبتنشر
     * الحالة على طول، فالاستماع ممكن يرد جوه [start] نفسها قبل ما اللي نادى ياخد اللي رجع منها.
     * The number of the load running now. It has to be read when it is needed, never stored by the
     * screen: [start] raises it and publishes the state at once, so a watch can answer inside [start]
     * itself before the caller gets back what it returned.
     */
    val currentGeneration: Int get() = generation

    /** الاستماعات الشغالة، عشان إعادة التحميل تقفلها وتبدأ من الأول بدل ما يبقى اتنين. */
    /** The watches running now, so a reload closes them and starts over instead of running two. */
    private var watching: List<Job> = emptyList()

    /** رقم التحميل الحالي: بيزيد مع كل [start]، والاستماعات بتقارن نفسها بيه. */
    /** The current load number: it grows with every [start], and the watches compare themselves to it. */
    private var generation = 0

    /**
     * بيبدأ الاستماع من الأول: الحالة بتترجع فاضية، فالرسم مايستناش نتيجة قديمة من تحميل فات.
     * Starts the watch over: the state goes back to empty, so a draw never waits on an old load's
     * answer.
     */
    fun start(): Int {
        generation++
        val gen = generation
        watching.forEach { it.cancel() }
        _state.value = AdminCodesState(generation = gen)
        // كل استماع بيعرف جيله: الإلغاء مش فوري، فممكن استماع قديم يكون جوه كتابة لما الجديد يبدأ،
        // والجيل هو اللي يمنع نتيجته إنها تتحط على الحالة الجديدة.
        // Every watch knows its own generation: cancellation is not immediate, so an old watch can be
        // in the middle of a write when the new one starts, and the generation is what keeps its
        // answer off the new state.
        watching = listOf(
            viewModelScope.launch {
                backend.watchAdminCodes().collect { result -> _state.value = _state.value.codesFrom(gen, result) }
            },
            viewModelScope.launch {
                backend.watchAdminTeacherEmails().collect { result -> _state.value = _state.value.teacherEmailsFrom(gen, result) }
            }
        )
        return gen
    }
}
