package com.maat.legal.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role

/**
 * لوحة الإدارة: سطر الحالة، وزرار التحديث، ثم قسمين — طلبات المعلمين وحسابات الطلاب. كل سطر
 * بيتقرا مرة واحدة، وأزراره تحته: موافقة أو رفض، وفتح ملف الطالب أو إيقافه أو حذفه.
 *
 * The admin dashboard: the status line, the refresh button, then two sections, the teacher requests
 * and the student accounts. Each line is read once and carries its own buttons under it:approve or
 * reject, and open the student's file, suspend or delete.
 */
@Composable
fun AdminScreen(
    note: String?,
    status: String,
    topActions: List<AssignAction>,
    sections: List<AdminSection>
) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
    ) {
        if (note != null) {
            Text(
                text = note,
                color = c.textSecondary,
                fontSize = 15.sp,
                lineHeight = 24.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .semantics { contentDescription = note }
            )
        }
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
        topActions.forEach { AdminTile(it, primary = true) }
        sections.forEach { section ->
            Text(
                text = section.title,
                color = c.accent2,
                fontSize = 19.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 28.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 4.dp)
                    .semantics { heading() }
            )
            section.lines.forEach { line ->
                Text(
                    text = line,
                    color = c.text,
                    fontSize = 16.sp,
                    lineHeight = 26.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .semantics { contentDescription = line }
                )
            }
            section.cards.forEach { card ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(c.card)
                        .border(BorderStroke(1.dp, c.stroke), RoundedCornerShape(18.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = card.line,
                        color = c.text,
                        fontSize = 16.sp,
                        lineHeight = 26.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = card.line }
                    )
                    // الأزرار جنب بعضها لما يكونوا قصيرين، وتحت بعض لما يكونوا كتير.
                    // Buttons share a row when there are two, and stack when there are more.
                    if (card.actions.size <= 2) {
                        Row(Modifier.fillMaxWidth()) {
                            card.actions.forEach { action ->
                                Box(Modifier.weight(1f)) { AdminTile(action, primary = false) }
                            }
                        }
                    } else {
                        card.actions.forEach { action -> AdminTile(action, primary = false) }
                    }
                }
            }
        }
    }
}

/** قسم في لوحة الإدارة: عنوانه، سطوره، وكروت الأزرار. */
/** One section of the admin dashboard: its title, its lines, and the cards that carry buttons. */
data class AdminSection(
    val title: String,
    val lines: List<String>,
    val cards: List<AssignCard>
)

@Composable
private fun AdminTile(action: AssignAction, primary: Boolean) {
    val c = LocalMaatColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (primary) c.accent2 else c.card)
            .border(BorderStroke(1.dp, if (primary) c.accent2 else c.stroke), RoundedCornerShape(16.dp))
            .clickable(role = Role.Button) { action.onClick() }
            .semantics { contentDescription = action.description }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = action.label,
            color = if (primary) c.onAccent2 else c.text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
