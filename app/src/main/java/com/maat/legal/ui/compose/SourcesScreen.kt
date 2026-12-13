package com.maat.legal.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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
 * سطر في صفحة المصادر: اسم القانون وأداته، وعدد مواده، ورابط مصدره.
 * One row of the sources page: the law's name and instrument, its article count, and its source link.
 */
data class SourceRow(
    val title: String,
    val tool: String,
    val articles: String,
    val sourceUrl: String,
    val official: Boolean,
    val checked: String
)

/**
 * صفحة المصادر: كل مصدر اتحصل منه محتوى ماعت في مكان واحد، باسمه ورابطه، بدل ما يتكرر في كل شاشة.
 * القارئ بيسمع اسم القانون، وتحته «عدد المواد»، وتحته سطر الرابط اللي بيفتحه في المتصفح.
 */
@Composable
fun SourcesScreen(rows: List<SourceRow>, onOpen: (String) -> Unit) {
    val c = LocalMaatColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.sources_intro),
                color = c.textSecondary,
                fontSize = 15.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .semantics { heading() }
            )
        }
        // قسم الأحكام: نفس السطر الحرفي اللي في «حول التطبيق»، وتحته الرابط كعنصر لوحده.
        // The rulings section: the same exact line as on "About", with the link under it as its own element.
        item {
            Text(
                text = stringResource(R.string.sources_cases_h),
                color = c.heading,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .semantics { heading() }
            )
            Text(
                text = stringResource(R.string.rulings_source_line),
                color = c.text,
                fontSize = 16.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            )
            val rulingsUrl = stringResource(R.string.rulings_site_url)
            val rulingsDesc = stringResource(R.string.rulings_site_desc)
            Text(
                text = rulingsUrl,
                color = c.heading,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 6.dp)
                    .testTag("sources_rulings_link")
                    .clickable { onOpen(rulingsUrl) }
                    // وصف الرابط على نفس العنصر اللي بيتضغط، مش على عنصر جواه: قارئ الشاشة لازم
                    // يلاقي الاسم والزرار في وقفة واحدة.
                    // The link's description sits on the pressable node itself, not on a node inside
                    // it: the screen reader has to find the name and the button in one stop.
                    .semantics(mergeDescendants = true) {
                        contentDescription = rulingsDesc
                        role = Role.Button
                    }
            )
        }
        items(rows) { row ->
            val openLine = stringResource(R.string.sources_open_desc, row.title)
            MaatCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(row.sourceUrl) }
                    .semantics {
                        contentDescription = openLine
                        role = Role.Button
                    }
            ) {
                Text(row.title, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                if (row.tool.isNotBlank() && row.tool != row.title) {
                    Text(row.tool, color = c.textSecondary, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
                }
                // النصوص بتتحسب هنا قبل الجمع، لأن stringResource بيتنادى جوه كومبوز فقط.
                // The strings are resolved here before joining, because stringResource is only callable in composables.
                val articlesLine = if (row.articles.isNotBlank() && row.articles != "—") {
                    stringResource(R.string.sources_articles, row.articles)
                } else ""
                val officialLine = stringResource(if (row.official) R.string.sources_official else R.string.sources_unofficial)
                val meta = if (articlesLine.isEmpty()) officialLine else articlesLine + " · " + officialLine
                Text(meta, color = c.textSecondary, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                Text(
                    text = stringResource(R.string.sources_link_row),
                    color = c.heading,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
        item {
            Text(
                text = stringResource(R.string.sources_footer),
                color = c.textSecondary,
                fontSize = 14.sp,
                modifier = Modifier.padding(top = 10.dp)
            )
        }
    }
}
