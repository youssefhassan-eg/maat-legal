package com.maat.legal.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maat.legal.data.Db
import com.maat.legal.data.DeadlineTable
import com.maat.legal.lawyer.deadlines.CivilDates
import com.maat.legal.lawyer.deadlines.DeadlineCalculator
import com.maat.legal.lawyer.deadlines.DeadlineResult
import com.maat.legal.lawyer.deadlines.DistanceRules
import com.maat.legal.lawyer.deadlines.Procedure
import com.maat.legal.lawyer.deadlines.Residence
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
     * [periods] البنود اللي ليها مدة، و[reference] البنود اللي بتتقرا. [resultFor] هو البند اللي
     * النتيجة بتاعته. [startBad] و[distanceBad] بيقولوا إن المدخل مش مفهوم، فمفيش نتيجة بدل نتيجة غلط.
     *
     * [periods] are the rows with a period and [reference] the rows that are read. [resultFor] is the
     * row the result belongs to. [startBad] and [distanceBad] say the input cannot be read, so there
     * is no result instead of a wrong one.
     */
    data class UiState(
        val listed: List<Procedure> = emptyList(),
        val reference: List<Procedure> = emptyList(),
        val selectedId: String = "",
        val startText: String = "",
        val distanceText: String = "",
        val residence: Residence = Residence.INSIDE,
        val holidaysCount: Int = 0,
        val result: DeadlineResult? = null,
        val resultFor: Procedure? = null,
        /** بند معلوماتي مختار: بيظهر نصه ومادته، ومن غير تاريخ. / An informational row: text and article, no date. */
        val infoFor: Procedure? = null,
        val startBad: Boolean = false,
        val distanceBad: Boolean = false,
        val imported: Int = 0,
        val skipped: Int = 0,
        val loading: Boolean = true
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var holidays: Set<Long> = emptySet()
    private var holidaysLoaded: Boolean = false
    private var calculator: DeadlineCalculator? = null

    private companion object {
        /** قائمة ٢٠٢٦ الجاهزة في الـassets. / The ready 2026 list in the assets. */
        const val BUNDLED_HOLIDAYS = "deadlines/holidays-2026.txt"
    }

    init {
        viewModelScope.launch {
            val table = withContext(Dispatchers.IO) { runCatching { DeadlineTable.load(context) }.getOrNull() }
            holidays = withContext(Dispatchers.IO) { Db.lawyer(context).holidays() }
            holidaysLoaded = holidays.isNotEmpty()
            val rules: DistanceRules? = table?.distance
            calculator = rules?.let { DeadlineCalculator(it) }
            _state.value = _state.value.copy(
                listed = table?.listed.orEmpty(),
                reference = table?.reference.orEmpty(),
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

    /** الموطن: خارج مصر، أو مناطق الحدود، أو داخل مصر. / The home: abroad, the border areas, or inside Egypt. */
    fun setResidence(residence: Residence) {
        _state.value = _state.value.copy(residence = residence)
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
     * الحساب: التاريخ لازم يتقري، والبند لازم يتختار، والباقي اختياري. لو التاريخ مش مفهوم، النتيجة
     * بتتشال وبتظهر جملة تقول كده، بدل ما تفضل نتيجة قديمة على الشاشة.
     *
     * The computation: the date has to be readable and a row has to be chosen; the rest is optional.
     * When the date cannot be read the result is cleared and a line says so, instead of an old result
     * staying on the screen.
     */
    private fun recompute() {
        val s = _state.value
        val procedure = s.listed.firstOrNull { it.id == s.selectedId }
        val start = CivilDates.parseIso(s.startText)
        val kmText = CivilDates.asciiDigits(s.distanceText).trim()
        val km = kmText.toIntOrNull()
        val distanceBad = kmText.isNotEmpty() && (km == null || km < 0)
        val engine = calculator
        if (procedure == null || start == null || engine == null) {
            _state.value = s.copy(
                result = null,
                resultFor = null,
                infoFor = if (procedure != null && procedure.days == null) procedure else null,
                startBad = s.startText.isNotBlank() && start == null,
                distanceBad = distanceBad
            )
            return
        }
        val result = engine.compute(
            start = start,
            procedure = procedure,
            holidays = holidays,
            holidayListLoaded = holidaysLoaded,
            distanceKm = if (distanceBad) 0 else (km ?: 0),
            residence = s.residence
        )
        _state.value = s.copy(
            result = result,
            resultFor = procedure,
            infoFor = null,
            startBad = false,
            distanceBad = distanceBad
        )
    }
}
