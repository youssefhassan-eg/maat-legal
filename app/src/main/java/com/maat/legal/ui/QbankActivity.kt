package com.maat.legal.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import android.widget.Toast
import com.maat.legal.R
import com.maat.legal.ui.compose.QbankRow
import com.maat.legal.ui.compose.QbankScreen
import com.maat.legal.ui.compose.QbankUiState
import com.maat.legal.ui.compose.inForceFirst
import com.maat.legal.util.toArabicDigits
import com.maat.legal.util.SmartSearch
import com.maat.legal.util.QbankIndex

/**
 * بنك الأسئلة كواجهة: بيبحث في فهرس بنك الأسئلة المشترك (`QbankIndex`، ٨٣٠٩ سؤال من
 * `assets/search/qbank_index.json`) وبيعرض النتيجة، وكل نتيجة بتفتح المادة اللي السؤال بيشير لها.
 * الفهرس نفسه مش محتوى قانوني، فالشاشة دي مش بتضيف نص ولا اختيارات — بتوصل للي موجود.
 */
class QbankActivity : BaseActivity() {

    /** صاحب نص البحث، عشان يفضل موجود لو الشاشة اتعادت. / Owner of the search text so it survives a rebuild. */
    private val search: QbankSearchViewModel by viewModels()

    /**
     * كل سؤال في الفهرس، من نفس النسخة اللي بحث المواد بيستخدمها: مفيش قراية ولا تفكيك تاني للملف.
     * Every question in the index, from the same copy the article search uses: no new read or parse
     * of the file.
     */
    private var entries: List<QbankIndex.Entry> = emptyList()

    /** عنوان كل قانون بالمعرّف، من قاعدة البيانات، عشان النتيجة تقول اسم القانون. */
    private var titles: Map<String, String> = emptyMap()

    /**
     * معرّفات القوانين اللي لسه ما بدأش سريانها، عشان صف السؤال يقول كده ويجي بعد أسئلة النافذ.
     * Ids of the laws that have not started yet, so the row says so and comes after the live laws.
     */
    private var notInForce: Set<String> = emptySet()

    /** معرّفات القوانين اللي عليها تنبيه (حالة أو نص مش مقابَل)، عشان اللافتة تطلع على الصف. */
    /** Ids of the laws carrying a warning, so their rows carry the badge. */
    private var warned: Set<String> = emptySet()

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
        // نص البحث اللي اتكتب قبل إعادة الشاشة بيرجع زي ما كان.
        // The search text typed before the screen was rebuilt comes back as it was.
        uiState.query = search.query
        actions = Actions()
        // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: backdrop, bar and content in a single composition.
        setScreenContent { QbankScreen(uiState, actions) }
        render(uiState.query)
        // الفهرس وأسماء القوانين بيتقروا بره الخيط الرئيسي، والشاشة بتترسم فاضية وبعدين تتملى.
        // The index and the law titles are read off the main thread; the screen draws empty first
        // and fills in when the work is back.
        com.maat.legal.util.AppExecutors.diskIO.execute {
            val loadedEntries = loadEntries()
            // getAllLaws بيقرا status_warn مع كل قانون؛ getLaws بيرجّع الأسماء بس من غير حالة القانون،
            // فمينفعش نستنتج منها إن القانون نافذ ولا لأ.
            // getAllLaws reads status_warn with each law; getLaws returns names only and carries no
            // state, so it cannot say whether a law is in force.
            val loadedLaws = runCatching {
                com.maat.legal.data.Db.content(this).getAllLaws()
            }.getOrDefault(emptyList())
            com.maat.legal.util.AppExecutors.main {
                entries = loadedEntries
                titles = loadedLaws.associate { it.lawId to it.lawTitle }
                notInForce = loadedLaws.filter { !it.inForce }.map { it.lawId }.toSet()
                warned = loadedLaws.filter { it.statusWarn }.map { it.lawId }.toSet()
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
     * البحث: بنفس تطبيع وتجذيع البحث العادي، وبمطابقة نص كلمات الاستعلام (سميرة، ١١ ديسمبر، البند ٩)
     * — الصيغة الطبيعية للسؤال بقت توصل لسؤالها بدل ما الشاشة ترفضها.
     * Search: the ordinary search's normalization and stemming, and half the query's words match
     * (Samira, 11 December, item 9) — a question asked naturally now reaches its question instead of
     * being turned away.
     */
    private fun render(query: String) {
        val found = com.maat.legal.util.QbankSearch.rank(entries, query) { it.terms }
        if (query.isNotBlank() && SmartSearch.terms(query).isNotEmpty() && found.isEmpty()) {
            // مفيش سؤال بالصيغة دي: الشاشة بتعرض سطر بيفتح البحث في المواد بنفس السؤال، فالسؤال
            // بياخد إجابة من نفس المحرك اللي في الرئيسية بدل «مفيش سؤال مطابق».
            // No question in that wording: the screen shows one row that opens the article search
            // with the same question, so it gets an answer from the engine the home page uses
            // instead of "no matching question".
            val line = getString(R.string.qbank_search_instead, query.trim())
            rows = listOf(
                QbankRow(question = line, lawId = "", number = "", lawTitle = "", searchInstead = true)
            )
            uiState.rows = rows
            uiState.countLine = ""
            return
        }
        rows = inForceFirst(
            found.map { e ->
                QbankRow(
                    question = e.question,
                    lawId = e.lawId,
                    number = e.number,
                    lawTitle = titles[e.lawId].orEmpty().ifBlank { e.lawId },
                    explanation = e.explanation,
                    lawInForce = e.lawId !in notInForce,
                    lawWarn = e.lawId in warned
                )
            }
        ).take(MAX_ROWS)
        uiState.rows = rows
        uiState.countLine = getString(
            R.string.qbank_count,
            rows.size.toArabicDigits(),
            found.size.toArabicDigits()
        )
    }

    private inner class Actions : com.maat.legal.ui.compose.QbankActions {
        override fun onQueryChange(text: String) {
            search.setQuery(text)
            uiState.query = text
            render(text)
        }

        override fun onOpen(row: QbankRow) {
            // سطر «ابحث في المواد»: نفس السؤال بيتفتح على محرك البحث في الرئيسية، والنتايج هي اللي
            // بتظهر. / The "search the articles" row: the same question opens on the home search
            // engine, and the results are what shows.
            if (row.searchInstead) {
                startActivity(
                    Intent(this@QbankActivity, com.maat.legal.MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        .putExtra(com.maat.legal.MainActivity.EXTRA_SEARCH_QUERY, uiState.query)
                )
                return
            }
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
