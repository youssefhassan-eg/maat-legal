package com.maat.legal.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * شاشة المعلم: سطر الحالة وزرار التحديث، وتحته إما لستة تسليمات (كل واحدة كارت بيتفتح) أو
 * تسليم واحد مفتوح: درجته وسؤال بسؤال، ومقاله، وخانة ملاحظة وخانة درجة، وزرار حفظ.
 * «رجوع للقائمة» بيرجّع للستة، وسهم الشريط العلوي هو اللي بيخرج من الشاشة.
 *
 * The teacher's screen: the status line and the refresh button, then either the list of
 * submissions (each one a card that opens) or one submission open: its score question by question,
 * its essay, a note field, a grade field and the save button. "Back to the list" returns to the
 * list; the top bar's arrow is what leaves the screen.
 */
@Composable
fun TeacherScreen(
    heading: String,
    status: String,
    refreshLabel: String,
    onRefresh: () -> Unit,
    rows: List<TeacherRow>?,
    detail: TeacherDetail?
) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
    ) {
        MaatScreenHeading(heading)
        Text(
            text = status,
            color = c.textSecondary,
            fontSize = 15.sp,
            lineHeight = 24.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
        )
        Action(refreshLabel, refreshLabel, primary = false, onClick = onRefresh)
        if (rows != null) {
            rows.forEach { row ->
                Action(row.line, row.line, primary = false, onClick = row.onOpen)
            }
        }
        if (detail != null) {
            Heading(detail.examLine)
            detail.answerLines.forEach { line ->
                Text(
                    text = line,
                    color = c.text,
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .semantics { contentDescription = line }
                )
            }
            Heading(detail.essayHeading)
            Text(
                text = detail.essayText,
                color = c.text,
                fontSize = 16.sp,
                lineHeight = 26.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.card)
                    .padding(12.dp)
                    .semantics { contentDescription = detail.essayText }
            )
            Heading(detail.gradeHeading)
            Field(detail.noteLabel, detail.note, multiline = true, onValue = detail.onNote)
            Field(detail.gradeLabel, detail.grade, multiline = false, onValue =detail.onGrade)
            Text(
                text = detail.saveStatus,
                color = c.textSecondary,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
            Action(detail.saveLabel, detail.saveLabel, primary = true, onClick =detail.onSave)
            Action(detail.backLabel, detail.backLabel, primary = false, onClick =detail.onBack)
        }
    }
}

/** تسليم واحد في اللستة: السطر اللي بيتقرا، واللي بيحصل لما يتفتح. */
/** One submission in the list: the line that is read, and what opening it does. */
class TeacherRow(val line: String, val onOpen: () -> Unit)

/** تسليم مفتوح: درجته ومقاله وخانتي الملاحظة والدرجة. */
/** One open submission: its score, its essay, and the note and grade fields. */
class TeacherDetail(
    val examLine: String,
    val answerLines: List<String>,
    val essayHeading: String,
    val essayText: String,
    val gradeHeading: String,
    val noteLabel: String,
    val note: String,
    val gradeLabel: String,
    val grade: String,
    val saveStatus: String,
    val saveLabel: String,
    val backLabel: String,
    val onNote: (String) -> Unit,
    val onGrade: (String) -> Unit,
    val onSave: () -> Unit,
    val onBack: () -> Unit
)

@Composable
private fun Heading(text: String) {
    val c = LocalMaatColors.current
    Text(
        text = text,
        color = c.accent2,
        fontSize = 19.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 28.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 4.dp)
            .semantics { heading() }
    )
}

@Composable
private fun Field(label: String, value: String, multiline: Boolean, onValue: (String) -> Unit) {
    val c = LocalMaatColors.current
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(
            text = label,
            color = c.textSecondary,
            fontSize = 14.sp,
            modifier = Modifier.clearAndSetSemantics { }
        )
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(c.card)
                .border(BorderStroke(1.dp, c.stroke), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValue,
                singleLine = !multiline,
                minLines = if (multiline) 4 else 1,
                textStyle = TextStyle(color = c.text, fontSize = 17.sp, lineHeight = 26.sp),
                cursorBrush = SolidColor(c.accent2),
                keyboardOptions = KeyboardOptions(keyboardType = if (multiline) KeyboardType.Text else KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = label }
            )
        }
    }
}

@Composable
private fun Action(label: String, description: String, primary: Boolean, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (primary) c.accent2 else c.card)
            .border(BorderStroke(1.dp, if (primary) c.accent2 else c.stroke), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = description }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (primary) c.onAccent2 else c.text,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
