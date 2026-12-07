package com.maat.legal.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.lessons.WtdCase
import com.maat.legal.util.toArabicDigitsOf

/**
 * «أعمل إيه؟» in Compose: the case list (question as the card label), or one case read in its
 * fixed order — question, confirmation line, steps as a spoken ordered list, documents,
 * authority, fees, duration, warnings, legal basis, sources. Same words, same order.
 */
/**
 * «أعمل إيه؟» زي الملف: العنوان في الشريط العلوي، وتحته سطر صغير رمادي ذهبي، وبعدها الأسئلة
 * مجمّعة تحت عناوين فئات ذهبية صغيرة، كل سؤال سطر واحد بخط عادي، بينه وبين اللي بعده خط فاصل
 * رفيع، وسهم صغير في الشمال. الضغط على السؤال بيفتح الحالة.
 *
 * The case list as the design file has it: the title in the top bar, a small grey-gold line under
 * it, then the questions grouped under small gold category titles, each question one plain line
 * with a hairline under it and a small arrow on the left. Tapping a question opens the case.
 */
@Composable
fun WtdListScreen(disclaimer: String, cases: List<WtdCase>, onCase: (WtdCase) -> Unit) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        // السطر اللي في الملف، بلون رمادي ذهبي صغير تحت العنوان.
        // The file's line, in the small grey-gold under the title.
        Text(
            text = stringResource(R.string.wtd_note),
            color = c.textSecondary,
            fontSize = 14.sp,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        var lastUnit: String? = null
        cases.forEach { case ->
            if (case.unit != lastUnit && case.unit.isNotBlank()) {
                lastUnit = case.unit
                MaatSectionTitle(case.unit, Modifier.semantics { heading() })
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onCase(case) }
                    .padding(vertical = 13.dp)
                    .semantics(mergeDescendants = true) { contentDescription = case.question },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = case.question,
                    color = c.text,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    painter =painterResource(com.maat.legal.util.Rtl.chevron(LocalContext.current)),
                    contentDescription = null,
                    tint = c.accent2,
                    modifier = Modifier.size(18.dp)
                )
            }
            MaatDivider()
        }
    }
}

@Composable
fun WtdCaseScreen(c: WtdCase, disclaimer: String = "") {
    // كل نص في الشاشة بياخد لونه من السمة: فاتح في الكحلي، والعناوين ذهبية. من غير كده النص
    // بيطلع أسود على الكحلي.
    // Every text on the screen takes its colour from the theme: light in navy, headings gold.
    // Without that the text comes out black on navy.
    val ink = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Text(
            text = c.question,
            color = ink.heading,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading(); contentDescription = c.question }
        )
        if (c.needsConfirmation) {
            val note = stringResource(R.string.wtd_status_prefix) +
                if (c.needsConfirmationNote.isNotEmpty()) " " + c.needsConfirmationNote else ""
            Text(note, style = MaterialTheme.typography.bodyLarge, color = ink.text, modifier =Modifier.padding(top = 8.dp))
        }
        if (c.steps.isNotEmpty()) {
            WtdHeading(stringResource(R.string.wtd_steps))
            c.steps.forEachIndexed { i, s ->
                Text(
                    stringResource(R.string.wtd_step_n, toArabicDigitsOf(i + 1), toArabicDigitsOf(c.steps.size), s),
                    style = MaterialTheme.typography.bodyLarge,
                    color = ink.text,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
        WtdSection(stringResource(R.string.wtd_documents), c.documents)
        WtdSection(stringResource(R.string.wtd_authority), listOf(c.authority))
        WtdSection(stringResource(R.string.wtd_fees), listOf(c.fees))
        WtdSection(stringResource(R.string.wtd_duration), listOf(c.duration))
        WtdSection(stringResource(R.string.wtd_warnings), c.warnings)
        WtdSection(stringResource(R.string.wtd_legal_basis), c.legalBasis)
        WtdSection(stringResource(R.string.wtd_sources), c.sources)
        // تنبيه الدليل في آخر الحالة، صغير ورمادي، زي ما كان في أول القائمة قبل التصميم.
        // The guide's disclaimer at the end of the case, small and grey, as it was at the top of
        // the list before the design.
        if (disclaimer.isNotEmpty()) {
            Text(
                text = disclaimer,
                color = LocalMaatColors.current.textSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 18.dp)
            )
        }
    }
}

@Composable
fun WtdErrorScreen(message: String) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Text(message, style = MaterialTheme.typography.bodyLarge, color = LocalMaatColors.current.text)
    }
}

@Composable
private fun WtdHeading(text: String) {
    Text(
        text = text,
        color = LocalMaatColors.current.heading,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .padding(top = 16.dp)
            .semantics { heading(); contentDescription = text }
    )
}

@Composable
private fun WtdSection(title: String, items: List<String>) {
    val shown = items.filter { it.isNotEmpty() }
    if (shown.isEmpty()) return
    WtdHeading(title)
    shown.forEach {
        Text(
            it,
            style = MaterialTheme.typography.bodyLarge,
            color = LocalMaatColors.current.text,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}
