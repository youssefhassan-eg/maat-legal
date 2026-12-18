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
import com.maat.legal.lawyer.deadlines.CivilDates
import com.maat.legal.lawyer.deadlines.DeadlineResult
import com.maat.legal.lawyer.deadlines.Procedure
import com.maat.legal.lawyer.deadlines.Residence
import com.maat.legal.lawyer.deadlines.ReviewReason
import com.maat.legal.ui.DeadlineViewModel
import com.maat.legal.util.toArabicDigits
import java.util.Calendar

/**
 * اللي الشاشة بتطلبه من صاحبها، مرة واحدة بدل تسع دوال في التوقيع.
 *
 * What the screen asks of its owner, once, instead of nine callbacks in the signature.
 */
interface DeadlineActions {
    fun onSelect(id: String)
    fun onStartChange(text: String)
    fun onDistanceChange(text: String)
    fun onResidenceChange(residence: Residence)
    fun onImportBundledHolidays()
    fun onImportHolidays()
    fun onClearHolidays()
    fun onOpenSource(url: String)
}

/**
 * شاشة حاسبة المواعيد: البند، وتاريخ الصدور أو الإعلان، والمسافة، والنتيجة مع يوم الأسبوع وشرح
 * مسموع، وأسباب المراجعة، وقائمة العطلات المستوردة، وبنود الجدول التانية.
 *
 * The deadline calculator screen: the row, the date of issuance or service, the distance, then the
 * result with its weekday and a spoken explanation, the review reasons, the imported holiday list,
 * and the table's other rows.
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
        val info = state.infoFor
        if (result != null && procedure != null) {
            ResultSection(result, procedure, actions)
        } else if (info != null) {
            InfoSection(info, actions)
        }
        HolidaysSection(state, actions)
        ReferenceSection(state.reference)
    }
}

/** البنود اللي ليها مدة، والمختار بيتقال إنه مختار. / The rows with a period; the chosen one says so. */
@Composable
private fun ProceduresSection(state: DeadlineViewModel.UiState, actions: DeadlineActions) {
    MaatSectionTitle(stringResource(R.string.deadline_procedure_h))
    for (p in state.listed) {
        val selected = p.id == state.selectedId
        val days = p.days
        val text = if (days == null) {
            p.title + "\n" + stringResource(R.string.deadline_info_row)
        } else {
            p.title + "\n" + days.toArabicDigits() + " " + stringResource(R.string.deadline_days)
        }
        val base = if (days == null) {
            stringResource(
                if (selected) R.string.deadline_info_row_selected else R.string.deadline_info_row_plain,
                p.title
            )
        } else {
            stringResource(
                if (selected) R.string.deadline_procedure_row_selected else R.string.deadline_procedure_row,
                p.title,
                days.toArabicDigits()
            )
        }
        val description = if (p.review) base + " " + stringResource(R.string.deadline_review_row) else base
        LawyerRow(
            text = text,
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
    if (state.distanceBad) {
        Text(
            text = stringResource(R.string.deadline_distance_bad),
            color = c.accent2,
            fontSize = 16.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("deadline_distance_bad")
        )
    }
    LawyerToggle(
        text = stringResource(R.string.deadline_abroad),
        checked = state.residence == Residence.ABROAD,
        onToggle = {
            actions.onResidenceChange(
                if (state.residence == Residence.ABROAD) Residence.INSIDE else Residence.ABROAD
            )
        },
        tag = "deadline_abroad"
    )
    LawyerToggle(
        text = stringResource(R.string.deadline_border),
        checked = state.residence == Residence.BORDER,
        onToggle = {
            actions.onResidenceChange(
                if (state.residence == Residence.BORDER) Residence.INSIDE else Residence.BORDER
            )
        },
        tag = "deadline_border"
    )
}

/**
 * النتيجة: آخر يوم، ويوم الأسبوع، وتحتها شرح مسموع مرة واحدة (المدة، ومن إمتى بتبدأ، والقاعدة
 * والمادة، وهل امتدت)، وتنبيه المراجعة بيتعلن فورًا زي role=alert.
 *
 * The result: the last day, its weekday, then a spoken explanation read as one block (the period,
 * what starts it, the rule and the article, and whether it moved), and the review warning announced
 * at once, like role=alert.
 */
@Composable
private fun ResultSection(result: DeadlineResult, procedure: Procedure, actions: DeadlineActions) {
    val c = LocalMaatColors.current
    MaatSectionTitle(stringResource(R.string.deadline_result_h))
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("deadline_result")
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
    ) {
        Text(
            text = stringResource(R.string.deadline_last_day, CivilDates.iso(result.lastDay).toArabicDigits()),
            color = c.accent2,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 30.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
        )
        Text(
            text = stringResource(R.string.deadline_weekday, weekdayName(result.lastDay)),
            color = c.text,
            fontSize = 18.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("deadline_weekday")
        )
        ExplanationLines(result, procedure)
    }
    if (result.review.isNotEmpty()) ReviewAlert(result.review)
    ArticleBlock(procedure, actions)
}

/**
 * بند معلوماتي: نصه ومادته وحالته، ومن غير تاريخ، لأن الحاسبة مابتألفش تاريخ من بند مش ميعاد.
 *
 * An informational row: its text, article and status, and no date, because the calculator does not
 * invent a date from a row that is not a deadline.
 */
@Composable
private fun InfoSection(procedure: Procedure, actions: DeadlineActions) {
    val c = LocalMaatColors.current
    MaatSectionTitle(stringResource(R.string.deadline_info_h))
    Text(
        text = stringResource(R.string.deadline_info_note),
        color = c.text,
        fontSize = 16.sp,
        lineHeight = 26.sp,
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("deadline_info_note")
    )
    ArticleBlock(procedure, actions)
}

/** الشرح المسموع تحت النتيجة. / The spoken explanation under the result. */
@Composable
private fun ExplanationLines(result: DeadlineResult, procedure: Procedure) {
    val c = LocalMaatColors.current
    val lines = ArrayList<String>()
    lines += stringResource(R.string.deadline_duration_line, (procedure.days ?: 0).toArabicDigits())
    lines += stringResource(R.string.deadline_start_line, procedure.start)
    lines += stringResource(R.string.deadline_rule_line, procedure.rule)
    lines += stringResource(R.string.deadline_article_line, procedure.article.toArabicDigits(), procedure.year.toArabicDigits())
    if (result.distanceDays > 0) {
        lines += stringResource(R.string.deadline_distance_days, result.distanceDays.toArabicDigits())
    }
    lines += if (result.extended) {
        stringResource(
            R.string.deadline_extension_line,
            CivilDates.iso(result.periodEnd).toArabicDigits(),
            CivilDates.iso(result.lastDay).toArabicDigits()
        )
    } else {
        stringResource(R.string.deadline_no_extension_line)
    }
    for (line in lines) {
        Text(
            text = line,
            color = c.text,
            fontSize = 16.sp,
            lineHeight = 26.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
        )
    }
}

/** تنبيه المراجعة: بيتعلن فورًا، وكل سبب ليه جملته. / The review warning: announced at once, one line per reason. */
@Composable
private fun ReviewAlert(review: List<ReviewReason>) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .testTag("deadline_review_alert")
            .semantics { liveRegion = LiveRegionMode.Assertive }
    ) {
        Text(
            text = stringResource(R.string.deadline_review_h),
            color = c.accent2,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp).semantics { heading() }
        )
        for (reason in review) {
            Text(
                text = reviewLine(reason),
                color = c.text,
                fontSize = 16.sp,
                lineHeight = 26.sp,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
            )
        }
    }
}

/** نص المادة ومصدرها. / The article's text and its source. */
@Composable
private fun ArticleBlock(procedure: Procedure, actions: DeadlineActions) {
    val c = LocalMaatColors.current
    MaatSectionTitle(stringResource(R.string.deadline_article_h, procedure.article.toArabicDigits()))
    Text(
        text = procedure.rule,
        color = c.text,
        fontSize = 16.sp,
        lineHeight = 28.sp,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("deadline_article")
    )
    Text(
        text = stringResource(R.string.deadline_source_line, procedure.sourceShort.toArabicDigits()),
        color = c.textSecondary,
        fontSize = 15.sp,
        lineHeight = 24.sp,
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("deadline_source")
    )
    if (procedure.sourceUrl.isNotBlank()) {
        LawyerAction(
            text = stringResource(R.string.source_view),
            primary = false,
            onClick = { actions.onOpenSource(procedure.sourceUrl) },
            tag = "deadline_source_open"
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

/** بنود الجدول التانية: ميعاد المسافة والقواعد، بنصها ومادتها وحالتها. */
/** The table's other rows: the distance periods and the rules, with their text, article and status. */
@Composable
private fun ReferenceSection(reference: List<Procedure>) {
    val c = LocalMaatColors.current
    if (reference.isEmpty()) return
    MaatSectionTitle(stringResource(R.string.deadline_reference_h))
    for (p in reference) {
        Text(
            text = p.title + "\n" + p.rule,
            color = c.text,
            fontSize = 16.sp,
            lineHeight = 26.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)
        )
        val tail = stringResource(R.string.deadline_article_line, p.article.toArabicDigits(), p.year.toArabicDigits()) +
            " · " + p.sourceShort.toArabicDigits() +
            if (p.review) " · " + stringResource(R.string.deadline_review_row) else ""
        Text(
            text = tail,
            color = c.textSecondary,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
        )
    }
}

/** اسم يوم الأسبوع بالعربي، من رقم اليوم في [Calendar]. / The weekday's Arabic name, from [Calendar]'s number. */
@Composable
private fun weekdayName(epochDay: Long): String {
    val res = when (CivilDates.dayOfWeek(epochDay)) {
        Calendar.SUNDAY -> R.string.weekday_sun
        Calendar.MONDAY -> R.string.weekday_mon
        Calendar.TUESDAY -> R.string.weekday_tue
        Calendar.WEDNESDAY -> R.string.weekday_wed
        Calendar.THURSDAY -> R.string.weekday_thu
        Calendar.FRIDAY -> R.string.weekday_fri
        else -> R.string.weekday_sat
    }
    return stringResource(res)
}

/** جملة كل سبب مراجعة، وكل سبب ليه جملته. / The line for each review reason, each with its own sentence. */
@Composable
private fun reviewLine(reason: ReviewReason): String = when (reason) {
    ReviewReason.PROCEDURE_FLAGGED -> stringResource(R.string.deadline_review_flagged)
    ReviewReason.WEEKEND_CHECK -> stringResource(R.string.deadline_review_weekend)
    ReviewReason.NO_HOLIDAY_LIST -> stringResource(R.string.deadline_review_no_list)
}
