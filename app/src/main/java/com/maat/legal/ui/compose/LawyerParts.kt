package com.maat.legal.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * الأجزاء المشتركة في شاشات المحامي: الخانة اللي اسمها بيتقري معاها، والزرار اللي بيتقال بكلمة،
 * والصف اللي بيتفتح بوصف بيقول هو بيفتح إيه.
 *
 * The parts the lawyer's screens share: a field whose name is read with it, a button that speaks, and
 * a row that opens with a description saying what it opens.
 */
@Composable
fun LawyerField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    tag: String,
    multiline: Boolean = false
) {
    val c = LocalMaatColors.current
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        // الاسم المرسوم مش بيتقرا لوحده، والخانة نفسها شايلة الاسم، فمفيش اسم بيتقال مرتين.
        // The drawn label is not announced on its own; the field carries the name, so nothing is said twice.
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
                minLines = if (multiline) 4 else 1,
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
                    .testTag(tag)
                    .semantics { contentDescription = label }
            )
        }
    }
}

/** زرار بيقول اسمه. الزرار المقفول مابيتضغطش ومابيعملش حاجة. / A button that says its name. A closed button does nothing. */
@Composable
fun LawyerAction(text: String, primary: Boolean, onClick: () -> Unit, tag: String, enabled: Boolean = true) {
    val c = LocalMaatColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .height(56.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (primary) c.accent2 else c.card)
            .border(BorderStroke(1.dp, if (primary) c.accent2 else c.stroke), RoundedCornerShape(18.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = when {
                !enabled -> c.textSecondary
                primary -> c.onAccent2
                else -> c.text
            },
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * صف بيتفتح: النص اللي بيتشاف، والوصف اللي بيتقال (اللي بيقول كمان إنه بيفتح إيه). الوصف بيغطي
 * النص، فالصف بيتقرا مرة واحدة وبجملة كاملة.
 *
 * A row that opens: the text that is drawn and the description that is spoken (which also says what
 * it opens). The description covers the text, so the row is read once, as one whole sentence.
 */
@Composable
fun LawyerRow(text: String, description: String, tag: String, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            .border(BorderStroke(1.dp, c.stroke), RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tag)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = text,
            color = c.text,
            fontSize = 17.sp,
            lineHeight = 26.sp,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * اختيار بيتفتح ويتقفل: قارئ الشاشة بيقول «زر اختيار» وحالته «مختار» أو «مش مختار» من الدور والحالة،
 * مش من كلمة في الوصف، فالوصف بيفضل اسم الاختيار بس.
 *
 * A toggle: the screen reader says "checkbox" and its state "checked" or "not checked" from the role
 * and the state, not from a word in the description, so the description stays the toggle's name only.
 */
@Composable
fun LawyerToggle(text: String, checked: Boolean, onToggle: () -> Unit, tag: String) {
    val c = LocalMaatColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            .border(BorderStroke(1.dp, c.stroke), RoundedCornerShape(16.dp))
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .testTag(tag)
            .semantics(mergeDescendants = true) { contentDescription = text }
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            // العلامة المرسومة للسالمين بس، وقارئ الشاشة بياخد الحالة من الدور.
            // The drawn tick is for sighted users only; the screen reader takes the state from the role.
            text = if (checked) text + " ✓" else text,
            color = c.text,
            fontSize = 17.sp,
            lineHeight = 26.sp,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
