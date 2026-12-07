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
 * خلفية الصفحة: نفس تدرّج ملف التصميم مرسوم في Compose مرة واحدة، وكل شاشة بتقعد فوقه.
 * الرسم في Compose مقصود: التدرّج المكتوب في drawable مش بيترسم في لقطات الاختبار،
 * فالشاشة كانت بتطلع سودة في المراجعة.
 *
 * The page backdrop: the design file's gradient drawn once in Compose, with every screen sitting
 * on top of it. Drawing it in Compose is deliberate: the same gradient written as a drawable does
 * not paint in the test renderer, so screens came out black in the visual review.
 */
@Composable
fun PageBackdrop() {
    val c = LocalMaatColors.current
    Box(Modifier.fillMaxSize().background(maatPageBrush(c.isDark))) {
        // في الكحلي بس: تدرّج ذهبي بيطلع من الحد السفلي لفوق ويمتد لأعلى الشاشة، أقوى عند الحافة
        // وبيخف كل ما يطلع. القطع أعرض من الشاشة وأطول منها، فالتدرّج بيغطي الارتفاع كله.
        // In the navy mode only: a gold gradient rising from the bottom edge up the whole screen,
        // strongest at the edge and thinning as it climbs. The ellipse is wider than the screen and
        // taller than it, so the gradient covers the full height.
        if (c.isDark) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val shader = android.graphics.RadialGradient(
                    w * 0.5f, h * 1.04f, 1f,
                    intArrayOf(0x66D6B05C.toInt(), 0x26D6B05C, 0x00D6B05C),
                    floatArrayOf(0f, 0.5f, 1f),
                    android.graphics.Shader.TileMode.CLAMP
                )
                val m = android.graphics.Matrix()
                m.setScale(w * 1.5f, h * 1.15f)
                shader.setLocalMatrix(m)
                val paint = android.graphics.Paint().apply { this.shader = shader }
                drawContext.canvas.nativeCanvas.drawRect(0f, 0f, w, h, paint)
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
