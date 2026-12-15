package com.maat.legal.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maat.legal.data.DeadlineTable
import com.maat.legal.data.Db
import com.maat.legal.lawyer.deadlines.CivilDates
import com.maat.legal.lawyer.deadlines.DeadlineCalculator
import com.maat.legal.lawyer.deadlines.DeadlineResult
import com.maat.legal.lawyer.deadlines.Procedure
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
 * حاسبة المواعيد: بتقرا الجدول مرة واحدة، وبتقرا قائمة العطلات من الجهاز، وبتحسب مع كل تغيير في
 * الخانات. الحساب نفسه في [DeadlineCalculator] ومابيعرفش حاجة عن الشاشة.
 *
 * The deadline calculator: it reads the table once, reads the holiday list from the device, and
 * computes on every change in the fields. The computation itself lives in [DeadlineCalculator] and
 * knows nothing about the screen.
 */
@HiltViewModel
class DeadlineViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    /**
     * [resultFor] هو الإجراء اللي النتيجة بتاعته، عشان الشاشة تعرض نص المادة الصح ومعاه النتيجة.
     * [startBad] بتقول إن التاريخ اللي مكتوب مش مفهوم، فمفيش نتيجة بدل نتيجة غلط.
     *
     * [resultFor] is the procedure the result belongs to, so the screen shows the right article text
     * with the result. [startBad] says the written date cannot be read, so there is no result instead
     * of a wrong one.
     */
    data class UiState(
        val procedures: List<Procedure> = emptyList(),
        val selectedId: String = "",
        val startText: String = "",
        val distanceText: String = "",
        val abroad: Boolean = false,
        val border: Boolean = false,
        val holidaysCount: Int = 0,
        val result: DeadlineResult? = null,
        val resultFor: Procedure? = null,
        val startBad: Boolean = false,
        val imported: Int = 0,
        val skipped: Int = 0,
        val rules: List<String> = emptyList(),
        val unverified: List<String> = emptyList(),
        val loading: Boolean = true
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var holidays: Set<Long> = emptySet()

    private companion object {
        /** قائمة ٢٠٢٦ الجاهزة في الـassets. / The ready 2026 list in the assets. */
        const val BUNDLED_HOLIDAYS = "deadlines/holidays-2026.txt"
    }
    private var holidaysLoaded: Boolean = false

    init {
        viewModelScope.launch {
            val table = withContext(Dispatchers.IO) { runCatching { DeadlineTable.load(context) }.getOrNull() }
            holidays = withContext(Dispatchers.IO) { Db.lawyer(context).holidays() }
            holidaysLoaded = holidays.isNotEmpty()
            if (table == null) {
                _state.value = _state.value.copy(loading = false)
                return@launch
            }
            _state.value = _state.value.copy(
                procedures = table.procedures,
                rules = table.rules.values.toList(),
                unverified = table.unverified,
                holidaysCount = holidays.size,
                loading = false
            )
            recompute()
        }
    }

    fun select(id: String) {
        _state.value = _state.value.copy(selectedId = id)
        recompute()
    }

    fun setStart(text: String) {
        _state.value = _state.value.copy(startText = text)
        recompute()
    }

    fun setDistance(text: String) {
        _state.value = _state.value.copy(distanceText = text)
        recompute()
    }

    fun toggleAbroad() {
        _state.value = _state.value.copy(abroad = !_state.value.abroad, border = false)
        recompute()
    }

    fun toggleBorder() {
        _state.value = _state.value.copy(border = !_state.value.border, abroad = false)
        recompute()
    }

    /** استيراد قائمة العطلات من ملف بيختاره المحامي. / Importing the holiday list from a file the lawyer picks. */
    fun importHolidays(uri: Uri) {
        viewModelScope.launch {
            val lines = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readLines() }
                }.getOrNull().orEmpty()
            }
            applyImport(lines)
        }
    }

    /**
     * استيراد قائمة ٢٠٢٦ الجاهزة اللي في الـassets بضغطة. القائمة بيانات مش كود، وكل تاريخ فيها
     * مسنود بقرار، ومابتتنسخش لسنة تانية.
     *
     * Importing the ready 2026 list that sits in the assets in one tap. The list is data, not code,
     * every date in it rests on a decision, and it is never copied to another year.
     */
    fun importBundledHolidays() {
        viewModelScope.launch {
            val lines = withContext(Dispatchers.IO) {
                runCatching {
                    context.assets.open(BUNDLED_HOLIDAYS).bufferedReader().use { it.readLines() }
                }.getOrNull().orEmpty()
            }
            applyImport(lines)
        }
    }

    private suspend fun applyImport(lines: List<String>) {
        val counts = withContext(Dispatchers.IO) { Db.lawyer(context).importHolidays(lines) }
        holidays = withContext(Dispatchers.IO) { Db.lawyer(context).holidays() }
        holidaysLoaded = holidays.isNotEmpty()
        _state.value = _state.value.copy(
            holidaysCount = holidays.size,
            imported = counts.first,
            skipped = counts.second
        )
        recompute()
    }

    fun clearHolidays() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { Db.lawyer(context).clearHolidays() }
            holidays = emptySet()
            holidaysLoaded = false
            _state.value = _state.value.copy(holidaysCount = 0, imported = 0, skipped = 0)
            recompute()
        }
    }

    /**
     * الحساب: التاريخ لازم يتقري، والإجراء لازم يتختار، والباقي اختياري. لو التاريخ مش مفهوم، النتيجة
     * بتتشال وبتظهر جملة تقول كده، بدل ما تفضل نتيجة قديمة على الشاشة.
     *
     * The computation: the date has to be readable and a procedure has to be chosen; the rest is
     * optional. When the date cannot be read the result is cleared and a line says so, instead of an
     * old result staying on the screen.
     */
    private fun recompute() {
        val s = _state.value
        val procedure = s.procedures.firstOrNull { it.id == s.selectedId }
        val start = CivilDates.parseIso(s.startText)
        if (procedure == null || start == null) {
            _state.value = s.copy(
                result = null,
                resultFor = null,
                startBad = s.startText.isNotBlank() && start == null
            )
            return
        }
        val result = DeadlineCalculator.compute(
            start = start,
            procedure = procedure,
            holidays = holidays,
            holidayListLoaded = holidaysLoaded,
            distanceKm = s.distanceText.trim().toIntOrNull() ?: 0,
            abroad = s.abroad,
            border = s.border
        )
        _state.value = s.copy(result = result, resultFor = procedure, startBad = false)
    }
}
