package com.maat.legal.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maat.legal.data.FeeTable
import com.maat.legal.lawyer.fees.FeeCalculator
import com.maat.legal.lawyer.fees.FeeItem
import com.maat.legal.lawyer.fees.FeeOutcome
import com.maat.legal.lawyer.fees.FeeText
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
 * حاسبة الرسوم: بتقرا الجدول مرة واحدة، وبتعيد الحساب مع كل تغيير في القيمة أو في البند المختار.
 * الحساب نفسه في [FeeCalculator] ومابيعرفش حاجة عن الشاشة، والبند المستبعد مابيوصلش للشاشة أصلًا.
 *
 * The fees calculator: it reads the table once and recomputes on every change of the value or the
 * chosen row. The computation itself lives in [FeeCalculator] and knows nothing about the screen, and
 * the excluded row never reaches the screen at all.
 */
@HiltViewModel
class FeeViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    /**
     * [items] بنود القايمة، و[reference] بنود القواعد، و[outcomeFor] البند اللي النتيجة بتاعته،
     * و[valueBad] بتقول إن القيمة اللي مكتوبة مش رقم موجب.
     *
     * [items] are the listed rows, [reference] the rule rows, [outcomeFor] the row the result belongs
     * to, and [valueBad] says the written value is not a positive number.
     */
    data class UiState(
        val items: List<FeeItem> = emptyList(),
        val reference: List<FeeItem> = emptyList(),
        val selectedId: String = "",
        val valueText: String = "",
        val outcome: FeeOutcome? = null,
        val outcomeFor: FeeItem? = null,
        val valueBad: Boolean = false,
        val rulesArticle: String = "",
        val loading: Boolean = true
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var calculator: FeeCalculator? = null

    init {
        viewModelScope.launch {
            val table = withContext(Dispatchers.IO) { runCatching { FeeTable.load(context) }.getOrNull() }
            calculator = table?.rules?.let { FeeCalculator(it) }
            val first = table?.listed?.firstOrNull()
            _state.value = _state.value.copy(
                items = table?.listed.orEmpty(),
                reference = table?.reference.orEmpty(),
                selectedId = first?.id.orEmpty(),
                rulesArticle = table?.rules?.bracketArticle.orEmpty(),
                loading = false
            )
            recompute()
        }
    }

    fun select(id: String) {
        _state.value = _state.value.copy(selectedId = id)
        recompute()
    }

    fun setValue(text: String) {
        _state.value = _state.value.copy(valueText = text)
        recompute()
    }

    /**
     * الحساب: القيمة بتتقري، والبند المختار بيتحسب. القيمة السالبة أو اللي مش رقم مابتكسرش حاجة،
     * بتظهر رسالة وبتتشال النتيجة النسبية.
     *
     * The computation: the value is read and the chosen row is computed. A negative value or one that
     * is not a number breaks nothing: a message appears and the rate's result is cleared.
     */
    private fun recompute() {
        val s = _state.value
        val item = s.items.firstOrNull { it.id == s.selectedId }
        val engine = calculator
        val value = FeeText.parseValue(s.valueText)
        val bad = s.valueText.isNotBlank() && value == null
        if (item == null || engine == null) {
            _state.value = s.copy(outcome = null, outcomeFor = null, valueBad = bad)
            return
        }
        _state.value = s.copy(outcome = engine.outcome(item, value), outcomeFor = item, valueBad = bad)
    }
}
