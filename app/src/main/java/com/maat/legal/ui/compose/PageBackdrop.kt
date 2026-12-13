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
 * خلفية الصفحة: تدرّج ملف التصميم نفسه، مرة واحدة لكل شاشة.
 *
 * التوهج الذهبي الشفاف اللي كان فوق التدرج اتشال: شفافيته كانت بتخلط الذهبي بالكحلي فيطلع بني عند
 * الحد السفلي، والدرجات بقت معتمة بنفس ذهب النسخة الفاتحة. فالتدرج لوحده هو اللي بيرسم الذهبي،
 * والرسمة واحدة في كل الشاشات.
 *
 * The page background: the design file's own gradient, once per screen.
 *
 * The translucent gold wash that sat on top of the gradient is gone: its translucency mixed the gold
 * into the navy and came out brown at the bottom edge, and the stops are now opaque with the same
 * gold as the light version. The gradient alone draws the gold, and there is one drawing of it on
 * every screen.
 */
@Composable
fun PageBackdrop() {
    val c = LocalMaatColors.current
    Box(Modifier.fillMaxSize().background(maatPageBrush(c.isDark)))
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
