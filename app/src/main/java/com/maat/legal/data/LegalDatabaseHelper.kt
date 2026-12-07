package com.maat.legal.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.maat.legal.model.LawArticle
import com.maat.legal.model.LawDocument
import com.maat.legal.model.LawSection
import com.maat.legal.model.LegalCase
import com.maat.legal.model.MemoTemplate
import com.maat.legal.model.SavedMemo
import com.maat.legal.util.ArabicTextNormalizer

/**
 * Offline store for Ma'at.
 *
 * Two kinds of tables live here:
 * - static content (laws, articles, memo_templates, legal_cases) rebuilt from assets
 * - user data (favorites, saved_memos) which must survive every content re-seed
 *
 * Search is a normalized LIKE, not FTS: Arabic needs substring matching
 * ("تظلم" must find "التظلمات"), which token-based FTS cannot do. Do not add an
 * index on normalized_text, a leading-wildcard LIKE will not use it.
 */
class LegalDatabaseHelper private constructor(context: Context) {

    private val appContext: Context = context.applicationContext

    /** الاتصال والمخطط في [MaatDatabase]؛ الكلاس ده بقى قراءة وكتابة بس. */
    /** The connection and the schema live in [MaatDatabase]; this class is reads and writes only. */
    private val db: MaatDatabase = MaatDatabase.getInstance(appContext)

    // نفس الاسمين اللي كانوا جايين من SQLiteOpenHelper، فكل الاستعلامات تحت مابتغيرتش، والحارس
    // بيفضل في مكان واحد جوه MaatDatabase.
    // The same two names SQLiteOpenHelper used to give, so every query below stays untouched, and
    // the guard stays in one place inside MaatDatabase.
    val readableDatabase: SQLiteDatabase get() = db.readableDatabase
    val writableDatabase: SQLiteDatabase get() = db.writableDatabase

    fun close() = db.close()

    // مخزن المحتوى ومخزن البحث: الميثودات تحت بقت سطور بتروّح عليهم، والمنادين زي ما هم.
    // The content store and the search store: the methods below are one-line forwards, and the
    // callers stay as they are.
    private val content: ContentStore by lazy { ContentStore(appContext) }
    private val search: ArticleSearchStore by lazy { ArticleSearchStore(appContext) }

    // ---------------------------------------------------------------- laws

    fun getLaws(): List<LawDocument> = content.getLaws()

    /** Sections come from the law files, ordered by section_order then title. */
    fun getSections(): List<LawSection> = content.getSections()

    /** Laws of one section with coverage (articles present vs. total in the instrument). */
    fun getLawsInSection(section: String): List<LawDocument> = content.getLawsInSection(section)

    /** Every law with its real article count, for the "text is not in the app yet" check. */
    fun getAllLaws(): List<LawDocument> = content.getAllLaws()

    /** law_id -> (article rows, section) as stored, for the self-check in the loader. */
    fun storedLawState(): Map<String, Pair<Int, String>> = content.storedLawState()

    /** Amendment footnotes of one article, already formatted for display; empty when none. */
    fun getFootnotes(lawId: String, articleNumber: String): List<String> = content.getFootnotes(lawId, articleNumber)

    /** Number of favorite rows, including ones whose article is no longer in the content. */
    fun countFavoriteRows(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM favorites", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }
    // ------------------------------------------------------------- articles

    /**
     * @param query free text, an article number, or blank to browse
     * @param lawId null means every law ("كل القوانين")
     */
    fun searchArticles(query: String?, lawId: String?, limit: Int = 200): List<LawArticle> = search.searchArticles(query, lawId, limit)



    /** Query words worth matching: punctuation off, a leading ال off, question and filler words dropped. */


    /** Adds OR branches for the formal terms behind colloquial wording; offline, from the bundled asset. */


    fun countArticles(query: String?, lawId: String?): Int = search.countArticles(query, lawId)



    // ------------------------------------------------------------ favorites

    fun isFavorite(lawId: String, articleNumber: String): Boolean {
        readableDatabase.rawQuery(
            "SELECT 1 FROM favorites WHERE law_id = ? AND article_number = ? LIMIT 1",
            arrayOf(lawId, articleNumber)
        ).use { c -> return c.moveToFirst() }
    }

    /** @return the new favorite state: true when it was added. */
    fun toggleFavorite(lawId: String, articleNumber: String): Boolean {
        if (isFavorite(lawId, articleNumber)) {
            writableDatabase.delete(
                "favorites", "law_id = ? AND article_number = ?",
                arrayOf(lawId, articleNumber)
            )
            return false
        }
        val values = ContentValues().apply {
            put("law_id", lawId)
            put("article_number", articleNumber)
            put("saved_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(
            "favorites", null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
        return true
    }

    fun getFavorites(): List<LawArticle> {
        // Joined on (law_id, article_number), not on the article id, so favorites
        // survive a content re-seed that renumbers every article row.
        val sql = "SELECT a.id, a.law_id, l.law_title, a.article_number, a.chapter, a.text, a.sort_order, " +
            "a.marker, a.note, a.amendment_text, l.status_line, l.status_warn, l.source_official, l.verification, l.last_verified_at, a.amend_history, l.source_url " +
            "FROM favorites f " +
            "JOIN articles a ON a.law_id = f.law_id AND a.article_number = f.article_number " +
            "JOIN laws l ON l.law_id = a.law_id " +
            "ORDER BY f.saved_at DESC"
        return ArticleRows.map(readableDatabase.rawQuery(sql, null))
    }

    // ----------------------------------------------------------- personal notes

    /** Notes are user data like favorites: keyed by (law, article number), so a content re-seed never loses them. */
    private fun ensureNotes() {
        writableDatabase.execSQL(
            "CREATE TABLE IF NOT EXISTS article_notes (" +
                "law_id TEXT NOT NULL, article_number TEXT NOT NULL, note TEXT NOT NULL, updated_at INTEGER NOT NULL, " +
                "PRIMARY KEY(law_id, article_number))"
        )
    }

    fun getNote(lawId: String, articleNumber: String): String {
        ensureNotes()
        readableDatabase.rawQuery(
            "SELECT note FROM article_notes WHERE law_id = ? AND article_number = ?", arrayOf(lawId, articleNumber)
        ).use { c -> return if (c.moveToFirst()) c.getString(0) else "" }
    }

    /** Saves the note; an empty note deletes it. */
    fun setNote(lawId: String, articleNumber: String, note: String) {
        ensureNotes()
        val text = note.trim()
        if (text.isEmpty()) {
            writableDatabase.delete("article_notes", "law_id = ? AND article_number = ?", arrayOf(lawId, articleNumber))
            return
        }
        val v = ContentValues().apply {
            put("law_id", lawId); put("article_number", articleNumber); put("note", text); put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("article_notes", null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }
    /** Articles that carry a note, newest note first. */
    fun getNotedArticles(): List<LawArticle> {
        ensureNotes()
        val sql = "SELECT a.id, a.law_id, l.law_title, a.article_number, a.chapter, a.text, a.sort_order, " +
            "a.marker, a.note, a.amendment_text, l.status_line, l.status_warn, l.source_official, l.verification, l.last_verified_at, a.amend_history, l.source_url " +
            "FROM article_notes n " +
            "JOIN articles a ON a.law_id = n.law_id AND a.article_number = n.article_number " +
            "JOIN laws l ON l.law_id = a.law_id ORDER BY n.updated_at DESC"
        return ArticleRows.map(readableDatabase.rawQuery(sql, null))
    }

    // -------------------------------------------------- editable lesson summaries

    /**
     * ملخص الدرس اللي بيكتبه الطالب بنفسه. صف واحد لكل درس، وبيتحفظ محليًا زي الملاحظات،
     * فإعادة تحميل المحتوى مش بتمسحه.
     * The lesson summary the student writes themselves. One row per lesson, stored locally like the
     * notes, so a content re-seed never wipes it.
     */
    private fun ensureLessonSummaries() {
        writableDatabase.execSQL(
            "CREATE TABLE IF NOT EXISTS lesson_summaries (" +
                "lesson_id TEXT NOT NULL PRIMARY KEY, summary TEXT NOT NULL, updated_at INTEGER NOT NULL)"
        )
    }

    fun getLessonSummary(lessonId: String): String {
        ensureLessonSummaries()
        readableDatabase.rawQuery(
            "SELECT summary FROM lesson_summaries WHERE lesson_id = ?", arrayOf(lessonId)
        ).use { c -> return if (c.moveToFirst()) c.getString(0) else "" }
    }

    /** Saves the summary; an empty summary deletes it, the same way a note does. */
    fun setLessonSummary(lessonId: String, summary: String) {
        ensureLessonSummaries()
        val text = summary.trim()
        if (text.isEmpty()) {
            writableDatabase.delete("lesson_summaries", "lesson_id = ?", arrayOf(lessonId))
            return
        }
        val v = ContentValues().apply {
            put("lesson_id", lessonId); put("summary", text); put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("lesson_summaries", null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ------------------------------------------------------- law text updates

    private fun ensureUpdates() {
        writableDatabase.execSQL(
            "CREATE TABLE IF NOT EXISTS article_updates (" +
                "law_id TEXT NOT NULL, " +
                "article_number TEXT NOT NULL, " +
                "text TEXT NOT NULL, " +
                "version INTEGER NOT NULL DEFAULT 0, " +
                "PRIMARY KEY(law_id, article_number))"
        )
    }

    /**
     * Writes corrected article text into the live rows, so search, favorites,
     * notes and every screen see the new text without any other change.
     * An article the bundled content does not have is added only when the
     * payload says which chapter it belongs to and the law itself exists.
     * @return how many articles were written
     */
    fun applyLawUpdate(version: Int, items: List<com.maat.legal.data.LawUpdate.Item>): Int {
        ensureUpdates()
        val db = writableDatabase
        var applied = 0
        db.beginTransaction()
        try {
            for (item in items) {
                val values = ContentValues().apply {
                    put("text", item.text)
                    put("normalized_text", ArabicTextNormalizer.normalize(item.text))
                }
                var changed = db.update(
                    "articles", values,
                    "law_id = ? AND article_number = ?",
                    arrayOf(item.lawId, item.articleNumber)
                )
                if (changed == 0 && item.chapter.isNotBlank() && lawExists(item.lawId)) {
                    val order = if (item.sortOrder >= 0) item.sortOrder else nextSortOrder(item.lawId)
                    val row = ContentValues().apply {
                        put("law_id", item.lawId)
                        put("article_number", item.articleNumber)
                        put("article_number_search", ArabicTextNormalizer.articleNumberSearchKey(item.articleNumber))
                        put("chapter", item.chapter)
                        put("text", item.text)
                        put("normalized_text", ArabicTextNormalizer.normalize(item.text))
                        put("normalized_chapter", ArabicTextNormalizer.normalize(item.chapter))
                        put("sort_order", order)
                    }
                    changed = if (db.insert("articles", null, row) > 0) 1 else 0
                }
                if (changed > 0) {
                    db.insertWithOnConflict(
                        "article_updates", null,
                        ContentValues().apply {
                            put("law_id", item.lawId)
                            put("article_number", item.articleNumber)
                            put("text", item.text)
                            put("version", version)
                        },
                        SQLiteDatabase.CONFLICT_REPLACE
                    )
                    applied++
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return applied
    }

    /** True when the text of this article came from a published correction. */
    fun hasArticleUpdate(lawId: String, articleNumber: String): Boolean {
        ensureUpdates()
        readableDatabase.rawQuery(
            "SELECT 1 FROM article_updates WHERE law_id = ? AND article_number = ? LIMIT 1",
            arrayOf(lawId, articleNumber)
        ).use { c -> return c.moveToNext() }
    }

    /**
     * Puts the stored corrections back after a re-seed replaced the article rows.
     * @return how many articles were restored
     */
    fun applyStoredUpdates(): Int {
        ensureUpdates()
        val rows = ArrayList<Triple<String, String, String>>()
        readableDatabase.rawQuery("SELECT law_id, article_number, text FROM article_updates", null).use { c ->
            while (c.moveToNext()) rows.add(Triple(c.getString(0), c.getString(1), c.getString(2)))
        }
        if (rows.isEmpty()) return 0
        val db = writableDatabase
        var applied = 0
        db.beginTransaction()
        try {
            for ((lawId, number, text) in rows) {
                val values = ContentValues().apply {
                    put("text", text)
                    put("normalized_text", ArabicTextNormalizer.normalize(text))
                }
                applied += db.update("articles", values, "law_id = ? AND article_number = ?", arrayOf(lawId, number))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return applied
    }

    private fun lawExists(lawId: String): Boolean = content.lawExists(lawId)

    private fun nextSortOrder(lawId: String): Int = content.nextSortOrder(lawId)

    /** One article by its law and number, or null when the content no longer has it. */
    fun getArticleByNumber(lawId: String, articleNumber: String): LawArticle? = content.getArticleByNumber(lawId, articleNumber)

    // ------------------------------------------------------- memo templates

    fun getTemplateCategories(): List<String> {
        val out = ArrayList<String>()
        readableDatabase.rawQuery(
            "SELECT DISTINCT category FROM memo_templates ORDER BY category ASC", null
        ).use { c -> while (c.moveToNext()) out.add(c.getString(0)) }
        return out
    }

    fun getTemplates(category: String?): List<MemoTemplate> {
        val sql = "SELECT template_id, category, title, default_recipient_hint, header_formula, " +
            "body_structure, closing_formula FROM memo_templates"
        val args: Array<String>? = if (category != null) {
            arrayOf(category)
        } else null
        val fullSql = if (category != null) "$sql WHERE category = ? ORDER BY title ASC" else "$sql ORDER BY title ASC"

        val out = ArrayList<MemoTemplate>()
        readableDatabase.rawQuery(fullSql, args).use { c ->
            while (c.moveToNext()) {
                out.add(
                    MemoTemplate(
                        templateId = c.getString(0),
                        category = c.getString(1),
                        title = c.getString(2),
                        defaultRecipientHint = c.getString(3),
                        headerFormula = c.getString(4),
                        bodyStructure = c.getString(5),
                        closingFormula = c.getString(6)
                    )
                )
            }
        }
        return out
    }

    fun getTemplate(templateId: String): MemoTemplate? = getTemplates(null).firstOrNull { it.templateId == templateId }
    // ---------------------------------------------------------- saved memos

    fun saveMemo(memo: SavedMemo): Long {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("template_id", memo.templateId)
            put("title", memo.title)
            put("sender_name", memo.senderName)
            put("sender_capacity", memo.senderCapacity)
            put("organization", memo.organization)
            put("recipient", memo.recipient)
            put("facts", memo.facts)
            put("attached_articles", memo.attachedArticles)
            put("date_prefix", memo.datePrefix)
            put("date_day", memo.dateDay)
            put("date_month", memo.dateMonth)
            put("date_year", memo.dateYear)
            put("full_rendered_text", memo.fullRenderedText)
            put("pdf_file_path", memo.pdfFilePath)
            put("created_at", if (memo.createdAt == 0L) now else memo.createdAt)
            put("updated_at", now)
        }
        return if (memo.id == 0L) {
            writableDatabase.insert("saved_memos", null, values)
        } else {
            writableDatabase.update("saved_memos", values, "id = ?", arrayOf(memo.id.toString()))
            memo.id
        }
    }

    fun getMemos(): List<SavedMemo> {
        val out = ArrayList<SavedMemo>()
        readableDatabase.rawQuery(
            "SELECT id, template_id, title, sender_name, sender_capacity, organization, recipient, facts, " +
                "attached_articles, date_prefix, date_day, date_month, date_year, " +
                "full_rendered_text, pdf_file_path, created_at, updated_at " +
                "FROM saved_memos ORDER BY updated_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    SavedMemo(
                        id = c.getLong(0),
                        templateId = c.getString(1),
                        title = c.getString(2),
                        senderName = c.getString(3),
                        senderCapacity = c.getString(4),
                        organization = c.getString(5),
                        recipient = c.getString(6),
                        facts = c.getString(7),
                        attachedArticles = c.getString(8),
                        datePrefix = c.getString(9),
                        dateDay = c.getString(10),
                        dateMonth = c.getString(11),
                        dateYear = c.getString(12),
                        fullRenderedText = c.getString(13),
                        pdfFilePath = if (c.isNull(14)) null else c.getString(14),
                        createdAt = c.getLong(15),
                        updatedAt = c.getLong(16)
                    )
                )
            }
        }
        return out
    }

    fun deleteMemo(id: Long) {
        writableDatabase.delete("saved_memos", "id = ?", arrayOf(id.toString()))
    }

    // --------------------------------------------------------------- cases

    fun getCaseCategories(): List<String> {
        val out = ArrayList<String>()
        readableDatabase.rawQuery(
            "SELECT DISTINCT category FROM legal_cases ORDER BY category ASC", null
        ).use { c -> while (c.moveToNext()) out.add(c.getString(0)) }
        return out
    }

    fun getCases(category: String?, query: String?): List<LegalCase> {
        val where = StringBuilder("1 = 1")
        val args = ArrayList<String>()

        if (category != null) {
            where.append(" AND category = ?")
            args.add(category)
        }
        val normalized = ArabicTextNormalizer.normalize(query)
        if (normalized.isNotEmpty()) {
            where.append(" AND normalized_search LIKE ?")
            args.add("%$normalized%")
        }

        val out = ArrayList<LegalCase>()
        readableDatabase.rawQuery(
            "SELECT case_id, court, year, category, title, facts, defenses, legal_basis, ruling " +
                "FROM legal_cases WHERE $where ORDER BY year DESC, title ASC",
            args.toTypedArray()
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    LegalCase(
                        caseId = c.getString(0),
                        court = c.getString(1),
                        year = c.getString(2),
                        category = c.getString(3),
                        title = c.getString(4),
                        facts = c.getString(5),
                        defenses = c.getString(6),
                        legalBasis = c.getString(7),
                        ruling = c.getString(8)
                    )
                )
            }
        }
        return out
    }

    companion object {
        const val DB_NAME = "maat_legal.db"

        /** 2: saved_memos.sender_capacity added. */
        /** Shown for any law whose file gives no section, so a law can never vanish from the tree. */
        const val UNCLASSIFIED_SECTION = ContentStore.UNCLASSIFIED_SECTION
        const val DB_VERSION = 6

        /** Bump together with the bundled assets to trigger a one-time re-seed. */
        const val CONTENT_VERSION = 11

        @Volatile
        private var instance: LegalDatabaseHelper? = null

        fun getInstance(context: Context): LegalDatabaseHelper =
            instance ?: synchronized(this) {
                instance ?: LegalDatabaseHelper(context).also { instance = it }
            }
    }
}
