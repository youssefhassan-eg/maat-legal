package com.maat.legal

import android.content.Context
import android.content.Intent
import android.view.inputmethod.InputMethodManager
import com.maat.legal.model.LawArticle
import com.maat.legal.ui.ArticleActions
import com.maat.legal.ui.DefinitionActivity
import com.maat.legal.ui.LessonActivity
import com.maat.legal.ui.compose.HomeRow
import com.maat.legal.util.ArticleReference
import com.maat.legal.util.DefinitionSearch
import com.maat.legal.util.SmartSearch
import com.maat.legal.util.toArabicDigits

/**
 * البحث الواحد اللي في الرئيسية: تشغيله، وتحويل نتيجته لصفوف تحت الخانة، وترتيبها، وسطر المادة.
 * دي نفس الدوال اللي كانت جوه MainActivity، مكانها اتغيّر وبس.
 *
 * The one search on the home page: running it, turning its result into rows under the box, ordering
 * them, and one article's row. Same functions, only their home changed.
 */

/** Runs the one search on the home page itself: nothing opens, the results come under the box. */
internal fun MainActivity.runSearch() {
    val q = query.trim()
    (getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
        ?.hideSoftInputFromWindow(binding.homeContent.windowToken, 0)
    if (q.isEmpty()) {
        rows = emptyList()
        statusText = getString(R.string.smart_enter_query)
        return
    }
    val id = ++requestId
    searching = true
    statusText = getString(R.string.smart_searching)
    val ctx = applicationContext
    com.maat.legal.util.AppExecutors.diskIO.execute {
        val defs = com.maat.legal.util.SearchIndex.definitions(ctx)
        val isDefinition = defs.isDefinitionQuestion(q)
        val answer = if (isDefinition) defs.find(q, 1) else emptyList()
        val hits = try {
            // The corpus is read back from SQLite and indexed once per visit, not once per
            // search. Reading all 4,799 articles on every press was the heaviest thing the
            // app did, and it threw away work it had already done.
            // الفهرس بيتعمل مرة واحدة في عمر العملية، فلفّة الشاشة مش بتعيد بناءه.
            // The index is built once per process, so a rotation does not rebuild it.
            com.maat.legal.util.SearchIndex.engine(ctx).search(q, 20)
        } catch (e: Exception) { null }
        // A law whose text is not in the app yet says so. It is checked on every search, not
        // only when nothing was found: articles of a similarly named law are not the answer to
        // a question about the law that is missing.
        val missing = try {
            com.maat.legal.util.LawPresence.missingTextLaw(q, com.maat.legal.data.Db.content(ctx).getAllLaws())
        } catch (e: Exception) { null }
        runOnUiThread {
            if (isFinishing || isDestroyed || id != requestId) return@runOnUiThread
            searching = false
            showSearch(isDefinition, answer, hits, missing)
            syncBack()
        }
    }
}

/**
 * A definition question is answered from the teaching sections, and only a strong article
 * match is shown beside it. A definition the bundled content does not hold says so; the
 * unrelated statutes that used to fill the screen are not shown at all.
 */
internal fun MainActivity.showSearch(
    isDefinition: Boolean,
    answer: List<DefinitionSearch.Answer>,
    hits: List<SmartSearch.Hit>?,
    missingLaw: com.maat.legal.model.LawDocument? = null
) {
    if (missingLaw != null) {
        rows = listOf(
            HomeRow(
                text = getString(R.string.law_text_missing, missingLaw.lawTitle, missingLaw.statusLine),
                secondary = true
            )
        )
        statusText = getString(R.string.law_text_missing_count)
        return
    }
    if (!isDefinition) { showHits(hits, missingLaw); return }
    if (answer.isEmpty()) {
        // The doctor's decision: a question that reads like a term question is still answered
        // with the articles that govern it, never with "no definition" and an empty screen.
        val governing = hits?.filter { it.score > 0.0 }.orEmpty()
        if (governing.isNotEmpty()) {
            rows = governing.map { h -> articleRow(h.article) }
            statusText = getString(R.string.smart_no_definition_articles)
            return
        }
        showHits(hits, missingLaw)
        return
    }
    val a = answer.first()
    val list = ArrayList<HomeRow>()
    val defId = a.definitionId
    list += HomeRow(
        text = getString(R.string.smart_definition_row, a.heading, a.paragraphs.joinToString("\n")),
        description = getString(R.string.smart_definition_row_desc, a.heading, a.paragraphs.joinToString(" ")),
        onClick = {
            if (defId != null) {
                startActivity(Intent(this, DefinitionActivity::class.java).putExtra(DefinitionActivity.EXTRA_ID, defId))
            } else {
                startActivity(Intent(this, LessonActivity::class.java).putExtra(LessonActivity.EXTRA_LESSON_ID, a.lessonId))
            }
        }
    )
    if (a.sourceLine.isNotBlank()) list += HomeRow(text =getString(R.string.defs_source_line, a.sourceLine), secondary = true)
    a.verificationNote?.let { list += HomeRow(text = it, secondary = true) }
    if (defId == null) list += HomeRow(text = getString(R.string.smart_definition_from, a.lessonTitle), secondary = true)
    // The definition first, then the articles that actually match, under their own heading.
    val related = hits?.filter { it.score > 0.0 }?.take(3).orEmpty()
    if (related.isNotEmpty()) {
        list += HomeRow(text = getString(R.string.smart_related_heading), header = true)
        related.forEach { h -> list += articleRow(h.article) }
    }
    rows = list
    statusText = getString(R.string.smart_definition_found)
}

internal fun MainActivity.showHits(hits: List<SmartSearch.Hit>?, missingLaw:com.maat.legal.model.LawDocument? = null) {
    if (hits == null) {
        rows = emptyList()
        statusText = getString(R.string.smart_error)
        return
    }
    if (hits.isEmpty()) {
        if (missingLaw != null) {
            rows = listOf(
                HomeRow(
                    text = getString(R.string.law_text_missing, missingLaw.lawTitle, missingLaw.statusLine),
                    secondary = true
                )
            )
            statusText = getString(R.string.law_text_missing_count)
            return
        }
        rows = emptyList()
        statusText = getString(R.string.smart_none)
        return
    }
    rows = orderHits(hits, query).map { h -> articleRow(h.article) }
    statusText = getString(R.string.smart_count, hits.size.toArabicDigits())
}

/**
 * When the question names an article number, the articles with that number are put at the top
 * of the list, whatever the ranking said. The law name in the question decides which of them
 * comes first among those.
 */
internal fun MainActivity.orderHits(hits: List<SmartSearch.Hit>, q: String): List<SmartSearch.Hit> {
    val parsed = ArticleReference.parse(q) ?: return hits
    val n = parsed.number
    return hits.sortedByDescending { h ->
        val number = h.article.articleNumber.trimStart('0').ifEmpty { "0" }
        // )١٠ الرقم لازم يطابق نفسه، مش يكون جزء من رقم تاني (مادة ١ مش مادة.
        // The number must match exactly, not sit inside another (article 1 is not article 10).
        if (number == n) 1 else 0
    }
}

/** One sentence per result so TalkBack reads it as a single item. */
internal fun MainActivity.articleRow(a: LawArticle): HomeRow {
    val flat = (if (a.marker.isNotBlank()) "(${a.marker}) " else "").plus(a.bodyText).replace(Regex("\\s+"), " ").trim()
    val opening = if (flat.length > MainActivity.OPENING) flat.substring(0, flat.lastIndexOf(' ', MainActivity.OPENING).let { if (it < 40) MainActivity.OPENING else it }) + "…" else flat
    val sentence = getString(R.string.smart_row, a.lawTitle, a.displayNumber, opening)
    return HomeRow(text = sentence, description = sentence, onClick = { ArticleActions.showArticle(this, a) })
}
