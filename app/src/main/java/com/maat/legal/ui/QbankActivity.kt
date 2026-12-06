package com.maat.legal.ui

import android.os.Bundle
import android.widget.Toast
import androidx.compose.ui.platform.ComposeView
import com.maat.legal.R
import com.maat.legal.data.LegalDatabaseHelper
import com.maat.legal.ui.compose.MaatTheme
import com.maat.legal.ui.compose.QbankRow
import com.maat.legal.ui.compose.QbankScreen
import com.maat.legal.ui.compose.QbankUiState
import com.maat.legal.util.toArabicDigits
import com.maat.legal.util.SmartSearch
import org.json.JSONObject

/**
 * بنك الأسئلة كواجهة: بيقرا `assets/search/qbank_index.json` (٧٨٧٤ سؤال) وبيعرض بحث فيه، وكل
 * نتيجة بتفتح المادة اللي السؤال بيشير لها. الفهرس نفسه مش محتوى قانوني، فالشاشة دي مش بتضيف
 * نص ولا اختيارات — بتوصل للي موجود.
 *
 * The question bank as a screen: it reads `assets/search/qbank_index.json` (7,874 questions) and
 * searches it; every result opens the article the question points at. The index holds no legal text
 * of its own, so this screen adds neither text nor options: it leads to what is already there.
 */
class QbankActivity : BaseActivity() {

    private class Entry(val question: String, val terms: Set<String>, val lawId: String, val number: String)

    /** كل سؤال في الفهرس، مرة واحدة عند فتح الشاشة. / Every question in the index, read once when the screen opens. */
    private var entries: List<Entry> = emptyList()

    /** عنوان كل قانون بالمعرّف، من قاعدة البيانات، عشان النتيجة تقول اسم القانون. */
    /** Each law's title by id, from the database, so a result can name the law. */
    private var titles: Map<String, String> = emptyMap()

    /** الصفوف اللي الشاشة بترسمها الآن. / The rows the screen is drawing now. */
    internal var rows: List<QbankRow> = emptyList()
        private set

    /** صح لما الفهرس والأسماء يبقوا جاهزين. / True once the index and the titles are in. */
    internal var loaded: Boolean = false
        private set

    internal lateinit var uiState: QbankUiState
    internal lateinit var actions: com.maat.legal.ui.compose.QbankActions

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.qbank_title)
        uiState = QbankUiState(
            heading = getString(R.string.qbank_title),
            intro = getString(R.string.qbank_intro),
            hint = getString(R.string.qbank_search_hint),
            fieldHint = getString(R.string.qbank_field_hint),
            countLine = "",
            emptyLine = getString(R.string.qbank_empty)
        )
        actions = Actions()
        setContentView(ComposeView(this).also { view ->
            view.setContent { MaatTheme { QbankScreen(uiState, actions) } }
        })
        render("")
        // الفهرس وأسماء القوانين بيتقروا بره الخيط الرئيسي، والشاشة بتترسم فاضية وبعدين تتملى.
        // The index and the law titles are read off the main thread; the screen draws empty first
        // and fills in when the work is back.
        com.maat.legal.util.AppExecutors.diskIO.execute {
            val loadedEntries = loadEntries()
            val loadedTitles = runCatching {
                LegalDatabaseHelper.getInstance(this).getLaws().associate { it.lawId to it.lawTitle }
            }.getOrDefault(emptyMap())
            com.maat.legal.util.AppExecutors.main {
                entries = loadedEntries
                titles = loadedTitles
                render(uiState.query)
                loaded = true
            }
        }
    }

    /** الفهرس زي ما هو في الملف، ولو الملف مكسور الشاشة بتفضل فاضية مش بتقع. */
    /** The index as the file has it; a broken file leaves the screen empty, never crashing. */
    private fun loadEntries(): List<Entry> {
        val text = runCatching {
            assets.open("search/qbank_index.json").bufferedReader().use { it.readText() }
        }.getOrNull() ?: return emptyList()
        return runCatching {
            val arr = JSONObject(text).getJSONArray("entries")
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val q = o.optString("q").trim()
                val law = o.optString("l").trim()
                val n = o.optString("n").trim()
                if (q.isEmpty() || law.isEmpty()) return@mapNotNull null
                Entry(q, (SmartSearch.terms(q) + SmartSearch.terms(o.optString("k"))).toSet(), law, n)
            }
        }.getOrDefault(emptyList())
    }

    /**
     * البحث: كل كلمات الاستعلام لازم تكون في السؤال، وبنفس تطبيع وتجذيع البحث العادي.
     * Search: every word of the query must appear in the question, using the ordinary search's
     * normalization and stemming.
     */
    private fun render(query: String) {
        val words = SmartSearch.terms(query).distinct()
        val found = if (words.isEmpty()) emptyList() else entries.filter { e -> words.all { it in e.terms } }
        rows = found.take(MAX_ROWS).map { e ->
            QbankRow(
                question = e.question,
                lawId = e.lawId,
                number = e.number,
                lawTitle = titles[e.lawId].orEmpty().ifBlank { e.lawId }
            )
        }
        uiState.rows = rows
        uiState.countLine = getString(
            R.string.qbank_count,
            rows.size.toArabicDigits(),
            found.size.toArabicDigits()
        )
    }

    private inner class Actions : com.maat.legal.ui.compose.QbankActions {
        override fun onQueryChange(text: String) {
            uiState.query = text
            render(text)
        }

        override fun onOpen(row: QbankRow) {
            // المادة بتتقرا من قاعدة البيانات بره الخيط الرئيسي، والشاشة بتفتح لما توصل.
            // The article is read from the database off the main thread, and the screen opens when
            // it arrives.
            com.maat.legal.util.AppExecutors.diskIO.execute {
                val article = runCatching {
                    LegalDatabaseHelper.getInstance(this@QbankActivity).getArticleByNumber(row.lawId, row.number)
                }.getOrNull()
                com.maat.legal.util.AppExecutors.main {
                    if (isFinishing || isDestroyed) return@main
                    if (article == null) {
                        Toast.makeText(this@QbankActivity, R.string.qbank_article_missing, Toast.LENGTH_SHORT).show()
                        return@main
                    }
                    startActivity(ArticleActivity.intent(this@QbankActivity, article))
                }
            }
        }
    }

    private companion object {
        /** أقصى عدد نتايج على الشاشة، عشان القائمة تفضل سريعة مع قارئ الشاشة. */
        /** The most results on screen, so the list stays quick with a screen reader. */
        const val MAX_ROWS = 200
    }
}
