package com.maat.legal.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * إشعار واحد في صندوق الطالب: درس، ودرجته، وملاحظة المعلم، ووقته.
 * One notice in the student's box: a lesson, its grade, the teacher's note, and when.
 */
data class NoticeRowUi(
    val id: String,
    val title: String,
    val gradeLine: String?,
    val noteLine: String?,
    val whenLine: String
)

/**
 * كل اللي صندوق الإشعارات بيحتاجه جاهز كنصوص. الإشعارات دي غير الرسائل: هنا الدرجات والملاحظات،
 * وهناك الكلام اللي بيتكتب والرد عليه.
 *
 * Everything the notifications page needs, ready as text. These are not messages: grades and notes
 * live here, the back-and-forth conversation lives on the messages screen.
 */
class NotificationsUiState(
    val heading: String,
    val emptyLine: String
) {
    /** الإشعارات، الأحدث الأول. / The notices, newest first. */
    var rows by mutableStateOf<List<NoticeRowUi>>(emptyList())
}

@Composable
fun NotificationsScreen(state: NotificationsUiState) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        if (state.rows.isEmpty()) {
            Text(
                text = state.emptyLine,
                color = c.textSecondary,
                fontSize = 17.sp,
                lineHeight = 26.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics { contentDescription = state.emptyLine }
                    .testTag("notice_empty")
            )
            return@Column
        }
        state.rows.forEachIndexed { i, row ->
            val spoken = buildString {
                append(row.title).append(". ")
                row.gradeLine?.let { append(it).append(". ") }
                row.noteLine?.let { append(it).append(". ") }
                append(row.whenLine)
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.card)
                    .border(BorderStroke(1.dp, c.card), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .semantics { contentDescription = spoken }
                    .testTag("notice_row_$i")
            ) {
                Text(text = row.title, color = c.text, fontSize = 17.sp, fontWeight =FontWeight.Medium)
                row.gradeLine?.let {
                    Text(text = it, color = c.accent2, fontSize = 15.sp, modifier =Modifier.testTag("notice_grade_$i"))
                }
                row.noteLine?.let {
                    Text(text = it, color = c.text, fontSize = 16.sp, lineHeight = 25.sp, modifier = Modifier.testTag("notice_note_$i"))
                }
                Text(text = row.whenLine, color = c.textSecondary, fontSize = 13.sp)
            }
        }
    }
}
