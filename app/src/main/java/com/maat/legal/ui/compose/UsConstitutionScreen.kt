package com.maat.legal.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.util.toArabicDigits
import java.util.Locale

/** حالة صف دستور في القايمة. / One constitution row's state in the list. */
enum class ConstitutionRowStatus {
    /** مضمّن في التطبيق (الفيدرالي). / Bundled in the app (the federal text). */
    BUNDLED,

    /** مش على الجهاز، وضغطة واحدة بتنزّله. / Not on the device; one tap downloads it. */
    NOT_DOWNLOADED,

    /** بيتنزّل دلوقتي، والنسبة بتتقال. / Downloading now, with its percentage. */
    DOWNLOADING,

    /** على الجهاز وبيتقرا من غير نت. / On the device and read with no network. */
    READY,

    /** التنزيل ما كملش، والضغطة بتحاول تاني. / The download did not finish; a tap tries again. */
    FAILED
}

/**
 * صف دستور واحد: اسمه، وتاريخ آخر تعديله كما في المصدر الرسمي، وحالته على الجهاز.
 * [amended] فاضي معناه إن المصدر مايذكرش تاريخ، والشاشة بتقول «غير مذكور في المصدر الرسمي».
 *
 * One constitution row: its name, its last-amendment date as the official source states it, and its
 * state on the device. An empty [amended] means the source names no date, and the screen says "not
 * stated in the official source".
 */
data class ConstitutionRow(
    val code: String,
    val title: String,
    val amended: String,
    val bytes: Long,
    val status: ConstitutionRowStatus,
    val percent: Int = 0
)

/**
 * كل اللي شاشة الدولة بتعرضه: التنبيه، والدستور الفيدرالي، ودساتير الولايات.
 * Everything the country screen shows: the notice, the federal Constitution, and the state constitutions.
 */
class UsConstitutionUiState(
    val intro: String,
    val noticeTitle: String,
    val notice: String,
    val federalTitle: String,
    val statesTitle: String
) {
    var rows by mutableStateOf<List<ConstitutionRow>>(emptyList())
}

interface UsConstitutionActions {
    /** ضغطة على صف: تنزيل، أو فتح، أو محاولة تانية. / A tap on a row: download, open, or try again. */
    fun onRow(row: ConstitutionRow)
}

/**
 * شاشة الدولة: الدستور الفيدرالي مضمّن فوق، وتحته دساتير الخمسين ولاية، كل واحدة بتاريخ آخر تعديلها
 * وحالتها على الجهاز. اللي مش متحمّل بيقول إنه محتاج تحميل، واللي متحمّل بيقول إنه بيشتغل من غير نت.
 *
 * The country screen: the bundled federal Constitution on top, the fifty state constitutions under
 * it, each with its last-amendment date and its state on the device. One that is not downloaded says
 * it needs a download; one that is says it works with no network.
 */
@Composable
fun UsConstitutionScreen(state: UsConstitutionUiState, actions: UsConstitutionActions) {
    val c = LocalMaatColors.current
    val federal = state.rows.filter { it.status == ConstitutionRowStatus.BUNDLED }
    val states = state.rows.filter { it.status != ConstitutionRowStatus.BUNDLED }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                text = state.intro,
                color = c.textSecondary,
                fontSize = 15.sp,
                modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)
            )
        }
        item { ForeignNotice(state.noticeTitle, state.notice) }
        item { MaatSectionTitle(state.federalTitle) }
        items(federal) { row -> ConstitutionRowCard(row, actions) }
        item { MaatSectionTitle(state.statesTitle) }
        items(states) { row -> ConstitutionRowCard(row, actions) }
    }
}

/**
 * كارت دستور واحد. الضغطة على الكارت كله، واللي بيتقال في وقفة واحدة هو الاسم، وتاريخ آخر تعديل،
 * وحالته، واللي هيحصل لو اتضغط — من غير ما قارئ الشاشة يقف على كلمة «تحميل» لوحدها.
 *
 * One constitution card. The whole card is the press, and one stop says the name, the last-amendment
 * date, the state on the device, and what a tap does — without the reader stopping on a bare "download".
 */
@Composable
internal fun ConstitutionRowCard(row: ConstitutionRow, actions: UsConstitutionActions) {
    val c = LocalMaatColors.current
    val amendedLine = stringResource(
        R.string.foreign_amended_line,
        if (row.amended.isBlank()) stringResource(R.string.foreign_amended_unknown) else row.amended
    )
    val action = when (row.status) {
        ConstitutionRowStatus.NOT_DOWNLOADED -> stringResource(R.string.foreign_download)
        ConstitutionRowStatus.DOWNLOADING -> stringResource(R.string.foreign_downloading, row.percent.toArabicDigits())
        ConstitutionRowStatus.FAILED -> stringResource(R.string.foreign_retry)
        else -> stringResource(R.string.foreign_open)
    }
    val statusLine = when (row.status) {
        ConstitutionRowStatus.BUNDLED -> stringResource(R.string.foreign_bundled_line)
        ConstitutionRowStatus.READY -> stringResource(R.string.foreign_saved_line)
        ConstitutionRowStatus.FAILED -> stringResource(R.string.foreign_failed_line)
        ConstitutionRowStatus.DOWNLOADING, ConstitutionRowStatus.NOT_DOWNLOADED -> sizeLine(row.bytes)
    }
    val spoken = listOf(row.title, amendedLine, statusLine, action)
        .filter { it.isNotBlank() }
        .joinToString(". ")
    MaatCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("foreign_row_" + row.code)
            .clickable { actions.onRow(row) }
            .semantics {
                contentDescription = spoken
                role = Role.Button
            }
    ) {
        Text(row.title, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(
            text = amendedLine,
            color = c.textSecondary,
            fontSize = 14.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
        if (statusLine.isNotBlank()) {
            Text(
                text = statusLine,
                color = c.textSecondary,
                fontSize = 14.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        Text(
            text = action,
            color = c.heading,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

/**
 * حجم نص بالكيلوبايت أو بالميجا، عشان اللي بيدوس «تحميل» يعرف هو بينزّل إيه قبل ما يبدأ.
 * A text's size in kilobytes or megabytes, so whoever taps "download" knows what is coming first.
 */
@Composable
internal fun sizeLine(bytes: Long): String {
    if (bytes <= 0) return ""
    return if (bytes >= 1024L * 1024L) {
        val mb = String.format(Locale.US, "%.1f", bytes / (1024.0 * 1024.0)).toArabicDigits()
        stringResource(R.string.foreign_size_mb, mb)
    } else {
        stringResource(R.string.foreign_size_kb, (bytes / 1024L).toString().toArabicDigits())
    }
}
