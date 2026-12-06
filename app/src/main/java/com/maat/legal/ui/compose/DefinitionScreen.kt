package com.maat.legal.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R

/**
 * شاشة التعريف كاملة: المصطلح على البلاطة الذهبية، ثم نص التعريف كما ورد في مصدره بالحرف،
 * ثم المصدر ورقم الصفحة. التعريف الذي لم يُقرأ إلا آليًا يقول ذلك في سطر مستقل، ولا شيء هنا
 * يدّ عي مراجعة لم تحدث. الخروج من الشاشة بسهم الشريط العلوي، فليس تحتها زرار إغلاق ثانٍ.
 *
 * One definition, full screen: the term on the gold tile, the wording exactly as its source has
 * it, then the source and the page. An entry that could only be read by machine says so in its own
 * line, and nothing here claims a check that did not happen. The top bar's arrow is the only way
 * out, so there is no second close button under the content.
 */
@Composable
fun DefinitionScreen(
    term: String,
    definition: String,
    sourceLine: String,
    verificationNote: String?,
    sourceUrl: String,
    onOpenSource: () -> Unit
) {
    val c = LocalMaatColors.current
    val openDesc = stringResource(R.string.defs_open_source_desc)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)
    ) {
        Text(
            text = term,
            color = c.onAccent,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 36.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .background(c.accent, RoundedCornerShape(14.dp))
                .padding(horizontal = 18.dp, vertical = 16.dp)
                .semantics { heading(); contentDescription = term }
        )
        Tile(definition, c.card, c.text, 20f)
        Tile(stringResource(R.string.defs_source_line, sourceLine), null, c.textSecondary, 16f)
        if (!verificationNote.isNullOrBlank()) Tile(verificationNote, null, c.textSecondary, 15f)
        if (sourceUrl.isNotBlank()) {
            Text(
                text = stringResource(R.string.defs_open_source),
                color = c.onAccent2,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .heightIn(min = 56.dp)
                    .background(c.accent2, RoundedCornerShape(14.dp))
                    .clickable { onOpenSource() }
                    .padding(horizontal = 18.dp, vertical = 16.dp)
                    .semantics { contentDescription = openDesc; role = Role.Button }
            )
        }
    }
}

/**
 * بلاطة نص واحدة: تُقرأ كوحدة واحدة، ولها وصفها الكامل للقارئ الشاشي.
 * A single text tile: one stop for the screen reader, carrying its whole text as its name.
 */
@Composable
private fun Tile(text: String, background: androidx.compose.ui.graphics.Color?, color:androidx.compose.ui.graphics.Color, size: Float) {
    Text(
        text = text,
        color = color,
        fontSize = size.sp,
        lineHeight = (size * 1.5f).sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .then(if (background != null) Modifier.background(background, RoundedCornerShape(14.dp)) else Modifier)
            .padding(horizontal = 18.dp, vertical = 16.dp)
            .semantics { contentDescription = text }
    )
}
