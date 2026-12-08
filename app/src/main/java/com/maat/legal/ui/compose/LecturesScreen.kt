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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.maat.legal.R
import androidx.compose.ui.unit.sp

/**
 * شاشة التسجيلات: حالة التحميل في سطر بيتقال لوحده لما بيتغير، وكل تسجيل في كارت بيقول اسمه
 * ومدته وحجمه في مرة واحدة، وتحته زرار واحد (تشغيل أو تنزيل أو متابعة)، وزرار الحذف للمعلم بس.
 *
 * The recordings screen: the loading state sits in its own line and is announced when it changes,
 * and every recording is one card that says its name, length and size in a single reading, with one
 * action under it (play, download or resume) and delete only for a teacher.
 */
@Composable
fun LecturesScreen(
    heading: String,
    status: String,
    emptyText: String?,
    items: List<LectureItem>,
    onAction: (LectureItem) -> Unit,
    onDelete: (LectureItem) -> Unit
) {
    val c = LocalMaatColors.current
    LazyColumn(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        item { MaatScreenHeading(heading) }
        item {
            Text(
                text = status,
                color = c.textSecondary,
                fontSize = 15.sp,
                lineHeight = 24.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 8.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("lec_status")
            )
        }
        if (items.isEmpty() && emptyText != null) {
            item {
                Text(
                    text = emptyText,
                    color = c.textSecondary,
                    fontSize = 16.sp,
                    lineHeight = 26.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .testTag("lec_empty")
                )
            }
        }
        items(items, key = { it.id }) { lec ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.card)
                    .border(BorderStroke(1.dp, c.stroke), RoundedCornerShape(18.dp))
                    .padding(14.dp)
            ) {
                // الاسم والمدة والحجم بيتقرأوا مرة واحدة كسطر واحد.
                // Name, length and size are read once, as one line.
                Text(
                    text = lec.title,
                    color = c.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 26.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics(mergeDescendants = true) {
                            contentDescription = lec.line
                            heading()
                        }
                )
                Text(
                    text = lec.detail,
                    color = c.textSecondary,
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 8.dp)
                        .semantics { }
                )
                Row(Modifier.fillMaxWidth()) {
                    Tile(
                        label = lec.actionLabel,
                        primary = true,
                        tag = "lec_action_${lec.id}",
                        modifier = Modifier.weight(1f)
                    ) { onAction(lec) }
                    if (lec.canDelete) {
                        Box(Modifier.padding(start = 8.dp)) {
                            Tile(
                                label = stringResource(R.string.lec_delete_short),
                                primary = false,
                                tag = "lec_delete_${lec.id}",
                                modifier = Modifier.width(120.dp)
                            ) { onDelete(lec) }
                        }
                    }
                }
            }
        }
    }
}

/** تسجيل واحد كما تعرضه الشاشة: الاسم، والسطر اللي بيتقرأ، ونص الزرار. */
/** One recording as the screen shows it: the title, the line that is read, and the button's words. */
data class LectureItem(
    val id: String,
    val title: String,
    val line: String,
    val detail: String,
    val actionLabel: String,
    val canDelete: Boolean
)

@Composable
private fun Tile(
    label: String,
    primary: Boolean,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = LocalMaatColors.current
    Box(
        modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (primary) c.accent2 else c.card)
            .border(BorderStroke(1.dp, if (primary) c.accent2 else c.stroke), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (primary) c.onAccent2 else c.text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
