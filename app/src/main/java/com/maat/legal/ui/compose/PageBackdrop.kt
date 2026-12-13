package com.maat.legal.ui.compose

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.ComposeView

/**
 * أعلى نقطة في الشاشة بيوصلها الذهبي: نفس نقطة توقف التدرّج، فالتوهج والدرجات بيسيبوا الشاشة
 * العليا كحلي صافي (سميرة، الجولة التالتة، البند ١).
 *
 * The highest point on the screen the gold reaches: the gradient's own stop, so the wash and the
 * stops leave the upper part of the page plain navy (Samira, round three, item 1).
 */
fun goldWashTop(heightPx: Float): Float = heightPx * PAGE_GOLD_TOP

/**
 * خلفية الصفحة: نفس تدرّج ملف التصميم مرسوم في Compose مرة واحدة، وكل شاشة بتقعد فوقه.
 * الرسم في Compose مقصود: التدرّج المكتوب في drawable مش بيترسم في لقطات الاختبار،
 * فالشاشة كانت بتطلع سودة في المراجعة.
 */
@Composable
fun PageBackdrop() {
    val c = LocalMaatColors.current
    Box(Modifier.fillMaxSize().background(maatPageBrush(c.isDark))) {
        // في الكحلي بس: ذهبي بيطلع من الحد السفلي ويقف عند نقطة التوقف نفسها، أقوى عند الحافة
        // وبيخف كل ما يطلع، وفوق النقطة دي مفيش ذهبي خالص.
        // In the navy mode only: gold rising from the bottom edge and stopping at the same stop
        // point, strongest at the edge and thinning as it climbs, with no gold at all above it.
        if (c.isDark) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val top = goldWashTop(h)
                if (top < h) {
                    val shader = android.graphics.LinearGradient(
                        0f, top, 0f, h,
                        intArrayOf(0x00D6B05C, 0x26D6B05C, 0x66D6B05C),
                        floatArrayOf(0f, 0.5f, 1f),
                        android.graphics.Shader.TileMode.CLAMP
                    )
                    val paint = android.graphics.Paint().apply { this.shader = shader }
                    drawContext.canvas.nativeCanvas.drawRect(0f, top, w, h, paint)
                }
            }
        }
    }
}

/**
 * الصفحة كاملة: الخلفية أول حاجة، وبعدها المحتوى فوقها.
 * A whole page: the backdrop first, then the content on top of it.
 */
fun maatPage(context: Context, content: View): View {
    val root = FrameLayout(context)
    root.addView(
        ComposeView(context).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setContent { MaatTheme { PageBackdrop() } }
        },
        FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    )
    root.addView(
        content,
        FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    )
    return root
}
