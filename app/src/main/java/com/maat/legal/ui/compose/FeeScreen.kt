package com.maat.legal.ui.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.lawyer.fees.BracketStep
import com.maat.legal.lawyer.fees.FeeItem
import com.maat.legal.lawyer.fees.FeeOutcome
import com.maat.legal.lawyer.fees.FeeText
import com.maat.legal.lawyer.fees.PercentFee
import com.maat.legal.ui.FeeViewModel
import com.maat.legal.util.toArabicDigits

/** اللي الشاشة بتطلبه من صاحبها: بند يتختار، وقيمة تتكتب. / What the screen asks: a row to choose and a value to type. */
interface FeeActions {
    fun onSelect(id: String)
    fun onValueChange(text: String)
    fun onOpenSource(url: String)
}

/**
 * شاشة حاسبة الرسوم: قيمة الدعوى، ونوع الرسم، والنتيجة بالنسب أو المبالغ والحد الأدنى والأقصى
 * مطبقين، وسطر «عن الحاسبة».
 *
 * The fees calculator screen: the claim's value, the fee's type, the result in rates or amounts with
 * the floor and the cap applied, and the "about" line.
 */
@Composable
fun FeeScreen(state: FeeViewModel.UiState, actions: FeeActions) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
    ) {
        ValueSection(state, actions)
        TypesSection(state, actions)
        val outcome = state.outcome
        val item = state.outcomeFor
        if (outcome != null && item != null) ResultSection(outcome, item, actions)
        AboutSection()
        ReferenceSection(state.reference)
    }
}

/** قيمة الدعوى. / The claim's value. */
@Composable
private fun ValueSection(state: FeeViewModel.UiState, actions: FeeActions) {
    val c = LocalMaatColors.current
    MaatSectionTitle(stringResource(R.string.fees_value_h))
    LawyerField(
        label = stringResource(R.string.fees_value_hint),
        value = state.valueText,
        onChange = { actions.onValueChange(it) },
        tag = "fees_value"
    )
    if (state.valueBad) {
        Text(
            text = stringResource(R.string.fees_value_bad),
            color = c.accent2,
            fontSize = 16.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("fees_value_bad")
        )
    }
}

/** بنود الرسوم اللي بتدي مبلغًا أو مراجعة، والمختار بيتقال إنه مختار. */
/** The rows that give an amount or a review; the chosen one says so. */
@Composable
private fun TypesSection(state: FeeViewModel.UiState, actions: FeeActions) {
    MaatSectionTitle(stringResource(R.string.fees_type_h))
    for (item in state.items) {
        val selected = item.id == state.selectedId
        val base = stringResource(
            if (selected) R.string.fees_type_row_selected else R.string.fees_type_row,
            item.title
        )
        val description = if (item.review) base + " " + stringResource(R.string.fees_review_manual) else base
        LawyerRow(
            text = item.title + "\n" + item.amountText.toArabicDigits(),
            description = description,
            tag = "fees_item_" + item.id,
            onClick = { actions.onSelect(item.id) }
        )
    }
}

/**
 * النتيجة: بتنعلن مرة واحدة لما تتغير (live region)، والبند المعلّم «مراجعة» بيتعلن فورًا زي
 * role=alert، ومابيتعرضش له رقم نهائي.
 *
 * The result: announced as one block when it changes (a live region), and a row flagged review is
 * announced at once, like role=alert, with no final number shown for it.
 */
@Composable
private fun ResultSection(outcome: FeeOutcome, item: FeeItem, actions: FeeActions) {
    val c = LocalMaatColors.current
    MaatSectionTitle(stringResource(R.string.fees_result_h))
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("fees_result")
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
    ) {
        when (outcome) {
            is FeeOutcome.Percent -> PercentLines(outcome.result)
            is FeeOutcome.Amount -> AmountLines(outcome)
            is FeeOutcome.Choices -> ChoiceLines(outcome)
            is FeeOutcome.NeedsValue -> Line(stringResource(R.string.fees_need_value), c.text, "fees_need_value")
            else -> Unit
        }
    }
    when (outcome) {
        is FeeOutcome.Review -> ReviewAlert(outcome.amountText)
        is FeeOutcome.Manual -> Text(
            text = stringResource(R.string.fees_manual_note),
            color = c.text,
            fontSize = 16.sp,
            lineHeight = 26.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("fees_manual")
        )
        else -> Unit
    }
    Text(
        text = stringResource(R.string.fees_article_line, item.article.toArabicDigits(), item.year.toArabicDigits()),
        color = c.text,
        fontSize = 16.sp,
        lineHeight = 26.sp,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("fees_article")
    )
    Text(
        text = stringResource(R.string.fees_item_text, item.amountText.toArabicDigits()),
        color = c.textSecondary,
        fontSize = 15.sp,
        lineHeight = 24.sp,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("fees_item_text")
    )
    Text(
        text = stringResource(R.string.deadline_source_line, item.sourceShort.toArabicDigits()),
        color = c.textSecondary,
        fontSize = 15.sp,
        lineHeight = 24.sp,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp).testTag("fees_source")
    )
    if (item.sourceUrl.isNotBlank()) {
        LawyerAction(
            text = stringResource(R.string.source_view),
            primary = false,
            onClick = { actions.onOpenSource(item.sourceUrl) },
            tag = "fees_source_open"
        )
    }
}

/** النسبة: المبلغ النهائي، وخطوات الحساب، والحد الأقصى اللي بيخص القيمة، وما اطبق منها. */
/** The rate: the final amount, the steps, the cap that fits the value, and which limit applied. */
@Composable
private fun PercentLines(fee: PercentFee) {
    val c = LocalMaatColors.current
    Line(stringResource(R.string.fees_fee_line, FeeText.amount(fee.fee)), c.accent2, "fees_fee", bold = true)
    for (step in fee.steps) {
        Line(stepLine(step), c.text, null)
    }
    Line(
        stringResource(R.string.fees_cap_line, FeeText.amount(fee.cap), fee.capArticle.toArabicDigits()),
        c.textSecondary,
        "fees_cap"
    )
    if (fee.capApplied) {
        Line(stringResource(R.string.fees_cap_applied, FeeText.amount(fee.raw), FeeText.amount(fee.fee)), c.text, null)
    }
    if (fee.floorApplied) {
        Line(stringResource(R.string.fees_floor_applied, FeeText.amount(fee.raw), FeeText.amount(fee.fee)), c.text, null)
    }
}

/** مبلغ ثابت، ومعه مبلغ كل ورقة تزيد لو البند بيقول كده. / A fixed amount, with its per-extra when it has one. */
@Composable
private fun AmountLines(outcome: FeeOutcome.Amount) {
    val c = LocalMaatColors.current
    Line(stringResource(R.string.fees_fee_line, FeeText.amount(outcome.amount)), c.accent2, "fees_fee", bold = true)
    val perExtra = outcome.perExtra
    if (perExtra != null) {
        Line(stringResource(R.string.fees_per_extra_line, FeeText.amount(perExtra)), c.text, "fees_per_extra")
    }
}

/** مبالغ بحسب الحالة، والحد الأقصى لو البند ليه حد. / Amounts by case, with the cap when the row has one. */
@Composable
private fun ChoiceLines(outcome: FeeOutcome.Choices) {
    val c = LocalMaatColors.current
    for (variant in outcome.variants) {
        Line(stringResource(R.string.fees_variant_line, variant.label, FeeText.amount(variant.amount)), c.text, null)
    }
    val cap = outcome.cap
    if (cap != null) {
        Line(stringResource(R.string.fees_choices_cap, FeeText.amount(cap)), c.textSecondary, "fees_choices_cap")
    }
}

/** تنبيه المراجعة: بيتعلن فورًا. / The review warning: announced at once. */
@Composable
private fun ReviewAlert(amountText: String) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .testTag("fees_review_alert")
            .semantics { liveRegion = LiveRegionMode.Assertive }
    ) {
        Text(
            text = stringResource(R.string.fees_review_manual),
            color = c.accent2,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp).semantics { heading() }
        )
        Text(
            text = amountText.toArabicDigits(),
            color = c.text,
            fontSize = 16.sp,
            lineHeight = 26.sp,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** سطر «عن الحاسبة». / The "about" line. */
@Composable
private fun AboutSection() {
    val c = LocalMaatColors.current
    MaatSectionTitle(stringResource(R.string.fees_about_h))
    Text(
        text = stringResource(R.string.fees_about),
        color = c.text,
        fontSize = 16.sp,
        lineHeight = 26.sp,
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("fees_about")
    )
}

/** بنود الجدول التانية: القواعد اللي بتتقرا ومابتدّيش مبلغًا. / The other rows: rules that give no amount. */
@Composable
private fun ReferenceSection(reference: List<FeeItem>) {
    val c = LocalMaatColors.current
    if (reference.isEmpty()) return
    MaatSectionTitle(stringResource(R.string.fees_reference_h))
    for (item in reference) {
        Text(
            text = item.title + "\n" + item.amountText.toArabicDigits(),
            color = c.text,
            fontSize = 16.sp,
            lineHeight = 26.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)
        )
        Text(
            text = stringResource(R.string.deadline_article_h, item.article.toArabicDigits()) + " · " +
                item.sourceShort.toArabicDigits(),
            color = c.textSecondary,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
        )
    }
}

/** سطر نتيجة واحد. / One result line. */
@Composable
private fun Line(text: String, color: androidx.compose.ui.graphics.Color, tag: String?, bold: Boolean = false) {
    Text(
        text = text,
        color = color,
        fontSize = if (bold) 22.sp else 16.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        lineHeight = if (bold) 30.sp else 26.sp,
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp).then(
            if (tag == null) Modifier else Modifier.testTag(tag)
        )
    )
}

/** سطر خطوة نسبة. / One rate step's line. */
@Composable
private fun stepLine(step: BracketStep): String {
    val amount = FeeText.amount(step.amount)
    val upTo = step.upTo
    return if (upTo == null) {
        stringResource(R.string.fees_step_open, FeeText.amount(step.from), step.percent.toArabicDigits(), amount)
    } else {
        stringResource(
            R.string.fees_step_line,
            FeeText.amount(step.from),
            FeeText.amount(upTo),
            step.percent.toArabicDigits(),
            amount
        )
    }
}
