package com.maat.legal.ui.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R

/**
 * الصفحة كلها على تركيب واحد: الخلفية، وبعدها الشريط العلوي، وبعدها المحتوى. قبل كده كانت
 * FrameLayout فيها ComposeView للخلفية، وجواها LinearLayout فيه شريط الفيوز وComposeView تانية
 * للمحتوى، فالشاشة كانت بتتحسب تلات مرات وقارئ الشاشة كان بيقرا تلات طبقات تركيب.
 *
 * A whole page in one composition: the backdrop, then the top bar, then the content. Before this the
 * screen was a FrameLayout holding a ComposeView for the backdrop, with a LinearLayout inside it that
 * held the View bar and a second ComposeView for the content, so the screen was measured three times
 * and the screen reader read three composition layers.
 */
@Composable
fun MaatScreenShell(
    title: CharSequence,
    showTopBar: Boolean,
    onBack: () -> Unit,
    onMenu: () -> Unit,
    titleTag: String? = null,
    content: @Composable () -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        PageBackdrop()
        Column(
            Modifier
                .fillMaxSize()
                // نفس الحواف اللي كان الشريط والمحتوى بياخدوها من نظام التشغيل.
                // The same system-bar edges the bar and the content used to take.
                .windowInsetsPadding(
                    WindowInsets.systemBars.union(WindowInsets.displayCutout).union(WindowInsets.ime)
                )
        ) {
            if (showTopBar) MaatTopBar(title, onBack, onMenu, titleTag)
            Box(Modifier.fillMaxWidth().weight(1f)) { content() }
        }
    }
}

/**
 * الشريط العلوي: سهم الرجوع على اليمين، بعده اسم الشاشة، وعلى الشمال زر القائمة. نفس المقاسات
 * اللي في ScreenBar: 56dp للسهم و48dp للقائمة، والاسم 28sp عريض، ولون الأيقونات accent2.
 *
 * The top bar: the back arrow on the right, then the screen's name, and the menu button on the left.
 * The same sizes ScreenBar has: 56dp for the arrow and 48dp for the menu, the name 28sp bold, and the
 * icons in accent2.
 */
@Composable
private fun MaatTopBar(title: CharSequence, onBack: () -> Unit, onMenu: () -> Unit, titleTag: String?) {
    val colors = LocalMaatColors.current
    Row(
        Modifier.fillMaxWidth().padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(56.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_back),
                contentDescription = stringResource(R.string.back_desc),
                tint = colors.accent2,
                modifier = Modifier.size(32.dp)
            )
        }
        Text(
            text = title.toString(),
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp, end = 8.dp)
                // الوسم اللي اختبارات الشاشات بتدوّر بيه على عنوان الشريط، زي ما كان على TextView.
                // The tag the screen tests look for on the bar's title, the way it sat on the TextView.
                .then(if (titleTag != null) Modifier.testTag(titleTag) else Modifier)
                // نفس عنوان الشاشة اللي كان في الشريط: 28sp عريض، وبيروح لقارئ الشاشة كعنوان.
                // The same screen title the bar had: 28sp bold, announced to the screen reader as a heading.
                .semantics { heading() },
            color = colors.text,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Start,
            maxLines = 2
        )
        IconButton(onClick = onMenu, modifier = Modifier.size(48.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_menu),
                contentDescription = stringResource(R.string.menu_desc),
                tint = colors.accent2,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}
