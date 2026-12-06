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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * ملف الطالب زي ما المعلم بيقراه: سطور في الأول تقول مين الطالب وإيه الملف ده، ثم سطر الحالة،
 * وبعده الأرقام كلها جُ مل كاملة، وآخر حاجة سطر لكل درس. مفيش زرار هنا غير سهم الشريط العلوي.
 *
 * The student's file as the teacher reads it: the lines that say who the student is and what this
 * file is, then the status line, then every number as a full sentence, and one line per lesson at
 * the end. The top bar's arrow is the only way out.
 */
@Composable
fun StudentFileScreen(
    header: List<String>,
    status: String,
    lines: List<ReportLine>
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
/** One line of the student's file: its words, and whether it is a section title. */
data class ReportLine(val text: String, val isHeading: Boolean = false)
