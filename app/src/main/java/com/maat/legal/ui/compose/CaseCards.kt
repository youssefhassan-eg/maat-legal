package com.maat.legal.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.ui.Row as RowModel

/**
 * السوابق القضائية زي الملف: بطاقات رأسية، كل بطاقة سابقة واحدة، فيها أيقونة الميزان في اليمين،
 * وعنوان المبدأ بخط عريض، وتحته سطر صغير بالمحكمة ورقم الطعن والسنة والجلسة. الضغط بيفتح الورقة.
 *
 * The case law list as the design file has it: vertical cards, one case each, with the scales mark
 * on the right, the principle in bold and a small line under it with the court, the appeal number,
 * the year and the session. Tapping a card opens the sheet.
 */
@Composable
fun CaseCards(rows: List<RowModel>, modifier: Modifier = Modifier) {
    val c = LocalMaatColors.current
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom =24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(rows) { row ->
            val cut = row.text.indexOf('\n')
            val title = if (cut < 0) row.text else row.text.substring(0, cut)
            val rest = if (cut < 0) "" else row.text.substring(cut + 1)
            if (row.onClick == null) {
                Text(
                    text = row.text,
                    color = c.textSecondary,
                    fontSize = 16.sp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical =10.dp)
                )
            } else {
                MaatCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { row.onClick.invoke() }
                        .semantics {
                            contentDescription = row.description
                            role = Role.Button
                        }
                ) {
                    // شوية مسافة زيادة من حرف البطاقة عشان طرف الميزان ميتقطعش.
                    // A little more room from the card edge so the scales mark is never clipped.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 6.dp, end = 2.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_gavel),
                            contentDescription = null,
                            tint = c.accent2,
                            modifier = Modifier.size(26.dp)
                        )
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(title, color = c.text, fontSize = 17.sp, fontWeight =FontWeight.Bold)
                            if (rest.isNotEmpty()) {
                                Text(rest, color = c.textSecondary, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
