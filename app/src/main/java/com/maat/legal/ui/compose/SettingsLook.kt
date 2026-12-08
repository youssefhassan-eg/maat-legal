package com.maat.legal.ui.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.util.ThemeManager

/**
 * حاجتين الشكل بس: خيار السمة الواحد، ومؤشر حجم الخط. مكانهم اتغيّر من SettingsScreen وبس.
 * The two look-only pieces: one theme option, and the text-size slider. Only their home changed.
 */

/**
 * خيار سمة واحد: معاينة 40×40 بنصف قطر 10 بلون السطح ونقطة اللون، والاسم تحتها،
 * والمحدد بحد ذهبي 1.6 وعلامة صح 13. مساحة اللمس 48 على الأقل، وبيتقري خيار اختيار واحد.
 *
 * One theme option: a 40x40 preview with a 10 radius showing the surface and the dot colour, the
 * name under it, and the chosen one carries a 1.6 gold edge and a 13 check. At least a 48 touch
 * area, read as a single-choice option.
 */
@Composable
internal fun ThemeOptionCard(
    selected: Boolean,
    label: String,
    surface: Color,
    dot: Color,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = LocalMaatColors.current
    val spoken = if (selected) label + "، " + stringResource(R.string.theme_selected_short) else label
    Column(
        modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(c.card)
            .border(
                width = if (selected) 1.6.dp else 1.dp,
                color = if (selected) Color(0xFFB08A2E) else c.stroke,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable { onClick() }
            .padding(10.dp)
            .testTag(tag)
            .semantics {
                role = Role.RadioButton
                this.selected = selected
                contentDescription = spoken
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(surface)
                .border(1.dp, Color(0x33B08A2E), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(dot))
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            Text(label, color = c.text, fontSize = 13.sp)
            if (selected) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = Color(0xFFB08A2E),
                    modifier = Modifier.padding(start = 4.dp).size(13.dp)
                )
            }
        }
    }
}

/**
 * مؤشر حجم الخط: مسار 6 كريمي والممتلئ ذهبي والمقبض 24 أبيض بحد ذهبي 1.6، و«أ» صغيرة على اليمين
 * و«أ» كبيرة على الشمال. السحب مستمر: المؤشر والنص بيتحركوا مع الإصبع في كل بكسل، مفيش قفزات
 * بين أحجام ثابتة. وقارئ الشاشة بيزوّد وينقص من غير ما يشوف الشاشة، لأن الشريط معلن كـadjustable
 * بمدى مستمر.
 *
 * The text-size slider: a 6 cream track with a gold filled part and a 24 white handle edged in
 * gold, a small "أ" on the right and a large one on the left. The drag is continuous: the handle and
 * the text move with the finger pixel by pixel, with no jumps between fixed sizes. A screen reader
 * raises and lowers it without seeing the screen, because the bar is declared adjustable over a
 * continuous range.
 */
@Composable
internal fun FontSizeSlider(
    scale: Float,
    statusLine: String,
    name: String,
    onPreview: (Float) -> Unit,
    onCommit: (Float) -> Unit
) {
    val c = LocalMaatColors.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val gold = Color(0xFFB08A2E)
    val cream = Color(0xFFEFE6CB)
    val min = ThemeManager.MIN_SCALE
    val max = ThemeManager.MAX_SCALE
    // النسبة اللي المؤشر عليها من أول الشريط: صفر عند أصغر حجم وواحد عند أكبره.
    // The handle's fraction along the track: zero at the smallest size and one at the largest.
    fun fractionOf(v: Float): Float = (v.coerceIn(min, max) - min) / (max - min)
    fun scaleAt(fraction: Float): Float = min + (max - min) * fraction.coerceIn(0f, 1f)
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // أول عنصر في العربي هو اليمين، فالألف الصغيرة بتتكتب الأول والكبيرة الآخر.
        // The first child is the right in Arabic, so the small alef comes first and the large last.
        Text("أ", color = c.textSecondary, fontSize = 12.sp)
        Box(
            Modifier
                .weight(1f)
                .padding(horizontal = 10.dp)
                .height(48.dp)
                .testTag("font_slider")
                .semantics {
                    contentDescription = name
                    stateDescription = statusLine
                    // مدى مستمر: قارئ الشاشة بيحرك المؤشر حركات صغيرة، مفيش درجات ثابتة.
                    // A continuous range: the screen reader moves the handle in small moves, with no
                    // fixed steps.
                    progressBarRangeInfo = ProgressBarRangeInfo(scale, min..max)
                    setProgress { target ->
                        val v = target.coerceIn(min, max)
                        onPreview(v)
                        onCommit(v)
                        true
                    }
                }
                .pointerInput(min, max, rtl) {
                    fun xFraction(x: Float): Float {
                        val f = (x / size.width).coerceIn(0f, 1f)
                        return if (rtl) 1f - f else f
                    }
                    detectTapGestures { off ->
                        val v = scaleAt(xFraction(off.x))
                        onPreview(v)
                        onCommit(v)
                    }
                }
                .pointerInput(min, max, rtl) {
                    // القيمة بتتغير مع كل حركة إصبع، والحفظ عند رفع الإصبع.
                    // The value changes with every finger movement, and it is saved on lift.
                    var last = scale
                    fun xFraction(x: Float): Float {
                        val f = (x / size.width).coerceIn(0f, 1f)
                        return if (rtl) 1f - f else f
                    }
                    detectDragGestures(
                        onDragStart = { off -> last = scaleAt(xFraction(off.x)); onPreview(last) },
                        onDrag = { change, _ -> last = scaleAt(xFraction(change.position.x)); onPreview(last) },
                        onDragEnd = { onCommit(last) }
                    )
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val midY = size.height / 2f
                val inset = 12.dp.toPx()
                val usable = size.width - inset * 2
                val f = fractionOf(scale)
                val handleX = if (rtl) inset + usable * (1f - f) else inset + usable * f
                drawRoundRect(
                    color = cream,
                    topLeft = androidx.compose.ui.geometry.Offset(inset, midY - 3.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(usable, 6.dp.toPx()),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )
                val startX = if (rtl) handleX else inset
                val endX = if (rtl) inset + usable else handleX
                drawRoundRect(
                    color = gold,
                    topLeft = androidx.compose.ui.geometry.Offset(minOf(startX, endX), midY - 3.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(kotlin.math.abs(endX - startX), 6.dp.toPx()),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )
                drawCircle(color = Color.White, radius = 12.dp.toPx(), center = androidx.compose.ui.geometry.Offset(handleX, midY))
                drawCircle(color = gold, radius = 12.dp.toPx(), center = androidx.compose.ui.geometry.Offset(handleX, midY), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6.dp.toPx()))
            }
        }
        Text("أ", color = c.textSecondary, fontSize = 20.sp)
    }
}
