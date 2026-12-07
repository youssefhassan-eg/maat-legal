package com.maat.legal.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.testTag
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

/** عنصر واحد جوّه بطاقة من بطاقات المحفوظات: عنوانه وسطره المساعد، وبيفتح المادة. */
/** One item inside a saved-items card: its title, its helper line, and what opens it. */
data class FavItem(val title: String, val subtitle: String = "", val onClick: () -> Unit)

/** بطاقة واحدة من التلاتة: العنوان، والنص المساعد، والأيقونة، والعدّ اد، والعناصر. */
/** One of the three cards: the title, the helper line, the mark, the count and the items. */data class FavCard(
    val title: String,
    val helper: String,
    val icon: Int,
    val count: Int,
    val empty: String,
    val items: List<FavItem> = emptyList(),
    /** إجراء زيادة جوه البطاقة، زي تصدير المفضلة PDF. / An extra action inside the card, such as the PDF export. */
    val extra: FavItem? = null,
    /** تنبيه صغير في آخر البطاقة، زي المواد المخفية. / A small note at the end of the card, such as hidden items. */
    val note: String? = null,
    /**
     * عناصر البطاقة تترسم كمربعات ملوّنة في شبكة عمودين بدل صفوف — للملاحظات.
     * The card's items are drawn as coloured squares in a two-column grid instead of rows: the notes.
     */
    val tiles: Boolean = false
)

/**
 * المحفوظات زي الملف: شريط ضيق فوق «العودة إلى آخر مادة قرأتها»، وبعده تلات بطاقات كبيرة،
 * كل واحدة فيها أيقونة في دايرة والعنوان ونص مساعد بيقول إزاي تتحفظ الحاجة، والعدّ اد،
 * وعناصرها تحتها، ولو مفيش عناصر بتقول «لا يوجد ... بعد» مع طريقة الإضافة.
 *
 * The saved screen as the design file has it: a narrow bar on top to go back to the last article
 * read, then three large cards, each with a mark in a circle, the title, a helper line saying how
 * items get saved, the count and its items under it; an empty card says nothing is there yet and
 * how to add one.
 */
@Composable
fun FavoritesScreen(
    lastRead: String?,
    onLastRead: () -> Unit,
    cards: List<FavCard>,
    modifier: Modifier = Modifier
) {
    val c = LocalMaatColors.current
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        if (!lastRead.isNullOrBlank()) {
            // بطاقة «متابعة القراءة»: صندوق كبير (104 على الأقل) مش شريط رفيع، حشوة 20 رأسيًا
            // و18 أفقيًا، دايرة 46 كريمي فاتح، عنوان صغير 11 بوزن 600 ذهبي، والنص 14.5.
            // The "continue reading" card: a big box (104 at least), not a narrow bar, with 20dp
            // vertical and 18dp horizontal padding, a 46dp pale cream circle, an 11/600 gold small
            // title, and the 14.5 text.
            val disc = if (c.isDark) c.selected else Color(0xFFFAF3DF)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 104.dp)
                    .testTag("fav_last_read")
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                    .background(c.card)
                    .clickable { onLastRead() }
                    .padding(horizontal = 18.dp, vertical = 20.dp)
                    .semantics { contentDescription = lastRead; role = Role.Button }
            ) {
                Box(
                    Modifier.size(46.dp).clip(CircleShape).background(disc),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_book),
                        contentDescription = null,
                        tint = c.accent2,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(
                        text = stringResource(R.string.saved_continue_title),
                        color = c.accent2,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = lastRead,
                        // نص البطاقة #4A473F في الثيم الفاتح زي ملف التصميم، ولون النص في الكحلي.
                        // The card's text is #4A473F in the light theme as the design file has it, and
                        // the text colour in navy.
                        color = if (c.isDark) c.text else Color(0xFF4A473F),
                        fontSize = 14.5.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
        cards.forEachIndexed { index, card ->
            // كرت القسم مربع: عرضه عرض المحتوى كله وارتفاعه يساوي عرضه، ومربع تحت مربع زي الملف.
            // اللي مش بيسع جوه المربع بيتحرك لجوه، فمفيش عنصر بيتشال ولا بيتخفي عن قارئ الشاشة.
            // A section card is a square: as wide as the content and as tall as it is wide, one
            // square under the next as the file has it. What does not fit scrolls inside the
            // square, so no item is removed and none is hidden from the screen reader.
            MaatCard(
                Modifier
                    .padding(top = 12.dp)
                    .aspectRatio(1f)
                    .testTag("fav_card_$index")
            ) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).background(c.selected),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(card.icon),
                                contentDescription = null,
                                tint = c.accent2,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(
                                text = card.title,
                                color = c.text,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Start,
                                modifier = Modifier.semantics { heading() }
                            )
                            Text(
                                text = if (card.count == 0) card.empty else card.helper,
                                color = c.textSecondary,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                    if (card.tiles && card.items.isNotEmpty()) {
                        // شبكة مربعات ملوّنة: كل ملاحظة مربع بلونه، واللون بيدور على أربع درجات من
                        // ألوان السمة، والخلفية فاتحة من نفس الدرجة عشان النص يفضل مقروء.
                        // A grid of coloured squares: one note per square, the colour cycling through four
                        // shades from the theme, with a light tint of the same shade behind the text so it
                        // stays readable.
                        val tones = listOf(c.accent, c.accent2, c.heading, c.accent)
                        Column(Modifier.padding(top = 10.dp)) {
                            card.items.chunked(2).forEach { pair ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    pair.forEachIndexed { j, item ->
                                        val tone = tones[(card.items.indexOf(item)) % tones.size]
                                        Box(
                                            Modifier
                                                .weight(1f)
                                                .heightIn(min = 96.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(tone.copy(alpha = 0.16f))
                                                .border(BorderStroke(1.dp, tone.copy(alpha = 0.55f)), RoundedCornerShape(16.dp))
                                                .clickable { item.onClick() }
                                                .padding(12.dp)
                                                .semantics {
                                                    contentDescription = item.title + "، " + item.subtitle
                                                    role = Role.Button
                                                }
                                        ) {
                                            Column {
                                                Text(item.title, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                                if (item.subtitle.isNotBlank()) {
                                                    Text(item.subtitle, color = c.textSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                                                }
                                            }
                                        }
                                    }
                                    // مربع وحيد في آخر الصف بيسيب النص فاضي، عشان الشبكة تفضل عمودين.
                                    // A lone last square leaves an empty half, so the grid stays two columns.
                                    if (pair.size == 1) Box(Modifier.weight(1f))
                                }
                                Spacer(Modifier.height(10.dp))
                            }
                        }
                    }
                    if (!card.tiles) card.items.forEach { item ->
                        MaatDivider(Modifier.padding(top = 10.dp))
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable { item.onClick() }
                                .padding(vertical = 10.dp)
                                .semantics { contentDescription = item.title + "، " +item.subtitle; role = Role.Button }
                        ) {
                            Text(item.title, color = c.text, fontSize = 16.sp)
                            if (item.subtitle.isNotBlank()) {
                                Text(item.subtitle, color = c.textSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                            }
                        }
                    }
                    card.note?.let { n ->
                        Text(
                            text = n,
                            color = c.textSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    }
                    card.extra?.let { extra ->
                        MaatDivider(Modifier.padding(top = 10.dp))
                        Text(
                            text = extra.title,
                            color = c.accent2,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { extra.onClick() }
                                .padding(vertical = 12.dp)
                                .semantics { contentDescription = extra.title; role = Role.Button }
                        )
                    }
                }
            }
        }
    }
}
