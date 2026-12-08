package com.maat.legal.ui

import android.os.Bundle
import android.widget.Toast
import com.maat.legal.R
import com.maat.legal.ui.compose.QbankRow
import com.maat.legal.ui.compose.QbankScreen
import com.maat.legal.ui.compose.QbankUiState
import com.maat.legal.util.toArabicDigits
import com.maat.legal.util.SmartSearch
import com.maat.legal.util.QbankIndex

/**
 * بنك الأسئلة كواجهة: بيبحث في فهرس بنك الأسئلة المشترك (`QbankIndex`، ٧٨٧٤ سؤال من
 * `assets/search/qbank_index.json`) وبيعرض النتيجة، وكل نتيجة بتفتح المادة اللي السؤال بيشير لها.
 * الفهرس نفسه مش محتوى قانوني، فالشاشة دي مش بتضيف نص ولا اختيارات — بتوصل للي موجود.
 */
class QbankActivity : BaseActivity() {

    /**
     * كل سؤال في الفهرس، من نفس النسخة اللي بحث المواد بيستخدمها: مفيش قراية ولا تفكيك تاني للملف.
     * Every question in the index, from the same copy the article search uses: no new read or parse
     * of the file.
     */
    private var entries: List<QbankIndex.Entry> = emptyList()

    /** عنوان كل قانون بالمعرّف، من قاعدة البيانات، عشان النتيجة تقول اسم القانون. */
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
            emptyLine = getString(R.string.qbank_empty),
            explanationLabel = getString(R.string.qbank_explanation_label)
        )
        actions = Actions()
        // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: backdrop, bar and content in a single composition.
        setScreenContent { QbankScreen(uiState, actions) }
        render("")
        // الفهرس وأسماء القوانين بيتقروا بره الخيط الرئيسي، والشاشة بتترسم فاضية وبعدين تتملى.
        // The index and the law titles are read off the main thread; the screen draws empty first
        // and fills in when the work is back.
        com.maat.legal.util.AppExecutors.diskIO.execute {
            val loadedEntries = loadEntries()
            val loadedTitles = runCatching {
                com.maat.legal.data.Db.content(this).getLaws().associate { it.lawId to it.lawTitle }
            }.getOrDefault(emptyMap())
            com.maat.legal.util.AppExecutors.main {
                entries = loadedEntries
                titles = loadedTitles
                render(uiState.query)
                loaded = true
            }
        }
    }

    /**
     * الأسئلة من الفهرس المشترك اللي بحث المواد بيستخدمه، والصفوف الناقصة (سؤال فاضي أو قانون فاضي)
     * بتتشال زي الأول.
     */
    private fun loadEntries(): List<QbankIndex.Entry> =
        QbankIndex.entries(this).filter { it.question.isNotEmpty() && it.lawId.isNotEmpty() }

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
                lawTitle = titles[e.lawId].orEmpty().ifBlank { e.lawId },
                explanation = e.explanation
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
                    com.maat.legal.data.Db.content(this@QbankActivity).getArticleByNumber(row.lawId, row.number)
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
        const val MAX_ROWS = 200
    }
}
