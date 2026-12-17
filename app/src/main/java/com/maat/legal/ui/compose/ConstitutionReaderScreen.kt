package com.maat.legal.ui.compose

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R

/**
 * كل اللي قارئ الدستور بيعرضه: النص اللي اتقسم لوحدات، وسطر البحث، وعدّ النتايج، ومصدر النص.
 * Everything the constitution reader shows: the text split into units, the search line, the result
 * count, and the text's source.
 */
class ConstitutionReaderUiState(
    val noticeTitle: String,
    val notice: String,
    val searchHint: String,
    val arabicHint: String,
    val emptyLine: String,
    val sourceLabel: String
) {
    var sourceUrl by mutableStateOf("")
    var amendedLine by mutableStateOf("")
    var query by mutableStateOf("")
    var countLine by mutableStateOf("")
    var arabicQuery by mutableStateOf(false)
    var lines by mutableStateOf<List<String>>(emptyList())
}

interface ConstitutionReaderActions {
    /** النص اللي اتكتب في خانة البحث. / The text typed in the search box. */
    fun onQueryChange(text: String)

    /** فتح المصدر الرسمي في المتصفح. / Opens the official source in the browser. */
    fun onOpenSource()
}

/**
 * قارئ دستور: النص الإنجليزي كامل، وخانة بحث برقم المادة أو بالاسم الإنجليزي، والتنبيه فوق إن البحث
 * بالعربي ما بيلاقيش حاجة. البحث بيصفّي الوحدات، فاللي بيدوّر على «Article 5» بيشوف مادته لوحدها
 * بدل ما يمشي في نص من أول صفحة.
 *
 * A constitution reader: the whole English text, a search box for an article number or an English
 * name, and the notice above it that an Arabic search finds nothing. Search filters the units, so
 * someone after "Article 5" sees that article alone instead of walking a text from page one.
 */
@Composable
fun ConstitutionReaderScreen(state: ConstitutionReaderUiState, actions: ConstitutionReaderActions) {
    val c = LocalMaatColors.current
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ForeignNotice(state.noticeTitle, state.notice)
        // تاريخ آخر تعديل والمصدر قبل البحث: القارئ بيعرف النص ده منين وآخر تعديل له قبل ما يقرا حرف.
        // The amendment date and the source come before the search: the reader knows where the text
        // is from and when it last changed before reading a word of it.
        Text(
            text = state.amendedLine,
            color = c.textSecondary,
            fontSize = 14.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("reader_amended")
        )
        Text(
            text = state.sourceLabel,
            color = c.heading,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 2.dp)
                .testTag("reader_source")
                .clickable { actions.onOpenSource() }
                .semantics(mergeDescendants = true) {
                    contentDescription = state.sourceUrl
                    role = Role.Button
                }
        )
        ConstitutionSearchField(state, actions)
        Text(
            text = if (state.arabicQuery) state.arabicHint else state.countLine,
            color = c.textSecondary,
            fontSize = 14.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 4.dp)
                .testTag("reader_hint")
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (state.lines.isEmpty() && !state.arabicQuery) {
                item {
                    Text(
                        text = state.emptyLine,
                        color = c.textSecondary,
                        fontSize = 16.sp,
                        modifier = Modifier.padding(top = 8.dp).testTag("reader_empty")
                    )
                }
            }
            itemsIndexed(state.lines) { i, line ->
                Text(
                    text = line,
                    color = c.text,
                    fontSize = 16.sp,
                    lineHeight = 25.sp,
                    modifier = Modifier.fillMaxWidth().testTag("reader_line_" + i)
                )
            }
        }
    }
}

/**
 * خانة البحث في القارئ: نفس صندوق بنك الأسئلة (٤٨ ارتفاع على الأقل، حد ذهبي، أيقونة بحث)، ومكانها
 * تحت التنبيه عشان التنبيه يتقري الأول.
 *
 * The reader's search box: the same box as the question bank (at least 48 tall, a gold edge, a search
 * mark), sitting under the notice so the notice is read first.
 */
@Composable
private fun ConstitutionSearchField(state: ConstitutionReaderUiState, actions: ConstitutionReaderActions) {
    val c = LocalMaatColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 48.dp)
            .testTag("reader_search")
            .clip(RoundedCornerShape(30.dp))
            .border(1.3.dp, Color(0x61B08A2E), RoundedCornerShape(30.dp))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = null,
            tint = Color(0xFF8E6E1E),
            modifier = Modifier.size(23.dp)
        )
        BasicTextField(
            value = state.query,
            onValueChange = actions::onQueryChange,
            singleLine = true,
            textStyle = TextStyle(color = c.text, fontSize = 16.sp),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp)
                .semantics { contentDescription = state.searchHint },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (state.query.isBlank()) {
                        Text(
                            state.searchHint,
                            color = c.textSecondary,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    inner()
                }
            }
        )
    }
}
