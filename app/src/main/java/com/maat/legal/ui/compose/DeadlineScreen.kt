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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.lawyer.deadlines.CivilDates
import com.maat.legal.lawyer.deadlines.DeadlineCalculator
import com.maat.legal.lawyer.deadlines.DeadlineResult
import com.maat.legal.lawyer.deadlines.Procedure
import com.maat.legal.lawyer.deadlines.ReviewReason
import com.maat.legal.ui.DeadlineViewModel
import com.maat.legal.util.toArabicDigits

/**
 * اللي الشاشة بتطلبه من صاحبها، مرة واحدة بدل تسع دوال في التوقيع.
 *
 * What the screen asks of its owner, once, instead of nine callbacks in the signature.
 */
interface DeadlineActions {
    fun onSelect(id: String)
    fun onStartChange(text: String)
    fun onDistanceChange(text: String)
    fun onToggleAbroad()
    fun onToggleBorder()
    fun onImportBundledHolidays()
    fun onImportHolidays()
    fun onClearHolidays()
}

/**
 * شاشة حاسبة المواعيد: الإجراء، وتاريخ الصدور أو الإعلان، والمسافة، والنتيجة مع نص المادة ومصدرها،
 * وأسباب المراجعة، وقائمة العطلات المستوردة.
 *
 * The deadline calculator screen: the procedure, the date of issuance or service, the distance, then
 * the result with the article text and source, the review reasons, and the imported holiday list.
 */
@Composable
fun DeadlineScreen(state: DeadlineViewModel.UiState, actions: DeadlineActions) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
    ) {
        ProceduresSection(state, actions)
        InputsSection(state, actions)
        val result = state.result
        val procedure = state.resultFor
        if (result != null && procedure != null) {
            ResultSection(result, procedure)
        }
        HolidaysSection(state, actions)
        NotesSection(state.rules, state.unverified)
    }
}

/** الإجراءات التمانية، والمختار بيتقال إنه مختار. / The eight procedures, and the chosen one says so. */
@Composable
private fun ProceduresSection(state: DeadlineViewModel.UiState, actions: DeadlineActions) {
    MaatSectionTitle(stringResource(R.string.deadline_procedure_h))
    for (p in state.procedures) {
        val selected = p.id == state.selectedId
        val description = stringResource(
            if (selected) R.string.deadline_procedure_row_selected else R.string.deadline_procedure_row,
            p.title,
            p.days.toArabicDigits()
        )
        LawyerRow(
            text = p.title + "\n" + p.days.toArabicDigits() + " " + stringResource(R.string.deadline_days),
            description = description,
            tag = "deadline_procedure_" + p.id,
            onClick = { actions.onSelect(p.id) }
        )
    }
}

/** التاريخ والمسافة والموطن. / The date, the distance and the home. */
@Composable
private fun InputsSection(state: DeadlineViewModel.UiState, actions: DeadlineActions) {
    val c = LocalMaatColors.current
    MaatSectionTitle(stringResource(R.string.deadline_start_h))
    LawyerField(
        label = stringResource(R.string.deadline_start_hint),
        value = state.startText,
        onChange = { actions.onStartChange(it) },
        tag = "deadline_start"
    )
    if (state.startBad) {
        Text(
            text = stringResource(R.string.deadline_start_bad),
            color = c.accent2,
            fontSize = 16.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("deadline_start_bad")
        )
    }
    LawyerField(
        label = stringResource(R.string.deadline_distance_hint),
        value = state.distanceText,
        onChange = { actions.onDistanceChange(it) },
        tag = "deadline_distance"
    )
    LawyerRow(
        text = stringResource(R.string.deadline_abroad),
        description = stringResource(
            if (state.abroad) R.string.deadline_toggle_on else R.string.deadline_toggle_off,
            stringResource(R.string.deadline_abroad)
        ),
        tag = "deadline_abroad",
        onClick = { actions.onToggleAbroad() }
    )
    LawyerRow(
        text = stringResource(R.string.deadline_border),
        description = stringResource(
            if (state.border) R.string.deadline_toggle_on else R.string.deadline_toggle_off,
            stringResource(R.string.deadline_border)
        ),
        tag = "deadline_border",
        onClick = { actions.onToggleBorder() }
    )
}

/** النتيجة: آخر يوم، واليوم اللي قبله لو امتد، وأسباب المراجعة، ونص المادة ومصدرها. */
/** The result: the last day, the day before it when it moved, the review reasons, and the article text and source. */
@Composable
private fun ResultSection(result: DeadlineResult, procedure: Procedure) {
    val c = LocalMaatColors.current
    MaatSectionTitle(stringResource(R.string.deadline_result_h))
    Text(
        text = stringResource(R.string.deadline_last_day, CivilDates.iso(result.lastDay).toArabicDigits()),
        color = c.accent2,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 30.sp,
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("deadline_last_day")
    )
    if (result.extended) {
        Text(
            text = stringResource(
                R.string.deadline_extended_from,
                CivilDates.iso(result.periodEnd).toArabicDigits()
            ),
            color = c.textSecondary,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("deadline_extended")
        )
    }
    if (result.distanceDays > 0) {
        Text(
            text = stringResource(R.string.deadline_distance_days, result.distanceDays.toArabicDigits()),
            color = c.textSecondary,
            fontSize = 16.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("deadline_distance_days")
        )
    }
    if (result.review.isNotEmpty()) {
        Text(
            text = stringResource(R.string.deadline_review_h),
            color = c.accent2,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).semantics { heading() }
        )
        for (reason in result.review) {
            Text(
                text = reviewLine(reason),
                color = c.text,
                fontSize = 16.sp,
                lineHeight = 26.sp,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
            )
        }
    }

    MaatSectionTitle(stringResource(R.string.deadline_article_h, procedure.articleRef))
    Text(
        text = procedure.article,
        color = c.text,
        fontSize = 16.sp,
        lineHeight = 28.sp,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("deadline_article")
    )
    Text(
        text = procedure.effective,
        color = c.textSecondary,
        fontSize = 15.sp,
        lineHeight = 24.sp,
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("deadline_effective")
    )
    Text(
        text = stringResource(R.string.deadline_source_line, procedure.source),
        color = c.textSecondary,
        fontSize = 15.sp,
        lineHeight = 24.sp,
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("deadline_source")
    )
    if (procedure.disagreement.isNotBlank()) {
        Text(
            text = stringResource(R.string.deadline_disagreement_h),
            color = c.accent2,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).semantics { heading() }
        )
        Text(
            text = procedure.disagreement,
            color = c.text,
            fontSize = 16.sp,
            lineHeight = 26.sp,
            modifier = Modifier.fillMaxWidth().testTag("deadline_disagreement")
        )
    }
    if (procedure.id == "cassation") {
        Text(
            text = stringResource(
                R.string.deadline_nisab,
                DeadlineCalculator.NAQD_NISAB_EGP.toArabicDigits(),
                DeadlineCalculator.NAQD_NISAB_SINCE.toArabicDigits()
            ),
            color = c.textSecondary,
            fontSize = 15.sp,
            lineHeight = 24.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("deadline_nisab")
        )
    }
}

/** قائمة العطلات: العدد، والاستيراد الجاهز، والاستيراد من ملف، والمسح. */
/** The holiday list: the count, the ready import, the import from a file, and clearing. */
@Composable
private fun HolidaysSection(state: DeadlineViewModel.UiState, actions: DeadlineActions) {
    val c = LocalMaatColors.current
    MaatSectionTitle(stringResource(R.string.deadline_holidays_h))
    Text(
        text = stringResource(R.string.deadline_holidays_count, state.holidaysCount.toArabicDigits()),
        color = c.text,
        fontSize = 16.sp,
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp).testTag("deadline_holidays_count")
    )
    if (state.imported > 0 || state.skipped > 0) {
        Text(
            text = stringResource(
                R.string.deadline_holidays_imported,
                state.imported.toArabicDigits(),
                state.skipped.toArabicDigits()
            ),
            color = c.textSecondary,
            fontSize = 15.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp).testTag("deadline_holidays_imported")
        )
    }
    LawyerAction(
        text = stringResource(R.string.deadline_holidays_bundled),
        primary = false,
        onClick = { actions.onImportBundledHolidays() },
        tag = "deadline_holidays_bundled"
    )
    LawyerAction(
        text = stringResource(R.string.deadline_holidays_import),
        primary = false,
        onClick = { actions.onImportHolidays() },
        tag = "deadline_holidays_import"
    )
    if (state.holidaysCount > 0) {
        LawyerAction(
            text = stringResource(R.string.deadline_holidays_clear),
            primary = false,
            onClick = { actions.onClearHolidays() },
            tag = "deadline_holidays_clear"
        )
    }
}

/** قواعد الحساب بنصوصها، واللي لسه غير متحقق وبره الحاسبة. / The counting rules with their texts, and what is unverified. */
@Composable
private fun NotesSection(rules: List<String>, unverified: List<String>) {
    val c = LocalMaatColors.current
    if (rules.isNotEmpty()) {
        MaatSectionTitle(stringResource(R.string.deadline_rules_h))
        for (rule in rules) {
            Text(
                text = rule,
                color = c.textSecondary,
                fontSize = 15.sp,
                lineHeight = 24.sp,
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
            )
        }
    }
    if (unverified.isNotEmpty()) {
        MaatSectionTitle(stringResource(R.string.deadline_unverified_h))
        for (item in unverified) {
            Text(
                text = item,
                color = c.textSecondary,
                fontSize = 15.sp,
                lineHeight = 24.sp,
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
            )
        }
    }
}

/** جملة كل سبب مراجعة، وكل سبب ليه جملته. / The line for each review reason, each with its own sentence. */
@Composable
private fun reviewLine(reason: ReviewReason): String = when (reason) {
    ReviewReason.PROCEDURE_FLAGGED -> stringResource(R.string.deadline_review_flagged)
    ReviewReason.DISAGREEMENT -> stringResource(R.string.deadline_review_disagreement)
    ReviewReason.WEEKEND_CHECK -> stringResource(R.string.deadline_review_weekend)
    ReviewReason.NO_HOLIDAY_LIST -> stringResource(R.string.deadline_review_no_list)
}
