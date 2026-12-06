package com.maat.legal.ui.compose

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.model.LawArticle
import com.maat.legal.ui.ArticleActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One article, full screen: the heading, then every part of the article as its own readable
 * sentence in the order the reader already gets — the reader's own note, the status, the text,
 * the footnotes, the amendment, where the text came from, the disclaimer, then the gazette link.
 * Nothing is merged into one blob, so TalkBack stops on each part by itself.
 */
@Composable
fun ArticleScreen(
    context: Context,
    article: LawArticle,
    isFavorite: Boolean,
    onFavorite: () -> Unit,
    onMore: () -> Unit
) {
    val c = LocalMaatColors.current
    // أجزاء المادة بتتقرا من قاعدة البيانات بره الخيط الرئيسي، والشاشة بترسم أول ما توصل.
    // The article parts are read from the database off the main thread, and the screen draws when
    // they arrive.
    var parts by remember(article.lawId, article.articleNumber) {
        mutableStateOf<List<ArticleActions.ArticlePart>>(emptyList())
    }
    LaunchedEffect(article.lawId, article.articleNumber) {
        parts = withContext(Dispatchers.IO) { ArticleActions.articleParts(context, article) }
    }
    val gazetteDesc = stringResource(R.string.gazette_link_desc)
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom =16.dp)
        ) {
            item {
                Text(
                    text = "${article.lawTitle} - ${article.displayNumber}",
                    color = c.text,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 30.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                        .semantics { heading(); contentDescription = "${article.lawTitle} -${article.displayNumber}" }
                )
            }
            items(parts) { part ->
                if (part.tag == "gazette_link") {
                    Text(
                        text = part.text,
                        color = c.accent2,
                        fontSize = 18.sp,
                        lineHeight = 28.sp,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable(role = Role.Button) { ArticleActions.openGazette(context, article.lawSourceUrl) }
                            .padding(vertical = 8.dp)
                            .semantics { contentDescription = gazetteDesc }
                    )
                } else {
                    Text(
                        text = part.text,
                        color = c.text,
                        fontSize = 18.sp,
                        lineHeight = 28.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(vertical = 8.dp)
                            .semantics { contentDescription = part.text }
                    )
                }
            }
        }
        TextButton(onClick = onMore, modifier = Modifier.fillMaxWidth()) {
            Text(text = stringResource(R.string.more_actions), fontSize = 16.sp)
        }
        // One way out of this screen: the arrow in the top bar. No second close button here.
        Button(
            onClick = onFavorite,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, bottom = 12.dp)
                .heightIn(min = 56.dp)
        ) {
            Text(text = stringResource(if (isFavorite) R.string.remove_favorite else R.string.add_favorite), fontSize = 16.sp)
        }
    }
}
