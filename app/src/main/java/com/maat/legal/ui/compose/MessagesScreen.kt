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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** محادثة في القائمة: عنوانها، وآخر كلام فيها، وهل فيه جديد منها. / A conversation row. */
data class MessageRowUi(
    val threadId: String,
    val title: String,
    val preview: String,
    val unread: Boolean,
    val whenLine: String
)

/** رسالة داخل المحادثة. [mine] يعني أنا اللي كاتبها. / One message inside a conversation. */
data class MessageBubbleUi(
    val id: String,
    val text: String,
    val mine: Boolean,
    val whenLine: String,
    /** اسم صاحب الرسالة، للقارئ الصوتي بس؛ مش بيتكتب تحت الفقاعة عشان ما يتكررش. */
    val who: String = ""
)

/**
 * كل اللي شاشة الرسائل بتحتاجه جاهز كنصوص، والنشاط هو اللي بيجيبها ويحدّ ثها.
 */
class MessagesUiState(
    val heading: String,
    val emptyLine: String,
    val replyHint: String,
    val replyLabel: String,
    val sendLabel: String,
    val backLabel: String,
    val newMessageLabel: String,
    val newThreadTitle: String
) {
    /** محادثاتي. / My conversations. */
    var rows by mutableStateOf<List<MessageRowUi>>(emptyList())

    /** المحادثة المفتوحة: null يعني إحنا في القائمة، وفاضي يعني رسالة جديدة. */
    var openThreadId by mutableStateOf<String?>(null)

    /** عنوان المحادثة المفتوحة. / The open conversation's title. */
    var openTitle by mutableStateOf("")

    /** رسايل المحادثة المفتوحة بالترتيب. / The open conversation's messages, in order. */
    var bubbles by mutableStateOf<List<MessageBubbleUi>>(emptyList())

    /** الرد اللي بيتكتب. / The reply being typed. */
    var reply by mutableStateOf("")

    /** سطر الحالة، بيتقري لوحده لما يتغير. / The state line, announced when it changes. */
    var status by mutableStateOf("")
    /** «مراسلة المدرس» للطالب بس: المعلم بيرد جوه المحادثات. */
    var showNew by mutableStateOf(false)

    /**
     * عدد الرسايل اللي لسه ما اتقريتش، جاهز كنص، وبيتعلن قبل القايمة. فاضي يعني مفيش جديد.
     * How many messages are still unread, ready as text and announced before the list. Empty means
     * nothing new.
     */
    var unreadLine by mutableStateOf("")
}

/** اللي الشاشة بتطلبه من النشاط. / What the screen asks the activity to do. */
interface MessagesActions {
    fun onOpen(threadId: String)
    fun onBack()
    fun onNewMessage()
    fun onReplyChange(text: String)
    fun onSend()
}

@Composable
fun MessagesScreen(state: MessagesUiState, actions: MessagesActions) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
            // عدد الجديد بيتعلن مرة واحدة قبل القايمة مش جوه صف، عشان اللي بيسمع يعرف من غير ما يعدّ
            // الصفوف. مفيش سطر مكتوب: الإعلان للقارئ الصوتي بس.
            // The unread count is announced once before the list, not inside a row, so a listener
            // knows without counting rows. Nothing is drawn: it is for the screen reader only.
            .then(
                if (state.openThreadId == null && state.unreadLine.isNotBlank())
                    Modifier.semantics { contentDescription = state.unreadLine }.testTag("msg_unread_count")
                else Modifier
            )
    ) {
        if (state.openThreadId == null) {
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
                        .testTag("msg_empty")
                )
            }
            state.rows.forEachIndexed { i, row ->
                ThreadRow(
                    title = row.title,
                    preview = row.preview,
                    whenLine = row.whenLine,
                    unread = row.unread,
                    tag = "msg_thread_$i",
                    unreadTag = "msg_unread_$i"
                ) { actions.onOpen(row.threadId) }
            }
            // رسالة جديدة: للطالب اللي عايز يبدأ محادثة مع المعلم.
            // A new message: for a student starting a conversation with the teacher.
            if (state.showNew) OutlinedButton(state.newMessageLabel, "msg_new", actions::onNewMessage)
            if (state.status.isNotBlank()) Status(state.status)
            return@Column
        }

        // سهم الرجوع في الشريط فوق هو زرار الرجوع الوحيد؛ ضغطه بيرجع للقائمة الأول.
        // The bar's arrow above is the one back control; it returns to the list first.
        Text(
            text = state.openTitle,
            color = c.accent2,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .testTag("msg_thread_title")
        )
        state.bubbles.forEachIndexed { i, b ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (b.mine) c.card else c.card)
                    .border(
                        BorderStroke(1.dp, if (b.mine) c.accent2 else c.card),
                        RoundedCornerShape(14.dp)
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .semantics { contentDescription = (if (b.who.isBlank()) "" else b.who + ".") + b.whenLine + ". " + b.text }
                    .testTag("msg_bubble_$i")
            ) {
                Text(text = b.text, color = c.text, fontSize = 17.sp, lineHeight = 26.sp)
                Text(text = b.whenLine, color = c.textSecondary, fontSize = 13.sp)
            }
        }

        // خانة الرد شكلها مختلف عن الفقاعات: عنوان صغير «الرد» فوقها، وحد متقطع، وخلفية أغمق.
        // The reply box reads differently from the bubbles: a small "reply" label above it, a dashed
        // outline, and a darker fill, so nobody mistakes it for a message already sent.
        Text(
            text = state.replyLabel,
            color = c.accent2,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)
        )
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(c.bg)
                // حد متقطع بلون ثانوي، عشان الخانة ما تتلبسش على فقاعة رسالة.
                // A dashed secondary outline, so the box is not taken for a message bubble.
                .drawBehind {
                    drawRoundRect(
                        color = c.textSecondary,
                        cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()),
                        style = Stroke(width = 1.dp.toPx(), pathEffect =PathEffect.dashPathEffect(floatArrayOf(12f, 12f)))
                    )
                }
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            BasicTextField(
                value = state.reply,
                onValueChange = actions::onReplyChange,
                textStyle = TextStyle(color = c.text, fontSize = 17.sp),
                cursorBrush = SolidColor(c.accent2),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("msg_reply")
                    .semantics { contentDescription = state.replyLabel + ". " +state.replyHint }
            )
            if (state.reply.isEmpty()) {
                Text(text = state.replyHint, color = c.textSecondary, fontSize = 17.sp)
            }
        }
        PrimaryButton(state.sendLabel, "msg_send", actions::onSend)
        if (state.status.isNotBlank()) Status(state.status)
    }
}

/** صف محادثة: العنوان، وسطر آخر كلام، وعلامة «جديد». / A conversation row: title, last line, and a new mark. */
@Composable
private fun ThreadRow(title: String, preview: String, whenLine: String, unread: Boolean, tag:String, unreadTag: String, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            .border(BorderStroke(1.dp, if (unread) c.accent2 else c.card), RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = title + ". " + preview + ". " + whenLine + (if (unread) ". جديد" else "") }
            .testTag(tag)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(text = title, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        // آخر رسالة في سطر، ووقتها في سطر تحته، عشان ما يلزقوش في بعض.
        // The last message on its own line, with its time on the line under it, so the two do not run together.
        Text(text = preview, color = c.text, fontSize = 15.sp, lineHeight = 23.sp)
        Text(text = whenLine, color = c.textSecondary, fontSize = 13.sp, modifier =Modifier.padding(top = 2.dp))
        if (unread) {
            Text(text = "جديد", color = c.accent2, fontSize = 13.sp, modifier =Modifier.testTag(unreadTag))
        }
    }
}

/** سطر الحالة، بيتقري لوحده لما يتغير. / The state line, announced when it changes. */
@Composable
private fun Status(text: String) {
    Text(
        text = text,
        color = LocalMaatColors.current.textSecondary,
        fontSize = 15.sp,
        lineHeight = 23.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag("msg_status")
    )
}

/** زر بإطار دهبي. / An outlined button. */
@Composable
private fun OutlinedButton(label: String, tag: String, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            .border(BorderStroke(1.dp, c.accent2), RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .testTag(tag)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = c.accent2, fontSize = 17.sp, fontWeight =FontWeight.Medium)
    }
}

/** زر أساسي دهبي مملّي. / A filled gold button. */
@Composable
private fun PrimaryButton(label: String, tag: String, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.accent)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .testTag(tag)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = c.onAccent, fontSize = 17.sp, fontWeight =FontWeight.Medium)
    }
}
