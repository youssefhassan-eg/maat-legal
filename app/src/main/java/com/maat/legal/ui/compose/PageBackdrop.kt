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
