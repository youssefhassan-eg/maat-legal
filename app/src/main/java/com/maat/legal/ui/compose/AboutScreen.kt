package com.maat.legal.ui.compose

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R

/**
 * The About screen in Compose. Same words, same order, same spoken descriptions as the
 * XML version it replaces; headings are real accessibility headings for TalkBack.
 */
@Composable
fun AboutScreen(versionText: String, onOpen: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        // عنوان الشاشة بقى في الشريط العلوي على نفس التركيب، فمش بيتكرر جوه المحتوى —
        // قبل كده كان بيتقري مرتين على قارئ الشاشة: مرة في الشريط ومرة كعنوان في المحتوى.
        // The screen title now lives in the top bar on the same composition, so it is not
        // repeated in the content — it used to be read twice: once in the bar, once as a
        // content heading.
        // العالمة في وسط أعلى الشاشة: لوحة 96×96 بنصف قطر 26 وتدرّج 158 درجة من D8B463 لـA8852B،
        // والعالمة ذهبية بعرض 26 من غير ظل، وتحتها سطر الإصدار 13 بلون A9A395 بمسافة 14.
        // لا سطر اسم بعد.
        // The logo sits centred at the top: a 96x96 panel with a 26 radius and a 158 degree gradient
        // from D8B463 to A8852B, the logo gold 26 wide with no shadow, and the 13 version line in
        // A9A395 14 below it. No name line any more.
        // الشعار ذهبي في النسختين (سميرة، الجولة التانية، البند ٨)، زي لون الملف الأصلي.
        // The logo is gold in both themes (Samira, round two, item 8), the colour of the original file.
        val ink = LocalMaatColors.current
        val navy = ink.isDark
        // العالمة على الخلفية مباشرة: اللوحة والمستطيل والتدرّج اللي كانوا وراها اتشالوا، والمساحة
        // 96 زي ما هي عشان العناصر اللي تحتها ماتتحركش.
        // The logo sits straight on the background: the panel, the rectangle and the gradient behind
        // it are gone, and the 96dp space stays exactly as it was so nothing below it moves.
        Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(96.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.maat_logo_mark),
                    contentDescription = stringResource(R.string.about_logo_desc),
                    // العالمة ذهبية في النسختين: كانت بيضاء فمابانش في الفاتح وبانت بيضاء في الكحلي
                    // (سميرة، الجولة التانية، البند ٨). تباين الذهب مع الأبيض ٣.٢:١ ومع الكحلي ٤.٤:١.
                    // The mark is gold in both themes: it used to be white, so it vanished in the light
                    // theme and read as white in navy (Samira, round two, item 8). The gold holds 3.2:1
                    // against white and 4.4:1 against navy.
                    colorFilter = ColorFilter.tint(Color(0xFFB8860B)),
                    modifier = Modifier.width(26.dp).height(81.dp)
                )
            }
        }
        Text(
            text = versionText,
            // الإصدار: نفس الرمادي الذهبي في الفاتح، ولون النص الثانوي في الكحلي عشان يفضل فاتح.
            // The version: the same grey-gold in the light theme, and the secondary text colour in
            // navy so it stays light.
            color = if (navy) ink.textSecondary else Color(0xFFA9A395),
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp)
                .semantics { contentDescription = versionText }
        )
        Text(
            text = stringResource(R.string.about_app_tagline),
            style = MaterialTheme.typography.bodyMedium,
            color = ink.text,
            modifier = Modifier.padding(top = 4.dp)
        )
        Section(R.string.about_what_h, R.string.about_what_b)
        Section(R.string.about_idea_h, R.string.about_idea_b)
        Section(R.string.about_who_h, R.string.about_who_b)
        Section(R.string.about_access_h, R.string.about_access_b)
        Section(R.string.about_story_h, R.string.about_story_b)
        Section(R.string.about_content_h, R.string.about_content_b)
        // مصدر الأحكام: السطر الحرفي اللي طلبه الدكتور، وتحته الرابط كعنصر لوحده بيتقري كنص ويفتح بالدوس.
        // The rulings source: the exact line the doctor asked for, with the link under it as its own
        // element that is read as text and opens when pressed.
        // مصادر الأحكام: السطرين اللي كتبهم الدكتور بنفسه، كل واحد عنصر لوحده بيتقري كنص.
        // The rulings sources: the two lines the doctor wrote himself, each its own element
        // that is read as text.
        Heading(stringResource(R.string.about_rulings_h))
        Text(
            text = stringResource(R.string.rulings_source_line),
            style = MaterialTheme.typography.bodyLarge,
            color = LocalMaatColors.current.text,
            modifier = Modifier.padding(top = 4.dp)
        )
        LinkRow(
            url = stringResource(R.string.rulings_site_url),
            description = stringResource(R.string.rulings_site_desc),
            onOpen = onOpen
        )
        Text(
            text = stringResource(R.string.rulings_source_line_2),
            style = MaterialTheme.typography.bodyLarge,
            color = LocalMaatColors.current.text,
            modifier = Modifier.padding(top = 12.dp)
        )
        LinkRow(
            url = stringResource(R.string.rulings_scc_url),
            description = stringResource(R.string.rulings_scc_desc),
            onOpen = onOpen
        )
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text = text,
        color = LocalMaatColors.current.heading,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp)
            .semantics { heading(); contentDescription = text }
    )
}

@Composable
private fun Section(headingRes: Int, bodyRes: Int) {
    Heading(stringResource(headingRes))
    Text(
        text = stringResource(bodyRes),
        style = MaterialTheme.typography.bodyLarge,
        color = LocalMaatColors.current.text,
        modifier = Modifier.padding(top = 4.dp)
    )
}

/** سطر رابط: بيتقري كنص، ووصفه بيقول إنه بيفتح في المتصفح، والدوس بيفتحه. */
@Composable
private fun LinkRow(url: String, description: String, onOpen: (String) -> Unit) {
    Text(
        text = url,
        color = LocalMaatColors.current.heading,
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clickable { onOpen(url) }
            .semantics {
                contentDescription = description
                role = Role.Button
            }
    )
}
