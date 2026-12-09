package com.maat.legal.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * ملف الطالب زي ما المعلم بيقراه: سطور في الأول تقول مين الطالب وإيه الملف ده، ثم سطر الحالة،
 * وبعده زرار المحادثة لو الطالب معروف، وبعده الأرقام كلها جُ مل كاملة، وآخر حاجة سطر لكل درس.
 * سهم الشريط العلوي هو زرار الرجوع الوحيد.
 *
 * The student's file as the teacher reads it: lines first saying who the student is and what this file
 * is, then the state line, then the conversation button when the student is known, then every number
 * in full sentences, and last a line per lesson. The bar's arrow is the one back control.
 */
@Composable
fun StudentFileScreen(
    header: List<String>,
    status: String,
    lines: List<ReportLine>,
    messageLabel: String = "",
    messageHint: String = "",
    onMessage: (() -> Unit)? = null
) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
    ) {
        header.forEachIndexed { i, line ->
            Text(
                text = line,
                color = if (i == 0) c.text else c.textSecondary,
                fontSize = if (i == 0) 20.sp else 16.sp,
                lineHeight = 26.sp,
                fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .then(if (i == 0) Modifier.semantics { heading() } else Modifier)
                    .semantics { contentDescription = line }
            )
        }
        Text(
            text = status,
            color = c.textSecondary,
            fontSize = 15.sp,
            lineHeight = 24.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
        )
        // زرار المحادثة فوق الأرقام: اللي عايز يكتب للطالب بيلاقيه بدري، مش بعد قايمة طويلة.
        // The conversation button sits above the numbers: someone who wants to write to the student
        // finds it early, not after a long list.
        if (onMessage != null && messageLabel.isNotBlank()) {
            val cc = c
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(cc.accent2)
                    .clickable(role = Role.Button, onClick = onMessage)
                    .semantics {
                        // الوصف بيقول الزرار بيعمل إيه وبيروح لمين، والقارئ الصوتي بيقراه بدل الكلمتين
                        // اللي مكتوبين، فيبقى كامل لوحده.
                        // The description says what the button does and who it reaches, and the screen
                        // reader reads it instead of the written words, so it stands on its own.
                        contentDescription = if (messageHint.isBlank()) messageLabel else messageHint
                    }
                    .testTag("student_file_message")
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = messageLabel,
                    color = cc.onAccent2,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        lines.forEach { line ->
            Text(
                text = line.text,
                color = if (line.isHeading) c.accent2 else c.text,
                fontSize = if (line.isHeading) 18.sp else 16.sp,
                lineHeight = 26.sp,
                fontWeight = if (line.isHeading) FontWeight.Medium else FontWeight.Normal,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .then(if (line.isHeading) Modifier.semantics { heading() } else Modifier)
                    .semantics { contentDescription = line.text }
            )
        }
    }
}

/** سطر في ملف الطالب: النص، وهل هو عنوان قسم. */
data class ReportLine(val text: String, val isHeading: Boolean = false)
