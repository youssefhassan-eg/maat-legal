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
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role

/**
 * شاشة الواجبات: سطر الحالة، وأزرار المعلم فوق (واجب جديد / تحديث)، وبعدهم كارت لكل واجب.
 * الكارت بيقول الواجب في سطر واحد، وتحت السطر أزراره: تفاصيل وحذف للمعلم، وفتح وتسجيل إنجاز
 * للطالب. الشاشة واحدة للحالتين، والفرق في الأزرار اللي بتتبعت لها.
 *
 * The assignments screen: the status line, the teacher's buttons on top (new assignment, refresh),
 * then one card per assignment. The card says the assignment in one line and carries its own
 * buttons: details and delete for a teacher, open and mark-done for a student. One screen serves
 * both, and the buttons it is given are the difference.
 */
@Composable
fun AssignmentsScreen(
    status: String,
    topActions: List<AssignAction>,
    cards: List<AssignCard>,
    emptyLine: String?
) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
    ) {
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
        topActions.forEach { action ->
            ActionTile(action, primary = true)
        }
        if (emptyLine != null) {
            Text(
                text = emptyLine,
                color = c.textSecondary,
                fontSize = 16.sp,
                lineHeight = 26.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .semantics { contentDescription = emptyLine }
            )
        }
        cards.forEach { card ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.card)
                    .border(BorderStroke(1.dp, c.stroke), RoundedCornerShape(18.dp))
                    .padding(14.dp)
            ) {
                Text(
                    text = card.line,
                    color = c.text,
                    fontSize = 16.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = card.line }
                )
                // أزرار الكارت كلها هادية: البروز في أزرار الشاشة اللي فوق بس.
                // The card's buttons stay quiet: the bright ones are the screen's own actions above.
                card.actions.forEach { action ->
                    ActionTile(action, primary = false)
                }
            }
        }
    }
}

/** واجب واحد كما تعرضه الشاشة: السطر اللي بيتقرا، والأزرار اللي تحته. */
/** One assignment as the screen shows it: the line that is read, and the buttons under it. */data class AssignCard(val line: String, val actions: List<AssignAction>)

/** زرار في الشاشة: النص اللي بيتقرا، والوصف اللي بيتقال، واللي بيعمله. */
/** A button on the screen: the words it shows, the words it speaks, and what it does. */class AssignAction(
    val label: String,
    val description: String,
    val onClick: () -> Unit
)

@Composable
private fun ActionTile(action: AssignAction, primary: Boolean) {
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
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
