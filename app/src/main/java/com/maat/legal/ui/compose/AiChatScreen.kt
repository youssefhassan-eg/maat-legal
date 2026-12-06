package com.maat.legal.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.ai.AiTurn

/**
 * كل اللي شاشة المساعد بتعرضه. سطر «المحادثة بتتبعت لجوجل» فوق ثابت، ومعاه علامة قراءة عشان
 * قارئ الشاشة يقوله كل ما الشاشة تفتح.
 *
 * Everything the assistant screen shows. The "the conversation is sent to Google" line is fixed on
 * top, marked as a live region so a screen reader says it each time the screen opens.
 */
class AiChatUiState(
    val banner: String,
    val intro: String,
    hint: String,
    val micLabel: String,
    val sendLabel: String,
    val clearLabel: String,
    val thinkingLine: String,
    val emptyLine: String,
    val limitLine: String
) {
    var hint by mutableStateOf(hint)
    var input by mutableStateOf("")
    var busy by mutableStateOf(false)
    var status by mutableStateOf("")
    var turns by mutableStateOf<List<AiTurn>>(emptyList())
}

interface AiChatActions {
    fun onInputChange(text: String)
    fun onSend()
    fun onClear()
    /** الميكروفون بيملا الحقل بالكلام، مش بيبعت لوحده. / The mic fills the field with words; it never sends. */
    fun onMic()
}

/**
 * شاشة المساعد: سطر الإفصاح فوق، وبعده المحادثة، وتحت مربع السؤال وزرار الإرسال، وزرار مسح
 * المحادثة. كل رسالة بتتقري لوحدها.
 *
 * The assistant screen: the disclosure line on top, the conversation under it, the question box and
 * the send button at the bottom, and a button to clear the conversation. Each message is read on its
 * own.
 */
@Composable
fun AiChatScreen(state: AiChatUiState, actions: AiChatActions) {
    val c = LocalMaatColors.current
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text(
            text = state.banner,
            color = c.heading,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag("ai_banner")
        )
        Text(
            text = state.intro,
            color = c.textSecondary,
            fontSize = 14.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp)
        )
        if (state.status.isNotBlank()) {
            Text(
                text = state.status,
                color = c.heading,
                fontSize = 15.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("ai_status")
            )
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (state.turns.isEmpty()) {
                item {
                    Text(
                        text = state.emptyLine,
                        color = c.textSecondary,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(top = 6.dp).testTag("ai_empty")
                    )
                }
            }
            items(state.turns) { turn ->
                Text(
                    text = turn.text,
                    color = c.text,
                    fontSize = 16.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (turn.fromUser) c.selected else c.card)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .semantics { contentDescription = turn.text }
                )
            }
        }
        if (state.busy) {
            Text(
                text = state.thinkingLine,
                color = c.textSecondary,
                fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("ai_busy")
            )
        }
        // حقل الإدخال ظاهر تحت الشاشة: صندوق بنصف قطر 30 وحشوة 8، النص النائب «اكتب هنا» 14 بلون ADA89A،
        // والميكروفون على الشمال وزر الإرسال 40 ذهبي على اليمين.
        // The input field is visible at the bottom: a box with a 30 radius and 8 padding, the
        // "type here" placeholder at 14 in ADA89A, the mic on the left and a 40 gold send on the right.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(c.card)
                .border(1.3.dp, Color(0x61B08A2E), RoundedCornerShape(30.dp))
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // زر الإرسال أول عنصر، وفي العربي أول عنصر هو اليمين.
            // The send button comes first, and the first child is the right in Arabic.
            val canSend = !state.busy && state.input.isNotBlank()
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(enabled = canSend) { actions.onSend() }
                    .testTag("ai_send")
                    .semantics {
                        role = Role.Button
                        contentDescription = state.sendLabel
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (canSend) Color(0xFFB08A2E) else c.textSecondary.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_send),
                        contentDescription = null,
                        tint = Color(0xFFFFFDF8),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            BasicTextField(
                value = state.input,
                onValueChange = actions::onInputChange,
                textStyle = TextStyle(color = c.text, fontSize = 16.sp),
                cursorBrush = SolidColor(c.accent),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
                    .testTag("ai_input")
                    .semantics { contentDescription = state.hint },
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (state.input.isBlank()) {
                            Text(state.hint, color = Color(0xFFADA89A), fontSize = 14.sp)
                        }
                        inner()
                    }
                }
            )
            // الميكروفون آخر عنصر، وفي العربي آخر عنصر هو الشمال.
            // The mic is the last child, and the last child is the left in Arabic.
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable { actions.onMic() }
                    .testTag("ai_mic")
                    .semantics {
                        role = Role.Button
                        contentDescription = state.micLabel
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_mic),
                    contentDescription = null,
                    tint = c.accent2,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        AiButton(state.clearLabel, enabled = state.turns.isNotEmpty() && !state.busy, tag = "ai_clear") { actions.onClear() }
    }
}

/** زرار نصي بحجم لمس كفاية، والمقفول بيتقري مقفول عند قارئ الشاشة. */
/** A plain text button at a usable touch size; a disabled one is read as disabled by a screen reader. */
@Composable
private fun AiButton(label: String, enabled: Boolean, tag: String, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    val base = Modifier.fillMaxWidth().padding(vertical = 10.dp).testTag(tag)
    Text(
        text = label,
        color = if (enabled) c.accent2 else c.textSecondary,
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
        modifier = (if (enabled) base.clickable { onClick() } else base)
            .semantics {
                role = Role.Button
                contentDescription = label
            }
    )
}
