package com.maat.legal.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.maat.legal.R
import com.maat.legal.data.LegalDatabaseHelper
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import com.maat.legal.model.LawArticle
import com.maat.legal.ui.compose.ArticleScreen
import com.maat.legal.ui.compose.MaatTheme

/**
 * One article, full screen. The text is read in place with nothing covering it, and the two
 * actions a reader actually uses sit at the bottom where a thumb and TalkBack both reach them.
 */
class ArticleActivity : BaseActivity() {

    private var article: LawArticle? = null
    /** Whether this article is in the reader's favorites; the button follows it. */
    private val favorite = mutableStateOf(false)

    /** للاختبارات: أجزاء المادة اللي الشاشة بترسمها، عشان الاختبار يقرا اللي بيتعرض مش الـviews. */
    /** For tests: the article parts the screen draws, so a test reads what is shown, not the views. */
    val renderedParts: List<String>
        get() = article?.let { ArticleActions.articleParts(this, it).map { p -> p.text } }.orEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val lawId = intent.getStringExtra(EXTRA_LAW_ID).orEmpty()
        val number = intent.getStringExtra(EXTRA_ARTICLE_NUMBER).orEmpty()
        val a = LegalDatabaseHelper.getInstance(this).getArticleByNumber(lawId, number)
        if (a == null) {
            Toast.makeText(this, R.string.article_open_failed, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        article = a
        title = a.displayNumber
        favorite.value = LegalDatabaseHelper.getInstance(this).isFavorite(a.lawId, a.articleNumber)
        setContentView(ComposeView(this).apply {
            setContent {
                MaatTheme {
                    ArticleScreen(
                        context = this@ArticleActivity,
                        article = a,
                        isFavorite = favorite.value,
                        onFavorite = { toggleFavorite() },
                        onMore = { ArticleActions.showSheet(this@ArticleActivity, a) }
                    )
                }
            }
        })
    }

    private fun toggleFavorite() {
        val a = article ?: return
        val db = LegalDatabaseHelper.getInstance(this)
        val added = db.toggleFavorite(a.lawId, a.articleNumber)
        Toast.makeText(this, if (added) R.string.favorite_added else R.string.favorite_removed, Toast.LENGTH_SHORT).show()
        favorite.value = added
        ArticleActions.onFavoriteChanged?.invoke()
    }

    companion object {
        private const val EXTRA_LAW_ID = "law_id"
        private const val EXTRA_ARTICLE_NUMBER = "article_number"

        fun intent(context: Context, article: LawArticle): Intent =
            Intent(context, ArticleActivity::class.java)
                .putExtra(EXTRA_LAW_ID, article.lawId)
                .putExtra(EXTRA_ARTICLE_NUMBER, article.articleNumber)
    }
}
