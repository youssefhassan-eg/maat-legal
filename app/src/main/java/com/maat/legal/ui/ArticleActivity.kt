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

    /**
     * أجزاء المادة اللي الشاشة بترسمها، محسوبة بره الخيط الرئيسي مرة واحدة ومحفوظة. قبل كده
     * كانت بتتحسب وقت القراءة، فكانت بتقرا قاعدة البيانات على الخيط الرئيسي.
     *
     * The article parts the screen draws, worked out off the main thread once and kept. They used to
     * be computed on read, which read the database on the main thread.
     */
    internal var renderedParts: List<String> = emptyList()
        private set
    private var parts: List<ArticleActions.ArticlePart> = emptyList()

    /** صح لما المادة وحالة التفضيل يوصلوا من قاعدة البيانات. / True once the article and its favourite state are in. */
    internal var loaded: Boolean = false
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val lawId = intent.getStringExtra(EXTRA_LAW_ID).orEmpty()
        val number = intent.getStringExtra(EXTRA_ARTICLE_NUMBER).orEmpty()
        // قراءة المادة وحالة التفضيل من قاعدة البيانات بتحصل بره الخيط الرئيسي، والشاشة بتتفضل
        // فاضية لحظة وبعدين تترسم. قبل كده كانت القراءتين على الخيط الرئيسي.
        // Reading the article and its favourite state happens off the main thread; the screen stays
        // empty for a moment and then draws. Both reads used to sit on the main thread.
        com.maat.legal.util.AppExecutors.diskIO.execute {
            val db = LegalDatabaseHelper.getInstance(this)
            val found = runCatching { com.maat.legal.data.Db.content(this).getArticleByNumber(lawId, number) }.getOrNull()
            val isFavorite = found?.let {
                runCatching { db.isFavorite(it.lawId, it.articleNumber) }.getOrDefault(false)
            } ?: false
            // أجزاء المادة (الملاحظة، الحالة، النص، الهوامش، التعديل، المصدر، التنبيه، رابط الجريدة)
            // بتتحسب هنا بره الخيط الرئيسي، والشاشة بترسمها زي ما هي.
            // The article parts (note, status, text, footnotes, amendment, provenance, disclaimer,
            // gazette link) are worked out here off the main thread, and the screen draws them as is.
            val builtParts = found?.let { runCatching { ArticleActions.articleParts(this, it) }.getOrDefault(emptyList()) }
                ?: emptyList()
            com.maat.legal.util.AppExecutors.main {
                if (isFinishing || isDestroyed) return@main
                if (found == null) {
                    Toast.makeText(this, R.string.article_open_failed, Toast.LENGTH_LONG).show()
                    finish()
                    return@main
                }
                article = found
                title = found.displayNumber
                favorite.value = isFavorite
                parts = builtParts
                renderedParts = builtParts.map { it.text }
                setContentView(ComposeView(this).apply {
                    setContent {
                        MaatTheme {
                            ArticleScreen(
                                context = this@ArticleActivity,
                                article = found,
                                parts = parts,
                                isFavorite = favorite.value,
                                onFavorite = { toggleFavorite() },
                                onMore = { ArticleActions.showSheet(this@ArticleActivity, found) }
                            )
                        }
                    }
                })
                loaded = true
            }
        }
    }

    /** التفضيل بيتكتب في قاعدة البيانات بره الخيط الرئيسي، والشاشة بتتحدث لما يرجع. */
    /** The favourite is written to the database off the main thread, and the screen updates on return. */
    private fun toggleFavorite() {
        val a = article ?: return
        com.maat.legal.util.AppExecutors.diskIO.execute {
            val db = LegalDatabaseHelper.getInstance(this)
            val added = runCatching { db.toggleFavorite(a.lawId, a.articleNumber) }.getOrDefault(favorite.value)
            com.maat.legal.util.AppExecutors.main {
                if (isFinishing || isDestroyed) return@main
                Toast.makeText(this, if (added) R.string.favorite_added else R.string.favorite_removed, Toast.LENGTH_SHORT).show()
                favorite.value = added
                ArticleActions.onFavoriteChanged?.invoke()
            }
        }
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
