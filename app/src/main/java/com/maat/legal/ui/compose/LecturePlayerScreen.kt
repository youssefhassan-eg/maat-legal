package com.maat.legal.ui.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * اللي مشغل المحاضرة بيرسمه، جاهز كنصوص: الاسم، والطول، والموضع بالشكلين (للعين وللأذن)، واسم كل
 * زرار، والجملة اللي اتقالت. الشاشة مابتعرفش لغة ولا أرقام.
 *
 * What the lecture player draws, ready as text: the name, the length, the position in both forms
 * (for the eye and for the ear), each button's name, and the sentence said. The screen knows no
 * language and no digits.
 */
data class PlayerUiState(
    val title: String = "",
    val durationLine: String = "",
    val status: String = "",
    val positionShown: String = "",
    val positionSpoken: String = "",
    val playLabel: String = "",
    val playSpoken: String = "",
    val backLabel: String = "",
    val backSpoken: String = "",
    val forwardLabel: String = "",
    val forwardSpoken: String = "",
    val speedLabel: String = "",
    val progress: Float = 0f
)

/** اللي الشاشة بتطلبه من صاحبها. / What the screen asks of its owner. */
interface PlayerActions {
    fun onBack10()
    fun onPlay()
    fun onForward10()
    fun onSpeed()
}

/**
 * لون دايرة التشغيل: الذهبي الأفتح من ملف التصميم (D2B26A)، نفسه في الكحلي والفاتح.
 * The play circle's colour: the lighter gold from the design file (D2B26A), the same in navy and in
 * the light look.
 */
val PlayCircleGold = Color(0xFFD2B26A)

/** خلفية حباية السرعة في الملف. / The speed pill's background from the file. */
val SpeedPillCream = Color(0xFFFBF3DE)

/**
 * مشغل المحاضرة: الاسم فوق، وتحته الطول، والموجة، والموضع، وتحتهم رجوع وتشغيل وتقديم في صف واحد
 * من الشمال لليمين زي أي مشغل، وبعدهم زر السرعة. كل زرار ليه اسم بيتقال، والموضع بيتقال بالكلام،
 * وكل تغيير بيتعلن.
 *
 * The lecture player: the name on top, its length under it, the wave, the position, then back, play
 * and forward in one row running left to right like any player, and the speed button after them.
 * Every button has a name that is said, the position is said in words, and every change is announced.
 */
@Composable
fun LecturePlayerScreen(state: PlayerUiState, actions: PlayerActions) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = state.title,
            color = c.text,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .semantics { heading() }
                .testTag("player_heading")
        )
        Text(
            text = state.durationLine,
            color = c.textSecondary,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
                .testTag("player_duration")
        )
        if (state.status.isNotBlank()) {
            Text(
                text = state.status,
                color = c.text,
                fontSize = 18.sp,
                lineHeight = 28.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.card)
                    .border(1.dp, c.stroke, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("player_status")
            )
        }
        LectureWave(state.progress, Modifier.fillMaxWidth().padding(top = 12.dp))
        Text(
            text = state.positionShown,
            color = c.text,
            fontSize = 18.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(c.card)
                .border(1.dp, c.stroke, RoundedCornerShape(18.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp)
                .heightIn(min = 56.dp)
                .semantics { contentDescription = state.positionSpoken }
                .testTag("player_position")
        )
        // فراغ فوق الكونترولز، عشان الزراير تقعد في نص الشاشة مش في أولها.
        // A gap above the controls, so they sit around the middle of the screen, not at its top.
        Box(Modifier.height(48.dp))
        // الصف من الشمال لليمين مهما كانت لغة الواجهة: الشمال بيرجّع واليمين بيقدّم زي أي مشغل.
        // The row runs left to right whatever the interface language: left goes back and right goes
        // forward, like any player.
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            val ltr = LocalLayoutDirection.current
            androidx.compose.runtime.CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Ltr
            ) {
                CircleControl(
                    size = 58.dp,
                    label = state.backLabel,
                    spoken = state.backSpoken,
                    icon = com.maat.legal.R.drawable.ic_replay10,
                    gold = false,
                    tag = "player_back10",
                    onClick = actions::onBack10
                )
                Box(Modifier.size(18.dp))
                CircleControl(
                    size = 76.dp,
                    label = state.playLabel,
                    spoken = state.playSpoken,
                    icon = com.maat.legal.R.drawable.ic_play,
                    gold = true,
                    tag = "player_play",
                    onClick = actions::onPlay
                )
                Box(Modifier.size(18.dp))
                CircleControl(
                    size = 58.dp,
                    label = state.forwardLabel,
                    spoken = state.forwardSpoken,
                    icon = com.maat.legal.R.drawable.ic_forward10,
                    gold = false,
                    tag = "player_forward10",
                    onClick = actions::onForward10
                )
                // الاتجاه بيرجع زي ما كان بعد الصف: المحتوى اللي بعده عربي.
                // The direction goes back to what it was after the row: what follows is Arabic.
                Box(Modifier.size(0.dp).semantics { contentDescription = "" })
                ltr.hashCode()
            }
        }
        Text(
            text = state.speedLabel,
            color = c.accent2,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(top = 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(SpeedPillCream)
                .clickable(role = Role.Button) { actions.onSpeed() }
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp, vertical = 7.dp)
                .semantics { contentDescription = state.speedLabel }
                .testTag("player_speed")
        )
    }
}

/**
 * زرار دايرة: أيقونة في النص واسم قصير تحتها، والاسم المسموع هو وصف الزرار. التشغيل ذهبي ثابت،
 * والجنبين دايرة شفافة بحد ذهبي رفيع.
 *
 * A round button: an icon in the middle and a short label under it, with the spoken name as the
 * button's description. Play is the fixed gold, the sides are a transparent circle with a thin gold
 * edge.
 */
@Composable
private fun CircleControl(
    size: Dp,
    label: String,
    spoken: String,
    icon: Int,
    gold: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val c = LocalMaatColors.current
    val ink = if (gold) c.onAccent else c.text
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (gold) PlayCircleGold else Color.Transparent)
            .border(if (gold) 0.dp else 1.4.dp, if (gold) Color.Transparent else c.accent2, CircleShape)
            .clickable(role = Role.Button) { onClick() }
            .semantics { contentDescription = spoken }
            .testTag(tag)
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = if (gold) c.onAccent else c.accent2,
            modifier = Modifier.size(24.dp)
        )
        Text(text = label, color = ink, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

/**
 * الموجة: ٤٤ عمودًا بعرض ٣، ارتفاعهم من ٩ لـ٣٤، والمسموع ذهبي والباقي كريمي في الفاتح وذهبي شفاف
 * في الكحلي، والحاوية ٤٠. التقدم بيتحرك على الموجة نفسها، من الشمال لليمين زي أي مشغل.
 *
 * The wave: 44 columns 3 wide, 9 to 34 tall, the listened part gold and the rest cream in the light
 * look and a faint gold in navy, in a 40 tall holder. Progress moves over the wave itself, left to
 * right like any player.
 */
@Composable
private fun LectureWave(progress: Float, modifier: Modifier = Modifier) {
    val c = LocalMaatColors.current
    val on = c.accent2
    val off = if (c.isDark) Color(0x33D6B05C) else Color(0xFFEFE6CB)
    Canvas(modifier.height(40.dp).testTag("player_wave")) {
        val bars = 44
        val barWidth = 3.dp.toPx()
        val gap = ((size.width - bars * barWidth) / (bars - 1)).coerceAtLeast(1f)
        val short = 9.dp.toPx()
        val tall = 34.dp.toPx()
        val mid = size.height / 2f
        for (i in 0 until bars) {
            val t = PEAKS[i % PEAKS.size]
            val h = short + (tall - short) * t
            val left = i * (barWidth + gap)
            val paint = if ((i + 0.5f) / bars <= progress) on else off
            drawRect(
                color = paint,
                topLeft = Offset(left, mid - h / 2f),
                size = androidx.compose.ui.geometry.Size(barWidth, h)
            )
        }
    }
}

/** قمم حادة متغيرة: نمط ثابت غير متساوي، وبيتكرر على الأعمدة. / Sharp, changing peaks: a fixed uneven pattern repeated over the columns. */
private val PEAKS = floatArrayOf(
    0.95f, 0.22f, 0.68f, 0.12f, 0.86f, 0.44f, 1f, 0.30f, 0.58f, 0.18f,
    0.90f, 0.52f, 0.74f, 0.08f, 0.80f, 0.34f, 0.64f, 0.55f, 0.98f, 0.26f
)
