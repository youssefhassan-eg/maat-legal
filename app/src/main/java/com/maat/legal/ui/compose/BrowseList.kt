package com.maat.legal.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row as ComposeRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.ui.Row
import com.maat.legal.ui.RowKind

/**
 * الوصف بيتقال بس لما يضيف حاجة على النص الظاهر. الوصف الافتراضي هو النص نفسه، فحطه على العنصر
 * معناه إن قارئ الشاشة يسمع الاسم مرتين، أو يسمع وصف فاضي فيسكت السطر. الاتنين أسوأ من إنه يقرا نصه.
 *
 * The description is spoken only when it adds something to the visible text. The default description
 * is the text itself, so putting it on the node makes a screen reader hear the name twice, or hear an
 * empty description and lose the row. Both are worse than the row reading its own text.
 */
private fun SemanticsPropertyReceiver.describe(row: Row) {
    if (row.description.isNotBlank() && row.description != row.text) contentDescription = row.description
}

/**
 * The encyclopedia's list of sections, laws, articles and results, drawn in Compose.
 *
 * It takes the same [Row] model the rest of the app already builds, so what a row says, what it
 * does and what TalkBack reads are decided in one place. Each row is a single focusable node
 * carrying the whole text: a two-line law row is one stop for a screen reader, not two.
 */
@Composable
fun BrowseList(rows: List<Row>, modifier: Modifier = Modifier) {
    // مفتاح ثابت لكل صف، من نوعه ونصه، فالقايمة ما بتبدأش من الأول كل ما تتغير.
    // A fixed key per row, from its kind and text, so the list does not start over on every change.
    val keys = remember(rows) { rowKeys(rows.map { browseKey(it) }) }
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)
    ) {
        browseRows(rows, keys)
    }
}

/** مفتاح الصف: نوعه الفعلي ونصه. / A row's key: the kind it is drawn as, and its text. */
private fun browseKey(row: Row): String =
    (if (row.isHeader) RowKind.HEADER.name else row.kind.name) + "|" + row.text

/**
 * الصفوف في قائمة موجودة أصلًا: بيستخدمها أي شاشة عندها سطور فوق القائمة عايزة تتمرر معاها.
 */
fun androidx.compose.foundation.lazy.LazyListScope.browseRows(rows: List<Row>, keys: List<String>) {
    itemsIndexed(rows, key = { index, _ -> keys[index] }) { index, row -> BrowseRow(row, index) }
}

/**
 * صف واحد من نفس النوع في أي مكان، سواء كان جوّه LazyColumn أو عمود عادي.
 * One row of the same kind wherever it is drawn, inside a LazyColumn or a plain column.
 */
@Composable
fun BrowseRow(row: Row, index: Int) {
    val c = LocalMaatColors.current
    val kind = if (row.isHeader) RowKind.HEADER else row.kind
    when (kind) {
        RowKind.HEADER -> HeaderRow(row)
        RowKind.SECONDARY -> PlainRow(row, c.textSecondary, minHeight = 48)
        RowKind.PRIMARY, RowKind.ACTION -> BoxedRow(row, if (kind == RowKind.ACTION) c.accent2 else c.text, c)
        RowKind.NAV -> NavRow(row, c, index)
        RowKind.TILE -> TileRow(row, c)
        RowKind.SQUARE -> SquareRow(row, c)
    }
}

/** A section title: larger type with a thin line under it, no box, nothing to press. */@Composable
private fun HeaderRow(row: Row) {
    val c = LocalMaatColors.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp)) {
        Text(
            text = row.text,
            color = c.text,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 12.dp)
                // الوصف بيتقال بس لما يختلف عن النص الظاهر، وإلا كان اسم تاني لنفس السطر أو اسم فاضي.
                // The description is set only when it differs from the visible text; otherwise it is a
                // second name for the same line, or an empty one that silences the title.
                .semantics {
                    heading()
                    describe(row)
                }
        )
        Divider(c.divider)
    }
}

/** A fact or an empty-state sentence: plain text, no box, and never announced as a button. */@Composable
private fun PlainRow(row: Row, color: Color, minHeight: Int) {
    Text(
        text = row.text,
        color = color,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics { describe(row) }
    )
}

/** Something that opens: the card. */
@Composable
private fun BoxedRow(row: Row, color: Color, c: MaatColors) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            text = row.text,
            color = color,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .background(c.card, RoundedCornerShape(14.dp))
                .then(if (row.onClick != null) Modifier.clickable { row.onClick.invoke() } else Modifier)
                .padding(horizontal = 18.dp, vertical = 16.dp)
                .semantics {
                    describe(row)
                    if (row.onClick != null) role = Role.Button
                }
        )
    }
}

/**
 * A list entry: the title in large type, the rest smaller and lighter, a thin line under it and
 * an arrow on the left (the end side in Arabic). One node, one tap target.
 */
@Composable
private fun NavRow(row: Row, c: MaatColors, index: Int) {
    val cut = row.text.indexOf('\n')
    val first = if (cut < 0) row.text else row.text.substring(0, cut)
    val rest = if (cut < 0) "" else row.text.substring(cut + 1)
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp)) {
        ComposeRow(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 4.dp, vertical = 14.dp)
                .testTag("browse_row_$index")
                .then(if (row.onClick != null) Modifier.clickable { row.onClick.invoke() } else Modifier)
                .semantics {
                    describe(row)
                    if (row.onClick != null) role = Role.Button
                }
        ) {
            Column(Modifier.weight(1f)) {
                Text(text = first, color = c.text, fontSize = 22.sp, fontWeight =FontWeight.Bold, lineHeight = 30.sp)
                if (rest.isNotEmpty()) {
                    Text(text = rest, color = c.textSecondary, fontSize = 15.sp, lineHeight =22.sp)
                }
            }
            Icon(
                painter =painterResource(com.maat.legal.util.Rtl.chevron(LocalContext.current)),
                contentDescription = null,
                tint = c.accent2,
                modifier = Modifier.size(28.dp)
            )
        }
        Divider(c.divider)
    }
}
@Composable
private fun Divider(color: Color) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .height(1.dp)
            .background(color.copy(alpha = 0.35f))
    )
}

/**
 * شبكة بطاقات كبيرة بعمودين: البطاقة المربعة بتاخد عمود، وأي صف تاني بياخد العرض كله.
 * A two-column grid of big cards: a square card takes one column, anything else the full width.
 */
@Composable
fun BrowseGrid(rows: List<Row>, modifier: Modifier = Modifier) {
    val c = LocalMaatColors.current
    // Consecutive square cards are paired into one line of two; every other row takes a line of
    // its own. Pairing them here keeps the two-column look with the same row model as the list.
    val lines = ArrayList<List<Row>>()
    var i = 0
    while (i < rows.size) {
        val row = rows[i]
        val kind = if (row.isHeader) RowKind.HEADER else row.kind
        if (kind == RowKind.SQUARE) {
            val next = rows.getOrNull(i + 1)
            val nextKind = next?.let { if (it.isHeader) RowKind.HEADER else it.kind }
            if (next != null && nextKind == RowKind.SQUARE) {
                lines += listOf(row, next)
                i += 2
            } else {
                lines += listOf(row)
                i += 1
            }
        } else {
            lines += listOf(row)
            i += 1
        }
    }
    // مفتاح ثابت لكل سطر، من صفوفه، فالشبكة ما بتبدأش من الأول كل ما تتغير.
    // A fixed key per line, from the rows it carries, so the grid does not start over on every change.
    val keys = remember(lines) { rowKeys(lines.map { line -> line.joinToString("|") { browseKey(it) } }) }
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)
    ) {
        itemsIndexed(lines, key = { index, _ -> keys[index] }) { index, line ->
            val first = line[0]
            val kind = if (first.isHeader) RowKind.HEADER else first.kind
            when (kind) {
                RowKind.SQUARE -> ComposeRow(Modifier.fillMaxWidth()) {
                    line.forEach { square ->
                        Box(Modifier.weight(1f)) { SquareRow(square, c) }
                    }
                    // A lone square keeps half the width so the grid still reads as two columns.
                    if (line.size == 1) Box(Modifier.weight(1f)) { }
                }
                RowKind.HEADER -> HeaderRow(first)
                RowKind.SECONDARY -> PlainRow(first, c.textSecondary, minHeight = 48)
                RowKind.NAV -> NavRow(first, c, index)
                RowKind.TILE -> TileRow(first, c)
                else -> BoxedRow(first, c.text, c)
            }
        }
    }
}

/** A tile: the title in large type, the rest lighter, the mark on the end side. */@Composable
private fun TileRow(row: Row, c: MaatColors) {
    val cut = row.text.indexOf('\n')
    val first = if (cut < 0) row.text else row.text.substring(0, cut)
    val rest = if (cut < 0) "" else row.text.substring(cut + 1)
    ComposeRow(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 5.dp)
            .heightIn(min = 64.dp)
            .background(c.card, RoundedCornerShape(14.dp))
            .then(if (row.onClick != null) Modifier.clickable { row.onClick.invoke() } else Modifier)
            .padding(horizontal = 18.dp, vertical = 16.dp)
            .semantics {
                describe(row)
                if (row.onClick != null) role = Role.Button
            }
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = first, color = c.text, fontSize = 20.sp, lineHeight = 28.sp)
            if (rest.isNotEmpty()) Text(text = rest, color = c.textSecondary, fontSize =15.sp, lineHeight = 22.sp)
        }
        if (row.icon != 0) {
            Icon(
                painter = painterResource(row.icon),
                contentDescription = null,
                tint = c.accent2,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

/** A big square card: the title centred in large type, the mark underneath. One stop, one name. */
@Composable
private fun SquareRow(row: Row, c: MaatColors) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 168.dp)
            .padding(6.dp)
            .background(c.card, RoundedCornerShape(14.dp))
            .then(if (row.onClick != null) Modifier.clickable { row.onClick.invoke() } else Modifier)
            .padding(14.dp)
            .semantics {
                describe(row)
                if (row.onClick != null) role = Role.Button
            }
    ) {
        Text(
            text = row.text,
            color = c.text,
            fontSize = 21.sp,
            lineHeight = 29.sp,
            textAlign = TextAlign.Center,
            maxLines = 4
        )
        if (row.icon != 0) {
            Icon(
                painter = painterResource(row.icon),
                contentDescription = null,
                tint = c.accent2,
                modifier = Modifier.padding(top = 8.dp).size(36.dp)
            )
        }
    }
}
