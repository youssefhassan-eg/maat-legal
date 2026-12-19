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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.model.LawArticle
import com.maat.legal.util.TextLocale
import com.maat.legal.ui.ArticleActions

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
    parts: List<ArticleActions.ArticlePart>,
    isFavorite: Boolean,
    onFavorite: () -> Unit,
    onMore: () -> Unit
) {
    val c = LocalMaatColors.current
    // أجزاء المادة بتيجي جاهزة من الشاشة اللي قرأتها بره الخيط الرئيسي، فمفيش أي قراءة لقاعدة
    // البيانات وقت الرسم.
    // The article parts arrive ready from the screen that read them off the main thread, so nothing
    // touches the database while drawing.
    val gazetteDesc = stringResource(R.string.gazette_link_desc)
    // حالة المفضلة بتتقال كوصف حالة على الزرار، مش توست بيطير: اللي بيقرا بالودن يقدر يسأل الزرار
    // هو فيه إيه في أي وقت، ومش لازم يمسك لحظة الإعلان.
    // The favourite state is spoken as a state description on the button, not a toast that flies away:
    // a reader can ask the button what it holds at any time instead of catching the announcement.
    val favouriteState = stringResource(if (isFavorite) R.string.favorite_added else R.string.favorite_removed)
    // مفتاح ثابت لكل جزء، من وسمه، فالليستة ما بتبدأش من الأول كل ما المادة تتغير.
    // A fixed key per part, from its tag, so the list does not start over when the article changes.
    val keys = remember(parts) { rowKeys(parts.map { it.tag }) }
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
                        // العنوان بيتقرا كعنوان، ونصه هو اسمه: مفيش وصف تاني بيتكرر مكانه.
                        // The title is read as a heading, and its text is its name: no second description
                        // repeats it.
                        .semantics { heading() }
                )
            }
            itemsIndexed(parts, key = { index, _ -> keys[index] }) { _, part ->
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
                    // الوثيقة الإنجليزية بتتقرا بصوت إنجليزي، والنص العربي بيفضل على لغة الجهاز.
                    // An English document is read with an English voice; Arabic text keeps the device language.
                    val locale = remember(part.text) { TextLocale.forText(part.text) }
                    val body = remember(part.text, locale) {
                        if (locale == null) AnnotatedString(part.text)
                        else AnnotatedString(
                            part.text,
                            spanStyles = listOf(
                                AnnotatedString.Range(
                                    SpanStyle(
                                        localeList = androidx.compose.ui.text.intl.LocaleList(
                                            androidx.compose.ui.text.intl.Locale(locale.toLanguageTag())
                                        )
                                    ),
                                    0,
                                    part.text.length
                                )
                            )
                        )
                    }
                    Text(
                        text = body,
                        color = c.text,
                        fontSize = 18.sp,
                        lineHeight = 28.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(vertical = 8.dp)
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
                .semantics { stateDescription = favouriteState }
        ) {
            Text(text = stringResource(if (isFavorite) R.string.remove_favorite else R.string.add_favorite), fontSize = 16.sp)
        }
    }
}
