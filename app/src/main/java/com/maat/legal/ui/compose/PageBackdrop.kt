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
        // في الكحلي بس: توهج ذهبي بيطلع من الحد السفلي، أقوى عند الحافة وبيتلاشى عند تلتي الشاشة
        // عشان النص يفضل مقروء. القطع ناقص في العرض وطويل في الارتفاع زي ملف سميرة.
        // In the navy mode only: a gold glow rising from the bottom edge, strongest at the edge and
        // gone by two thirds up so the text stays readable. The ellipse is wider than the screen and
        // taller than it, as Samira's file has it.
        if (c.isDark) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val shader = android.graphics.RadialGradient(
                    w * 0.5f, h * 1.04f, 1f,
                    intArrayOf(0x66D6B05C.toInt(), 0x26D6B05C, 0x00D6B05C),
                    floatArrayOf(0f, 0.4f, 0.7f),
                    android.graphics.Shader.TileMode.CLAMP
                )
                val m = android.graphics.Matrix()
                m.setScale(w * 1.5f, h * 0.58f)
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
