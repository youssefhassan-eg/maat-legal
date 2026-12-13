package com.maat.legal.data

import android.database.Cursor
import com.maat.legal.model.LawArticle

/**
 * تحويل صفوف جدول المواد لكائنات مادة، في مكان واحد بيتشارك فيه مخزن المحتوى ومخزن البحث.
 *
 * الأعمدة بتتقري بالاسم مش برقم: أي استعلام بينسى عمود، أو بيغيّر ترتيب الأعمدة، بيوقف هنا
 * باستثناء واضح بدل ما يحط نص عمود في خانة عمود تاني من غير ما حد ياخد باله. وأي عمود قيمته
 * NULL في SQL بيتقري نص فاضي، لأن خصائص [LawArticle] مش بتقبل null.
 *
 * One place that turns article rows into articles, shared by the content store and the search store.
 *
 * Columns are read by name, not by number: a query that drops a column or reorders its select stops
 * here with a clear exception instead of quietly putting one column's text into another's field.
 * A column that is NULL in SQL reads as an empty string, because [LawArticle]'s fields are not
 * nullable.
 */
internal object ArticleRows {

    /** أسماء الأعمدة زي ما الاستعلام بيرجّعها. / The column names as the queries return them. */
    private const val C_ID = "id"
    private const val C_LAW_ID = "law_id"
    private const val C_LAW_TITLE = "law_title"
    private const val C_ARTICLE_NUMBER = "article_number"
    private const val C_CHAPTER = "chapter"
    private const val C_TEXT = "text"
    private const val C_SORT_ORDER = "sort_order"
    private const val C_MARKER = "marker"
    private const val C_NOTE = "note"
    private const val C_AMENDMENT_TEXT = "amendment_text"
    private const val C_STATUS_LINE = "status_line"
    private const val C_STATUS_WARN = "status_warn"
    private const val C_SOURCE_OFFICIAL = "source_official"
    private const val C_VERIFICATION = "verification"
    private const val C_LAST_VERIFIED_AT = "last_verified_at"
    private const val C_AMEND_HISTORY = "amend_history"
    private const val C_SOURCE_URL = "source_url"
    private const val C_IN_FORCE = "in_force"

    /** نص العمود، أو نص فاضي لو قيمته NULL. / The column's text, or an empty string when it is NULL. */
    private fun Cursor.textAt(index: Int): String = if (isNull(index)) "" else getString(index)

    internal fun map(c: Cursor): List<LawArticle> {
        val out = ArrayList<LawArticle>()
        c.use {
            // الفهارس بتتحل مرة واحدة قبل الحلقة، مش مع كل صف.
            // The indexes are resolved once before the loop, not once per row.
            val iId = c.getColumnIndexOrThrow(C_ID)
            val iLawId = c.getColumnIndexOrThrow(C_LAW_ID)
            val iLawTitle = c.getColumnIndexOrThrow(C_LAW_TITLE)
            val iArticleNumber = c.getColumnIndexOrThrow(C_ARTICLE_NUMBER)
            val iChapter = c.getColumnIndexOrThrow(C_CHAPTER)
            val iText = c.getColumnIndexOrThrow(C_TEXT)
            val iSortOrder = c.getColumnIndexOrThrow(C_SORT_ORDER)
            val iMarker = c.getColumnIndexOrThrow(C_MARKER)
            val iNote = c.getColumnIndexOrThrow(C_NOTE)
            val iAmendmentText = c.getColumnIndexOrThrow(C_AMENDMENT_TEXT)
            val iStatusLine = c.getColumnIndexOrThrow(C_STATUS_LINE)
            val iStatusWarn = c.getColumnIndexOrThrow(C_STATUS_WARN)
            val iSourceOfficial = c.getColumnIndexOrThrow(C_SOURCE_OFFICIAL)
            val iVerification = c.getColumnIndexOrThrow(C_VERIFICATION)
            val iLastVerifiedAt = c.getColumnIndexOrThrow(C_LAST_VERIFIED_AT)
            val iAmendHistory = c.getColumnIndexOrThrow(C_AMEND_HISTORY)
            val iSourceUrl = c.getColumnIndexOrThrow(C_SOURCE_URL)
            val iInForce = c.getColumnIndexOrThrow(C_IN_FORCE)
            while (c.moveToNext()) {
                out.add(
                    LawArticle(
                        id = c.getLong(iId),
                        lawId = c.textAt(iLawId),
                        lawTitle = c.textAt(iLawTitle),
                        articleNumber = c.textAt(iArticleNumber),
                        chapter = c.textAt(iChapter),
                        text = c.textAt(iText),
                        sortOrder = c.getInt(iSortOrder),
                        marker = c.textAt(iMarker),
                        note = c.textAt(iNote),
                        amendmentText = c.textAt(iAmendmentText),
                        // status_warn رقم (0 أو 1)، وstatus_line هو النص اللي بيتعرض لما يكون 1.
                        // status_warn is a number (0 or 1); status_line is the text shown when it is 1.
                        lawWarning = if (c.getInt(iStatusWarn) == 1) c.textAt(iStatusLine) else "",
                        lawSourceOfficial = c.getInt(iSourceOfficial),
                        lawVerification = c.textAt(iVerification),
                        lastVerifiedAt = c.textAt(iLastVerifiedAt),
                        amendmentHistory = c.textAt(iAmendHistory),
                        lawSourceUrl = c.textAt(iSourceUrl),
                        lawInForce = c.getInt(iInForce) == 1
                    )
                )
            }
        }
        return out
    }
}
