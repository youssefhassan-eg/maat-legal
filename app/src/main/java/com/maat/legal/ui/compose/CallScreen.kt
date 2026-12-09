package com.maat.legal.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import com.maat.legal.calls.CallState
import com.maat.legal.calls.CallTransitions

/**
 * كل اللي شاشة المكالمة بتعرضه: العنوان، ومين بيتصل، وحالة المكالمة، وملاحظة لو فيه حاجة لازم
 * تتقال، والزرار اللي مسموح في الحالة دي.
 *
 * Everything the call screen shows: the title, who is calling, the call's state, a note when there
 * is something that must be said, and the button this state allows.
 */
class CallUiState(
    screenTitle: String,
    /** «من فلان · معلم» — الاسم والدور. / "from X · teacher" — the name and the role. */
    callerLine: String,
    val acceptLabel: String,
    /** وصف زرار الرد: القارئ بيقول الزرار بيعمل إيه. / The answer button's description. */
    val acceptHint: String,
    val declineLabel: String,
    val declineHint: String,
    val closeLabel: String,
    val closeHint: String,
    /** اسم زرار القفل بعد ما المكالمة تبدأ: القفل هنا بيقفل المكالمة نفسها للطرفين. */
    /** The close button's name once the call has started: closing here ends the call for both sides. */
    val endLabel: String,
    val endHint: String,
    /**
     * الشاشة دي للمتصل: بترن على حد، فمفيش رد ولا رفض، والقفل بس. بيتغيّر لما الشاشة تتفتح على مكالمة
     * موجودة وتقرا من المستند مين المتصل فيها.
     *
     * This screen is the caller's side: it rings somebody, so there is no answer or decline, only
     * close. It changes when the screen opens on an existing call and reads the caller from the
     * document.
     */
    outgoingSide: Boolean = false,
    /** كتم المايك: الاسم والوصف في الحالتين، عشان قارئ الشاشة يقول الفعل اللي هيحصل مش الحالة. */
    /** Mute: the name and description in both states, so the screen reader says the action, not the state. */
    val muteLabel: String = "",
    val muteHint: String = "",
    val unmuteLabel: String = "",
    val unmuteHint: String = "",
    /** السماعة الخارجية وسماعة الأذن، بنفس الفكرة. / The loudspeaker and the earpiece, the same way. */
    val speakerOnLabel: String = "",
    val speakerOffLabel: String = "",
    val speakerOffHint: String = "",
    /** زرار «ارجع للمكالمة»: بيبان لما leg يفصل والمكالمة لسه شغالة. */
    /** The "return to the call" button: it shows when a leg dropped and the call is still running. */
    val rejoinLabel: String = "",
    val rejoinHint: String = "",
    /** زرار «إضافة شخص»: بيفتح قايمة الحسابات. / The "add a person" button: opens the list of accounts. */
    val addLabel: String = "",
    val addHint: String = ""
) {
    /** عنوان الشاشة، وبيتغيّر لو الشاشة اتفتحت على مكالمة موجودة وعرفنا اتجاهها من المستند. */
    /** The screen title, changed when the screen opens on an existing call and the document says its direction. */
    var title by mutableStateOf(screenTitle)
    /** بيتكتب لما المكالمة توصل، وبيتغيّر لو وصلت مكالمة تانية والشاشة مفتوحة. */
    /** Written when the call arrives, and changed when another call arrives on the open screen. */
    var callerLine by mutableStateOf(callerLine)
    /** الشاشة دي للمتصل؟ / Is this the caller's side? */
    var outgoing by mutableStateOf(outgoingSide)
    var state by mutableStateOf(CallState.RINGING)
    /** الحالة بالكلام، وبتتعلن لوحدها لما تتغير. / The state in words, announced when it changes. */
    var status by mutableStateOf("")
    /** ملاحظة ثابتة تحت الحالة، زي إن الصوت لسه مش في البناء. / A fixed note under the state. */
    var note by mutableStateOf("")

    /**
     * سطر «في المكالمة: …» في المكالمة الجماعية: بيتعرض وما بيتعلنش لوحده، عشان دخول واحد أو
     * خروج واحد يتقال مرة واحدة من سطر «فلان دخل/خرج».
     *
     * The "in the call: ..." line in a group call: shown and never announced on its own, so one join
     * or one leave is said once, from the "X came in / left" line.
     */
    var inCallLine by mutableStateOf("")

    /** المايك مكتوم؟ / Is the microphone muted? */
    var muted by mutableStateOf(false)

    /** السماعة الخارجية شغالة؟ / Is the loudspeaker on? */
    var speakerOn by mutableStateOf(false)

    /**
     * فيه صوت في التطبيق ده للمكالمة دي؟ مكالمة بتتفتح من المستند بعد ما التطبيق يتقفل مالهاش صوت
     * هنا، فكتم المايك والسماعة مابيظهروش عليها.
     *
     * Is there audio for this call in this app? A call opened from the document after the app was
     * killed has no audio here, so mute and the speaker are not shown on it.
     */
    var liveControls by mutableStateOf(true)

    /** الشاشة تفضل صاحية: صح طول ما الصوت شغال. / Keep the screen awake: true while the voice runs. */
    var keepAwake by mutableStateOf(false)

    /** مدة المكالمة زي ما بتتعرض، وفاضية قبل ما الصوت يوصل. / The call's length as shown; empty before the audio is up. */
    var duration by mutableStateOf("")

    /** زرار «ارجع للمكالمة» ظاهر؟ / Is the "return to the call" button showing? */
    var canRejoin by mutableStateOf(false)
}

interface CallActions {
    fun onAccept()
    fun onDecline()
    fun onClose()

    /** كتم المايك أو فكّه. / Mute or unmute. */
    fun onToggleMute() {}

    /** السماعة الخارجية أو سماعة الأذن. / Loudspeaker or earpiece. */
    fun onToggleSpeaker() {}

    /** الرجوع للمكالمة بعد ما الleg وقع. / Back to the call after a leg dropped. */
    fun onRejoin() {}

    /** إضافة شخص للمكالمة. / Add somebody to the call. */
    fun onAddPerson() {}
}

/**
 * شاشة المكالمة: مفيش فيها صورة ولا لون بيقول حاجة لوحده. كل معلومة مكتوبة، وكل زرار ليه اسم ووصف
 * بيتقروا، والزرار اللي مش مسموح مابيتعرضش أصلًا بدل ما يتعرض مقفول.
 *
 * The call screen: nothing here is carried by a picture or a colour alone. Every fact is written,
 * every button has a name and a description that get read, and a button that is not allowed is not
 * shown at all instead of being shown disabled.
 */
@Composable
fun CallScreen(state: CallUiState, actions: CallActions) {
    val colors = LocalMaatColors.current
    // الشاشة صاحية على مستوى العرض نفسه، ومابتلمسش نافذة التطبيق ولا بتعمل ترتيب جديد لها.
    // Awake at the level of the view itself; it does not touch the app window or force a new layout.
    val host = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(state.keepAwake) {
        host.keepScreenOn = state.keepAwake
        onDispose { host.keepScreenOn = false }
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            text = state.title,
            color = colors.heading,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() }
                .testTag("call_title")
        )
        if (state.callerLine.isNotBlank()) {
            Text(
                text = state.callerLine,
                color = colors.text,
                fontSize = 20.sp,
                lineHeight = 30.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .testTag("call_caller")
            )
        }
        if (state.status.isNotBlank()) {
            Text(
                text = state.status,
                color = colors.textSecondary,
                fontSize = 17.sp,
                lineHeight = 26.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .semantics { liveRegion = LiveRegionMode.Assertive }
                    .testTag("call_status")
            )
        }
        // الأسماء: معروضة تحت الحالة من غير منطقة حية، فمفيش إعلان تاني مع الإعلان اللي بيتقال.
        // The names: shown under the state with no live region, so no second announcement comes with
        // the one that is said.
        if (state.inCallLine.isNotBlank()) {
            Text(
                text = state.inCallLine,
                color = colors.textSecondary,
                fontSize = 17.sp,
                lineHeight = 26.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .testTag("call_in_call")
            )
        }
        if (state.note.isNotBlank()) {
            Text(
                text = state.note,
                color = colors.textSecondary,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .testTag("call_note")
            )
        }
        // عدّاد المدة: بيتغيّر كل ثانية، ومفيش عليه إعلان تلقائي، فقارئ الشاشة بيقوله لما المستخدم
        // يوصله، مش كل ثانية في نص المكالمة.
        // The length counter: it changes every second and carries no live region, so the screen reader
        // says it when the person reaches it, not every second in the middle of the call.
        if (state.state == CallState.ACCEPTED && state.duration.isNotBlank()) {
            Text(
                text = state.duration,
                color = colors.textSecondary,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .testTag("call_duration")
            )
        }
        Spacer(Modifier.height(20.dp))
        // المتصل مابيقدرش يرد على مكالمته: زرار الرد والرفض للمستقبل بس.
        // The caller cannot answer its own call: Answer and Decline belong to the callee alone.
        if (!state.outgoing && CallTransitions.canAccept(state.state)) {
            CallButton(state.acceptLabel, state.acceptHint, "call_accept", filled = true, onClick = actions::onAccept)
        }
        if (!state.outgoing && CallTransitions.canDecline(state.state)) {
            CallButton(state.declineLabel, state.declineHint, "call_decline", filled = false, onClick = actions::onDecline)
        }
        // بعد ما المكالمة تبدأ: كتم المايك والسماعة، وكل واحد باسمه ووصفه.
        // Once the call has started: mute and the speaker, each with its name and description.
        if (state.state == CallState.ACCEPTED && state.liveControls) {
            CallButton(
                if (state.muted) state.unmuteLabel else state.muteLabel,
                if (state.muted) state.unmuteHint else state.muteHint,
                "call_mute",
                filled = false,
                onClick = actions::onToggleMute
            )
            CallButton(
                if (state.speakerOn) state.speakerOffLabel else state.speakerOnLabel,
                if (state.speakerOn) state.speakerOffHint else "",
                "call_speaker",
                filled = false,
                onClick = actions::onToggleSpeaker
            )
        }
        // إضافة شخص: بتفتح قايمة الحسابات، والـWorker هو اللي بيرد بالسقف والصلاحية.
        // Adding a person: it opens the list of accounts, and the Worker answers with the cap and the
        // permission.
        if (state.state == CallState.ACCEPTED && state.liveControls) {
            CallButton(state.addLabel, state.addHint, "call_add", filled = false, onClick = actions::onAddPerson)
        }
        // الleg وقع والمكالمة لسه شغالة: زرار واحد بيرجّع الاتصال من غير ما يبدأ مكالمة جديدة.
        // A leg dropped and the call is still running: one button brings the link back without
        // starting a new call.
        if (state.state == CallState.ACCEPTED && state.canRejoin) {
            CallButton(state.rejoinLabel, state.rejoinHint, "call_rejoin", filled = true, onClick = actions::onRejoin)
        }
        // بعد ما المكالمة تبدأ مفيش رفض: زرار واحد بس اسمه «اقفل المكالمة»، وده اللي بيقفلها للطرفين.
        // Once the call has started there is no decline: one button named "end the call", and it ends
        // it for both sides.
        val started = state.state == CallState.ACCEPTED
        // المتصل وهو بيرن: زراره بيقفل المكالمة نفسها (الطرف التاني بيسيب الرنين)، مش الشاشة بس.
        // The caller while it rings: its button ends the call itself (the other side stops ringing),
        // not just the screen.
        val endsTheCall = started || (state.outgoing && state.state == CallState.RINGING)
        if (state.outgoing || CallTransitions.isFinished(state.state) || started) {
            CallButton(
                if (endsTheCall) state.endLabel else state.closeLabel,
                if (endsTheCall) state.endHint else state.closeHint,
                "call_close",
                filled = false,
                onClick = actions::onClose
            )
        }
    }
}

/**
 * زرار المكالمة: بياخد عرض الشاشة وطوله ٦٤ نقطة على الأقل، ووصفه بيقول هو بيعمل إيه، فاللي بيسمع
 * بس يعرف يفرّق بين «رد» و«رفض» من غير ما يشوف حاجة.
 *
 * A call button: full width and at least 64dp tall, with a description of what it does, so somebody
 * who only hears can tell "answer" from "decline" without seeing anything.
 */
@Composable
private fun CallButton(label: String, hint: String, tag: String, filled: Boolean, onClick: () -> Unit) {
    val colors = LocalMaatColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (filled) colors.accent else colors.card)
            .border(BorderStroke(1.dp, if (filled) colors.accent else colors.stroke), RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (hint.isBlank()) label else label + ". " + hint }
            .testTag(tag)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (filled) colors.onAccent else colors.text,
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
