package com.maat.legal.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** سؤال من الفهرس: صيغته، والمادة اللي بيشير لها، وعنوان قانونها. */
/** A question from the index: its wording, the article it points to, and that law's title. */
data class QbankRow(
    val question: String,
    val lawId: String,
    val number: String,
    val lawTitle: String
)

/**
 * كل اللي شاشة بنك الأسئلة بتعرضه: سطر البحث، والنتايج، وعددها.
 * Everything the question-bank screen shows: the search line, the results, and their count.
 */
class QbankUiState(
    val heading: String,
    val intro: String,
    hint: String,
    countLine: String,
    val emptyLine: String
) {
    var hint by mutableStateOf(hint)
    var query by mutableStateOf("")
    var countLine by mutableStateOf(countLine)
    var rows by mutableStateOf<List<QbankRow>>(emptyList())
}

interface QbankActions {
    fun onQueryChange(text: String)
    fun onOpen(row: QbankRow)
}

/**
 * بنك الأسئلة كواجهة: بحث في صيغ الأسئلة اللي في الفهرس، وكل نتيجة بتوصل للمادة اللي السؤال
 * بيشير لها. مفيش أسئلة جديدة ومفيش اختيارات — دي صيغ موجودة مربوطة بمواد موجودة.
 *
 * The question bank as a screen: search the question wordings held in the index, and every result
 * leads to the article the question points at. No new questions and no multiple choice: these are
 * existing wordings linked to existing articles.
 */
@Composable
fun QbankScreen(state: QbankUiState, actions: QbankActions) {
    val c = LocalMaatColors.current
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text(
            text = state.intro,
            color = c.textSecondary,
            fontSize = 15.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 6.dp)
                .semantics { heading() }
        )
        BasicTextField(
            value = state.query,
            onValueChange = actions::onQueryChange,
            singleLine = true,
            textStyle = TextStyle(color = c.text, fontSize = 18.sp),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .testTag("qbank_search")
                .semantics { contentDescription = state.hint }
        )
        Text(
            text = if (state.query.isBlank()) state.hint else state.countLine,
            color = c.textSecondary,
            fontSize = 14.sp,
            modifier = Modifier.padding(bottom = 6.dp).testTag("qbank_count")
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (state.rows.isEmpty() && state.query.isNotBlank()) {
                item {
                    Text(
                        text = state.emptyLine,
                        color = c.textSecondary,
                        fontSize = 16.sp,
                        modifier = Modifier.padding(top = 8.dp).testTag("qbank_empty")
                    )
                }
            }
            items(state.rows) { row ->
                val spoken = row.question + ". " + row.lawTitle + ". " + state.heading
                MaatCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { actions.onOpen(row) }
                        .semantics {
                            contentDescription = spoken
                            role = Role.Button
                        }
                ) {
                    Text(row.question, color = c.text, fontSize = 17.sp)
                    Text(
                        text = row.lawTitle + " · " + row.number,
                        color = c.heading,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
        }
    }
}
