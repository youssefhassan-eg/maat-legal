package com.maat.legal.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import androidx.compose.ui.res.stringResource

/**
 * محرر المذكرة: كل خانة بعنوانها فوقها، والمحرر بيبني نص المذكرة تحت الخانات وهو بيتكتب،
 * والخانات كلها مقروءة لقارئ الشاشة باسمها، والزرارين في الآخر (حفظ ونسخ). الخروج بسهم
 * الشريط العلوي، فمفيش زرار إغلاق تاني تحت الشاشة.
 *
 * The memo editor: every field has its own label above it, the memo text builds itself under the
 * fields as they are typed, every field is readable to a screen reader by its own name, and the
 * two actions sit at the end (save and copy). The top bar's arrow is the only way out, so there is
 * no second close button at the bottom.
 */
@Composable
fun MemoEditorScreen(
    heading: String,
    form: MemoForm,
    preview: String,
    onFormChange: (MemoForm) -> Unit,
    onSave: () -> Unit,
    onCopy: () -> Unit
) {
    val c = LocalMaatColors.current
    val previewHeading = stringResource(R.string.preview_heading)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
    ) {
        Text(
            text = heading,
            color = c.accent2,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 28.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
                .semantics { heading() }
        )

        Field(
            label = stringResource(R.string.field_recipient),
            value = form.recipient,
            onChange = { onFormChange(form.copy(recipient = it)) }
        )
        Field(
            label = stringResource(R.string.field_organization),
            value = form.organization,
            onChange = { onFormChange(form.copy(organization = it)) }
        )
        Field(
            label = stringResource(R.string.field_sender_name),
            value = form.senderName,
            onChange = { onFormChange(form.copy(senderName = it)) }
        )
        Field(
            label = stringResource(R.string.field_sender_capacity),
            value = form.capacity,
            onChange = { onFormChange(form.copy(capacity = it)) }
        )
        Field(
            label = stringResource(R.string.field_facts),
            value = form.facts,
            onChange = { onFormChange(form.copy(facts = it)) },
            multiline = true
        )
        Field(
            label = stringResource(R.string.field_articles),
            value = form.articles,
            onChange = { onFormChange(form.copy(articles = it)) },
            multiline = true
        )
        Field(
            label = stringResource(R.string.field_date_prefix),
            value = form.datePrefix,
            onChange = { onFormChange(form.copy(datePrefix = it)) }
        )
        Field(
            label = stringResource(R.string.field_date),
            value = form.date,
            onChange = { onFormChange(form.copy(date = it)) }
        )

        Text(
            text = previewHeading,
            color = c.accent2,
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 6.dp)
                .semantics { heading() }
        )
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(c.card)
                .border(BorderStroke(1.dp, c.stroke), RoundedCornerShape(16.dp))
                .padding(12.dp)
        ) {
            Text(
                text = preview,
                color = c.text,
                fontSize = 16.sp,
                lineHeight = 26.sp,
                modifier = Modifier.fillMaxWidth().testTag("memo_preview")
            )
        }

        Action(
            text = stringResource(R.string.save_memo),
            primary = true,
            onClick = onSave,
            tag = "memo_save"
        )
        Action(
            text = stringResource(R.string.copy_memo),
            primary = false,
            onClick = onCopy,
            tag = "memo_copy"
        )
    }
}

/** بيانات خانة واحدة في المحرر، عشان المحرر يفضل في الـActivity والنص يتكتب من نفسه. */
/** One memo field's value, kept in the activity so the live preview is built from the same text. */
data class MemoForm(
    val recipient: String = "",
    val organization: String = "",
    val senderName: String = "",
    val capacity: String = "",
    val facts: String = "",
    val articles: String = "",
    val datePrefix: String = "",
    val date: String = ""
)

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    multiline: Boolean = false
) {
    val c = LocalMaatColors.current
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        // العنوان المرئي مش بيتقرا لوحده: الخانة نفسها شايلة الاسم، فمفيش اسم بيتكرر مرتين.
        // The drawn label is not announced on its own: the field carries the name, so nothing is
        // said twice.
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
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = !multiline,
                minLines = if (multiline) 3 else 1,
                textStyle = TextStyle(
                    color = c.text,
                    fontSize = 17.sp,
                    lineHeight = 26.sp,
                    textAlign = TextAlign.Start
                ),
                cursorBrush = SolidColor(c.accent2),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = label }
            )
        }
    }
}

@Composable
private fun Action(text: String, primary: Boolean, onClick: () -> Unit, tag: String) {
    val c = LocalMaatColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .height(56.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (primary) c.accent2 else c.card)
            .border(BorderStroke(1.dp, if (primary) c.accent2 else c.stroke), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (primary) c.onAccent2 else c.text,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
