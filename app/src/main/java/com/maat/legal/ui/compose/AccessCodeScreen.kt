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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * شاشة كود الحساب: سطر حالتي، وحقل واحد للكود، وزرار تحقق واحد، وسطر حالة بيتعلن لوحده.
 * كل عنصر هدف لمس واحد، والحقل معرّف باسمه لقارئ الشاشة.
 *
 * The account-code screen: my state line, one field for the code, one check button, and a status
 * line that announces itself. Each element is a single touch target, and the field is named for the
 * screen reader.
 */
@Composable
fun AccessCodeScreen(state: AccessCodeUiState, actions: AccessCodeActions) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(
            text = state.heading,
            color = c.accent2,
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 28.sp,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() }
        )
        Text(
            text = state.note,
            color = c.textSecondary,
            fontSize = 16.sp,
            lineHeight = 26.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .semantics { contentDescription = state.note }
        )
        // حقل الكود: صندوق واحد بيتقرا كحقل واحد باسمه.
        // The code field: one box that reads as one field under its own name.
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(c.card)
                .border(BorderStroke(1.dp, c.accent2), RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            if (state.typed.isEmpty()) {
                Text(text = state.hint, color = c.textSecondary, fontSize = 17.sp)
            }
            BasicTextField(
                value = state.typed,
                onValueChange = actions::onTyped,
                singleLine = true,
                textStyle = TextStyle(color = c.text, fontSize = 17.sp),
                cursorBrush = SolidColor(c.accent2),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = state.fieldLabel }
                    .testTag("code_field")
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(c.accent2)
                .border(BorderStroke(1.dp, c.accent2), RoundedCornerShape(16.dp))
                .clickable(role = Role.Button) { actions.onSubmit() }
                .semantics { contentDescription = state.submitLabel }
                .testTag("code_submit"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = state.submitLabel,
                color = c.onAccent2,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
        }
        Text(
            text = state.status,
            color = c.textSecondary,
            fontSize = 16.sp,
            lineHeight = 26.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
}

/** حالة شاشة الكود: نصوصها وسطر الحالة، والكود اللي المستخدم بيكتبه. */
/** The code screen's state: its texts and status line, and the code the user is typing. */
class AccessCodeUiState(
    val heading: String,
    val note: String,
    val fieldLabel: String,
    val hint: String,
    val submitLabel: String,
    initialStatus: String = ""
) {
    /**
     * سطر الحالة: حالته حالة مراقبة زي الكود المكتوب، فأي تغيير فيه بيعيد رسم السطر على الشاشة.
     * متغيّر عادي مش بيوصل للتركيب، فالسطر كان بيفضل فاضي بعد التحقق.
     *
     * The status line: observed state like the typed code, so a change to it redraws the line on
     * screen. A plain variable never reaches the composition, so the line stayed empty after a check.
     */
    var status: String by mutableStateOf(initialStatus)

    /** الكود اللي بيتكتب دلوقتي. / The code being typed right now. */
    var typed: String by mutableStateOf("")
}

/** اللي الشاشة بتطلبه من النشاط. / What the screen asks the activity to do. */
interface AccessCodeActions {
    fun onTyped(text: String)
    fun onSubmit()
}
