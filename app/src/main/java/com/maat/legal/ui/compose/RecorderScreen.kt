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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.viewinterop.AndroidView

/**
 * صف تسجيل واحد: عنوانه، وزر التشغيل، وزر التنقية أو الرجوع عنها، وحالة النشر، وزر الحذف.
 */
data class RecItem(
    val index: Int,
    val title: String,
    val playLabel: String,
    /** اسم زر التنقية أو الرجوع عنها. / The clean button's label, or the undo label. */
    val cleanLabel: String,
    /** الزر بيلغي التنقية بدل ما يعملها. / True when the button undoes a clean instead of starting one.*/
    val undo: Boolean,
    /** اسم زر النشر، أو null لما يكون منشور أصلًا أو الحساب مش معلم. */
    val publishLabel: String?,
    /** «منشور» لما يكون منشور. / The published line, once it is published. */
    val publishedLabel: String?,
    /** اسم زر الحذف، ومعه عنوان التسجيل. / The delete button's label, carrying the recording's title. */
    val deleteLabel: String
)

/**
 * كل اللي شاشة التسجيل بتحتاجه جاهز كنصوص، والنشاط هو اللي بيجيبها من الموارد ويحدّ ثها.
 */
/**
 * الحالة اللي الشاشة بترسمها. الوسائط كترت لأن الشاشة كلها نصوص جاهزة من النشاط — نفس سبب
 * [EditProfileUiState]، والتقسيم لمجرد العد مش هيفيد.
 *
 * The state the screen draws. The parameters grew because the whole screen is ready-made text from
 * the activity — the same reason as [EditProfileUiState], and splitting just to hit a count would not
 * help.
 */
@Suppress("LongParameterList")
class RecorderUiState(
    val retentionLine: String,
    val savedHeading: String,
    val interruptedTitle: String,
    val interruptedPlayLabel: String,
    val interruptedDiscardLabel: String,
    val noneLine: String,
    val startLabel: String,
    val pauseLabel: String,
    val resumeLabel: String,
    val finishLabel: String
) {
    /** سطر الحالة اللي بيتقري لوحده لما يتغير. / The state line, announced when it changes. */
    var status by mutableStateOf("")

    /**
     * سطر نموذج تنقية الصوت لوحده، ومابيكتبش في [status]: حالة التسجيل وسطر إذن الميكروفون بيفضلوا
     * ظاهرين مهما حصل في التنزيل.
     * The denoise model line stands on its own and never writes to [status]: the recording state and
     * the microphone permission instruction stay visible whatever the download does.
     */
    var modelLine by mutableStateOf("")

    /**
     * سطر عرض الملف: حجمه، وإن التنزيل بيشتغل على أي شبكة، وإن التسجيل شغال من غيره. ده مش إعلان:
     * بيتقري لما المستخدم يوصله، مش لوحده، عشان مايتكررش على قارئ الشاشة.
     * The offer line: the file's size, that it downloads on any network, and that recording works
     * without it. It is not an announcement: it is read when the user reaches it, not on its own, so
     * the screen reader never repeats it.
     */
    var modelOfferLine by mutableStateOf("")

    /** اسم زر التنزيل، وnull لما الملف يبقى جاهز أو التنزيل شغال. / The download button's label. */
    var modelDownloadLabel by mutableStateOf<String?>(null)

    /**
     * نسبة التنزيل في سطر لوحدها من غير إعلان: الإعلان بيتقال مرة في الأول ومرة في الآخر، والنسبة
     * بتتحدّث في سكوت عشان ماتقطعش التسجيل ولا تسحب التركيز.
     * The percentage on its own quiet line: the announcement is said once at the start and once at
     * the end, and the percentage updates silently so it neither interrupts a recording nor pulls
     * focus away.
     */
    var modelProgressLine by mutableStateOf("")

    /** الوقت المكتوب بالكلام، وساعة العداد اللي جنب المقياس. / The spoken time, and the counter by the meter.*/
    var timeLine by mutableStateOf("")
    var counter by mutableStateOf("")

    /** اللي بيتقري للقارئ كل تلاتين ثانية. / What the reader is told every thirty seconds. */
    var counterTalkback by mutableStateOf("")

    /** مستوى الصوت اللي المقياس بيرسمه. / The peak level the meter draws. */
    var level by mutableStateOf(0)

    /**
     * سطر التسجيل اللي اتقطع، وفاضي لما مفيش حاجة. الكارت بيظهر لما السطر يبقى فيه نص.
     * The interrupted-recording line, empty when there is none. The card shows when it has text.
     */
    var interruptedLine by mutableStateOf("")

    /** الأزرار اللي بتبان في كل حالة. / The buttons each state shows. */
    var showStart by mutableStateOf(true)
    var showPause by mutableStateOf(false)
    var showResume by mutableStateOf(false)
    var showFinish by mutableStateOf(false)

    /** التسجيلات المحفوظة. / The saved recordings. */
    var items by mutableStateOf<List<RecItem>>(emptyList())

    /** شريط التنقية: بيبان وهو شغال بس. / The denoise bar: shown only while the pass runs. */
    var denoiseVisible by mutableStateOf(false)
    var denoiseProgress by mutableStateOf(0)
    var denoiseIndeterminate by mutableStateOf(true)
}

/** اللي الشاشة بتطلبه من النشاط. / What the screen asks the activity to do. */
@Suppress("TooManyFunctions")
interface RecorderActions {
    fun onPlayInterrupted()
    fun onDiscardInterrupted()
    fun onStart()
    fun onPause()
    fun onResume()
    fun onFinish()
    fun onPlay(index: Int)
    fun onClean(index: Int)
    fun onUndo(index: Int)
    fun onPublish(index: Int)
    fun onDelete(index: Int)

    /** المستخدم ضغط زر تنزيل ملف تنقية الصوت. / The user pressed the denoise file's download button. */
    fun onDownloadModel()
}

@Composable
fun RecorderScreen(state: RecorderUiState, actions: RecorderActions) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        // الحالة الأولى في الشاشة، وبتتقري لوحدها كل ما تتغير.
        // The state comes first on the screen, and is announced whenever it changes.
        Text(
            text = state.status,
            color = LocalMaatColors.current.text,
            fontSize = 17.sp,
            lineHeight = 26.sp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(vertical = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag("rec_status")
        )
        if (state.modelOfferLine.isNotBlank()) {
            Text(
                text = state.modelOfferLine,
                color = LocalMaatColors.current.text,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(vertical = 4.dp)
                    .semantics { contentDescription = state.modelOfferLine }
                    .testTag("rec_model_offer")
            )
            state.modelDownloadLabel?.let { label ->
                OutlineButton(label, "rec_model_download") { actions.onDownloadModel() }
            }
        }
        if (state.modelProgressLine.isNotBlank()) {
            Text(
                text = state.modelProgressLine,
                color = LocalMaatColors.current.textSecondary,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
                    .testTag("rec_model_progress")
            )
        }
        if (state.modelLine.isNotBlank()) {
            Text(
                text = state.modelLine,
                color = LocalMaatColors.current.textSecondary,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("rec_model")
            )
        }
        if (state.denoiseVisible) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(16.dp)
                    .testTag("rec_denoise_bar")
                    .semantics { contentDescription = state.status }
            ) {
                if (state.denoiseIndeterminate) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .align(Alignment.Center),
                        color = LocalMaatColors.current.accent2
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { state.denoiseProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .align(Alignment.Center),
                        color = LocalMaatColors.current.accent2
                    )
                }
            }
        }

        Line(state.timeLine, "rec_time")
        // قبل ما يبدأ التسجيل، الإشعار ده بيتقري بصوت مسموع: التسجيل بيتمسح بعد ثلاثين يوم.
        // Before the user starts recording, this line is read aloud: a recording is deleted after
        // thirty days. It sits above the start button so it is heard before it.
        Line(state.retentionLine, "rec_retention")

        if (state.showStart) PrimaryButton(state.startLabel, "rec_start", actions::onStart)
        if (state.showPause) PrimaryButton(state.pauseLabel, "rec_pause", actions::onPause)
        if (state.showResume) PrimaryButton(state.resumeLabel, "rec_resume", actions::onResume)
        if (state.showFinish) PrimaryButton(state.finishLabel, "rec_finish", actions::onFinish)

        // المقياس والعداد جنب بعض، تحت سطر الحالة على طول.
        // The meter and its clock sit together, right under the state line.
        Row(
            Modifier
                .fillMaxWidth()
                .height(72.dp)
                .testTag("rec_meter_row"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AndroidView(
                factory = { ctx ->
                    com.maat.legal.record.WaveformView(ctx).also {
                        it.importantForAccessibility =android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    }
                },
                update = { it.push(state.level) },
                modifier = Modifier
                    .weight(1f)
                    .height(72.dp)
                    .testTag("rec_waveform")
            )
            Text(
                text = state.counter,
                color = LocalMaatColors.current.textSecondary,
                fontSize = 16.sp,
                modifier = Modifier
                    .widthIn(min = 72.dp)
                    .semantics { if (state.counterTalkback.isNotBlank()) contentDescription =state.counterTalkback }
                    .testTag("rec_counter")
            )
        }

        // تسجيل اتقطع: المدة والتاريخ بالكلام، وزرارين واضحين — تشغيل ومسح.
        // An interrupted recording: the length and the date in words, and two clear buttons — play
        // and delete.
        if (state.interruptedLine.isNotBlank()) {
            Text(
                text = state.interruptedTitle,
                color = LocalMaatColors.current.accent2,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 4.dp)
                    .semantics { heading() }
                    .testTag("rec_interrupted_title")
            )
            Text(
                text = state.interruptedLine,
                color = LocalMaatColors.current.textSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("rec_interrupted_line")
            )
            PrimaryButton(state.interruptedPlayLabel, "rec_interrupted_play") { actions.onPlayInterrupted() }
            OutlineButton(state.interruptedDiscardLabel, "rec_interrupted_discard") { actions.onDiscardInterrupted() }
        }

        Text(
            text = state.savedHeading,
            color = LocalMaatColors.current.accent2,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 4.dp)
                .semantics { heading() }
                .testTag("rec_saved_heading")
        )

        if (state.items.isEmpty()) {
            Line(state.noneLine, "rec_none")
        }
        for (item in state.items) {
            Text(
                text = item.title,
                color = LocalMaatColors.current.textSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .heightIn(min = 48.dp)
                    .testTag("rec_title_${item.index}")
            )
            PrimaryButton(item.playLabel, "rec_play_${item.index}") { actions.onPlay(item.index) }
            if (item.undo) {
                OutlineButton(item.cleanLabel, "rec_denoise_undo_${item.index}") { actions.onUndo(item.index) }
            } else {
                OutlineButton(item.cleanLabel, "rec_denoise_${item.index}") { actions.onClean(item.index) }
            }
            if (item.publishLabel != null) {
                OutlineButton(item.publishLabel, "rec_publish_${item.index}") { actions.onPublish(item.index) }
            }
            if (item.publishedLabel != null) {
                Line(item.publishedLabel, "rec_published_${item.index}")
            }
            // الحذف آخر سطر في الصف: بيسأل الأول، والملف بيتشال بعد التأكيد.
            // Delete sits last in the row: it asks first, and the file goes only after a yes.
            OutlineButton(item.deleteLabel, "rec_delete_${item.index}") { actions.onDelete(item.index) }
        }
    }
}

/** سطر نص عادي بارتفاع لمس ٨٤ نقطة على الأقل. / A plain line with a touch height of at least 48dp. */@Composable
private fun Line(text: String, tag: String) {
    Text(
        text = text,
        color = LocalMaatColors.current.text,
        fontSize = 17.sp,
        lineHeight = 26.sp,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(vertical = 8.dp)
            .semantics { contentDescription = text }
            .testTag(tag)
    )
}

/** الزر الأساسي: دهبي مملّي، واسمه المسموع هو نفسه المكتوب. / The main button: filled gold. */
@Composable
private fun PrimaryButton(label: String, tag: String, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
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

/** الزر الثانوي: إطار دهبي. / The quieter button: a gold outline. */
@Composable
private fun OutlineButton(label: String, tag: String, onClick: () -> Unit) {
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
