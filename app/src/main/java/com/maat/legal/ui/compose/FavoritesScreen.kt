package com.maat.legal.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
    val note: String? = null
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
            // الشريط الضيق اللي فوق. / The narrow bar on top.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                    .background(c.selected)
                    .clickable { onLastRead() }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .semantics { contentDescription = lastRead; role = Role.Button }
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_book),
                    contentDescription = null,
                    tint = c.accent2,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = lastRead,
                    color = c.text,
                    fontSize = 15.sp,
                    modifier = Modifier.weight(1f).padding(start = 10.dp)
                )
            }
        }
        cards.forEach { card ->
            MaatCard(Modifier.padding(top = 12.dp)) {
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
                card.items.forEach { item ->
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
