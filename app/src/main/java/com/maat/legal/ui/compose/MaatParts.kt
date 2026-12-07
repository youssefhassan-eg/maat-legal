package com.maat.legal.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * الأجزاء المشتركة اللي كل الشاشات بتستعملها، مرة واحدة وبالقيم اللي في ملف التصميم:
 * )البطاقة (كحلي شبه شفاف بحد ذهبي رفيع وزوايا ٨١)، وعنوان القسم (ذهبي صغير.
 *
 * The shared pieces every screen uses, once, at the design file's values: the card (semi-transparent
 * with a thin gold edge and 18dp corners) and the section title (small gold).
 */
@Composable
fun MaatCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalMaatColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = c.card,
        border = BorderStroke(1.dp, c.stroke)
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), content = content)
    }
}
/** عنوان قسم داخل شاشة: ذهبي، صغير، وبيتقري كعنوان. / A section title: gold, small, read as a heading.*/
@Composable
fun MaatSectionTitle(text: String, modifier: Modifier = Modifier) {
    val c = LocalMaatColors.current
    Text(
        text = text,
        modifier = modifier.padding(top = 14.dp, bottom = 6.dp).semantics { heading() },
        style = TextStyle(color = c.heading, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    )
}

/** خط فاصل رفيع بلون الفواصل في الملف. / A hairline in the design file's divider colour. */@Composable
fun MaatDivider(modifier: Modifier = Modifier) {
    val c = LocalMaatColors.current
    Box(modifier.fillMaxWidth().height(1.dp).background(c.divider))
}
