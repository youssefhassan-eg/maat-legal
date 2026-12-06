package com.maat.legal.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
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
class LegalDatabaseHelper private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    private val appContext: Context = context.applicationContext

    init {
        // WAL: القراءة مش بتاخد قفل الكتابة، فالقراءة اللي بتعملها الشاشة مش بتستنى كتابة طويلة.
        // WAL: a read no longer takes the write lock, so a screen's read does not wait behind a long
        // write.
        try { setWriteAheadLoggingEnabled(true) } catch (e: Throwable) { }
    }

    // أي فتح لقاعدة البيانات بيمر من هنا، فده المكان الوحيد اللي محتاج الحارس.
    // Every database open passes through here, so this is the one place the guard needs.
    override fun getReadableDatabase(): SQLiteDatabase {
        com.maat.legal.util.DbThreadGuard.check()
        return super.getReadableDatabase()
    }

    override fun getWritableDatabase(): SQLiteDatabase {
        com.maat.legal.util.DbThreadGuard.check()
        return super.getWritableDatabase()
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        createSchema(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // User data is migrated, never dropped.
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE saved_memos ADD COLUMN sender_capacity TEXT NOT NULL DEFAULT ''")
        }
        // Only the static tables are dropped. favorites and saved_memos are user
        // data and are re-pointed at the new article rows after the re-seed.
        db.execSQL("DROP TABLE IF EXISTS articles")
        db.execSQL("DROP TABLE IF EXISTS laws")
        db.execSQL("DROP TABLE IF EXISTS memo_templates")
        db.execSQL("DROP TABLE IF EXISTS legal_cases")
        createSchema(db)
    }

    private fun createSchema(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS laws (" +
                "law_id TEXT PRIMARY KEY, " +
                "law_title TEXT NOT NULL, " +
                "hierarchy_level INTEGER NOT NULL, " +
                "hierarchy_label TEXT NOT NULL, " +
                "last_updated TEXT NOT NULL, " +
                "instrument TEXT NOT NULL DEFAULT '', " +
                "section TEXT NOT NULL DEFAULT '', " +
                "section_order INTEGER NOT NULL DEFAULT 99, " +
                "total_articles INTEGER NOT NULL DEFAULT 0, " +
                "source_note TEXT NOT NULL DEFAULT '', " +
                "source_url TEXT NOT NULL DEFAULT '', " +
                "source_official INTEGER NOT NULL DEFAULT -1, " +
                "last_verified_at TEXT NOT NULL DEFAULT '', " +
                "status_line TEXT NOT NULL DEFAULT '', " +
                "status_warn INTEGER NOT NULL DEFAULT 0, " +
                "notices TEXT NOT NULL DEFAULT '', " +
                "verification TEXT NOT NULL DEFAULT '')"
        )

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS articles (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "law_id TEXT NOT NULL, " +
                "article_number TEXT NOT NULL, " +
                "article_number_search TEXT NOT NULL, " +
                "chapter TEXT NOT NULL, " +
                "text TEXT NOT NULL, " +
                "normalized_text TEXT NOT NULL, " +
                "normalized_chapter TEXT NOT NULL, " +
                "sort_order INTEGER NOT NULL, " +
                "footnotes TEXT NOT NULL DEFAULT '', " +
                "marker TEXT NOT NULL DEFAULT '', " +
                "note TEXT NOT NULL DEFAULT '', " +
                "amendment_text TEXT NOT NULL DEFAULT '', " +
                "amend_history TEXT NOT NULL DEFAULT '', " +
                "FOREIGN KEY(law_id) REFERENCES laws(law_id) ON DELETE CASCADE)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_articles_law_id ON articles(law_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_articles_number ON articles(article_number_search)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS favorites (" +
                "law_id TEXT NOT NULL, " +
                "article_number TEXT NOT NULL, " +
                "saved_at INTEGER NOT NULL, " +
                "PRIMARY KEY(law_id, article_number))"
        )

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS memo_templates (" +
                "template_id TEXT PRIMARY KEY, " +
                "category TEXT NOT NULL, " +
                "title TEXT NOT NULL, " +
                "default_recipient_hint TEXT NOT NULL, " +
                "header_formula TEXT NOT NULL, " +
                "body_structure TEXT NOT NULL, " +
                "closing_formula TEXT NOT NULL)"
        )

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS saved_memos (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "template_id TEXT NOT NULL, " +
                "title TEXT NOT NULL, " +
                "sender_name TEXT NOT NULL, " +
                "sender_capacity TEXT NOT NULL DEFAULT '', " +
                "organization TEXT NOT NULL, " +
                "recipient TEXT NOT NULL, " +
                "facts TEXT NOT NULL, " +
                "attached_articles TEXT NOT NULL, " +
                "date_prefix TEXT NOT NULL, " +
                "date_day TEXT NOT NULL, " +
                "date_month TEXT NOT NULL, " +
                "date_year TEXT NOT NULL, " +
                "full_rendered_text TEXT NOT NULL, " +
                "pdf_file_path TEXT, " +
                "created_at INTEGER NOT NULL, " +
                "updated_at INTEGER NOT NULL)"
        )

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS legal_cases (" +
                "case_id TEXT PRIMARY KEY, " +
                "court TEXT NOT NULL, " +
                "year TEXT NOT NULL, " +
                "category TEXT NOT NULL, " +
                "title TEXT NOT NULL, " +
                "facts TEXT NOT NULL, " +
                "defenses TEXT NOT NULL, " +
                "legal_basis TEXT NOT NULL, " +
                "ruling TEXT NOT NULL, " +
                "normalized_search TEXT NOT NULL)"
        )
    }

    // ---------------------------------------------------------------- laws

    fun getLaws(): List<LawDocument> {
        val out = ArrayList<LawDocument>()
        readableDatabase.rawQuery(
            "SELECT law_id, law_title, hierarchy_level, hierarchy_label, last_updated " +
                "FROM laws ORDER BY hierarchy_level ASC, law_title ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    LawDocument(
                        lawId = c.getString(0),
                        lawTitle = c.getString(1),
                        hierarchyLevel = c.getInt(2),
                        hierarchyLabel = c.getString(3),
                        lastUpdated = c.getString(4)
                    )
                )
            }
        }
        return out
    }

    /** Sections come from the law files, ordered by section_order then title. */
    fun getSections(): List<LawSection> {
        val out = ArrayList<LawSection>()
        readableDatabase.rawQuery(
            "SELECT COALESCE(NULLIF(section, ''), ?) AS sec, COUNT(*) FROM laws " +
                "GROUP BY sec ORDER BY MIN(section_order) ASC, sec ASC",
            arrayOf(UNCLASSIFIED_SECTION)
        ).use { c -> while (c.moveToNext()) out.add(LawSection(c.getString(0), c.getInt(1))) }
        return out
    }

    /** Laws of one section with coverage (articles present vs. total in the instrument). */
    fun getLawsInSection(section: String): List<LawDocument> {
        val out = ArrayList<LawDocument>()
        readableDatabase.rawQuery(
            "SELECT l.law_id, l.law_title, l.hierarchy_level, l.hierarchy_label, l.last_updated, " +
                "l.instrument, l.section, l.section_order, l.total_articles, " +
                "(SELECT COUNT(*) FROM articles a WHERE a.law_id = l.law_id), l.source_note, " +
                "l.source_url, l.source_official, l.last_verified_at, l.status_line, l.status_warn, l.notices, l.verification " +
                "FROM laws l WHERE COALESCE(NULLIF(l.section, ''), ?) = ? " +
                "ORDER BY l.hierarchy_level ASC, l.law_title ASC",
            arrayOf(UNCLASSIFIED_SECTION, section)
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    LawDocument(
                        lawId = c.getString(0), lawTitle = c.getString(1),
                        hierarchyLevel = c.getInt(2), hierarchyLabel = c.getString(3),
                        lastUpdated = c.getString(4), instrument = c.getString(5),
                        section = c.getString(6), sectionOrder = c.getInt(7),
                        totalArticles = c.getInt(8), articleCount = c.getInt(9),
                        sourceNote = c.getString(10),
                        sourceUrl = c.getString(11), sourceOfficial = c.getInt(12),
                        lastVerifiedAt = c.getString(13), statusLine = c.getString(14),
                        statusWarn = c.getInt(15) == 1, notices = c.getString(16),
                        verification = c.getString(17)
                    )
                )
            }
        }
        return out
    }

    /** Every law with its real article count, for the "text is not in the app yet" check. */
    fun getAllLaws(): List<LawDocument> {
        val out = ArrayList<LawDocument>()
        readableDatabase.rawQuery(
            "SELECT l.law_id, l.law_title, l.hierarchy_level, l.hierarchy_label, l.last_updated, " +
                "l.instrument, l.section, l.section_order, l.total_articles, " +
                "(SELECT COUNT(*) FROM articles a WHERE a.law_id = l.law_id), l.source_note, " +
                "l.source_url, l.source_official, l.last_verified_at, l.status_line, l.status_warn, l.notices, l.verification " +
                "FROM laws l ORDER BY l.section_order ASC, l.law_title ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    LawDocument(
                        lawId = c.getString(0), lawTitle = c.getString(1),
                        hierarchyLevel = c.getInt(2), hierarchyLabel = c.getString(3),
                        lastUpdated = c.getString(4), instrument = c.getString(5),
                        section = c.getString(6), sectionOrder = c.getInt(7),
                        totalArticles = c.getInt(8), articleCount = c.getInt(9),
                        sourceNote = c.getString(10),
                        sourceUrl = c.getString(11), sourceOfficial = c.getInt(12),
                        lastVerifiedAt = c.getString(13), statusLine = c.getString(14),
                        statusWarn = c.getInt(15) == 1, notices = c.getString(16),
                        verification = c.getString(17)
                    )
                )
            }
        }
        return out
    }

    /** law_id -> (article rows, section) as stored, for the self-check in the loader. */
    fun storedLawState(): Map<String, Pair<Int, String>> {
        val out = HashMap<String, Pair<Int, String>>()
        readableDatabase.rawQuery(
            "SELECT l.law_id, (SELECT COUNT(*) FROM articles a WHERE a.law_id = l.law_id), l.section FROM laws l",
            null
        ).use { c -> while (c.moveToNext()) out[c.getString(0)] = Pair(c.getInt(1), c.getString(2)) }
        return out
    }

    /** Amendment footnotes of one article, already formatted for display; empty when none. */
    fun getFootnotes(lawId: String, articleNumber: String): List<String> {
        readableDatabase.rawQuery(
            "SELECT footnotes FROM articles WHERE law_id = ? AND article_number = ? LIMIT 1",
            arrayOf(lawId, articleNumber)
        ).use { c ->
            if (!c.moveToFirst()) return emptyList()
            val raw = c.getString(0)
            if (raw.isNullOrEmpty()) return emptyList()
            return try {
                val arr = org.json.JSONArray(raw)
                (0 until arr.length()).map { arr.getString(it) }
            } catch (e: Exception) { emptyList() }
        }
    }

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
    fun searchArticles(query: String?, lawId: String?, limit: Int = 200): List<LawArticle> {
        val text = (query ?: "").trim()
        val ref = com.maat.legal.util.ArticleReference.parse(text)
        val refLaws = if (ref != null && ref.lawWords.isNotEmpty()) {
            com.maat.legal.util.ArticleReference.matchLaws(ref.lawWords, lawTitles())
        } else emptyList()
        // A number with a law name that is one of ours goes straight to that article.
        // رقم مادة لوحده مع قانون مطلوب بيروح على المادة نفسها على طول، مش بحث نصي.
        // An article number on its own with a law asked for goes straight to that article.
        val direct = ref != null && (refLaws.isNotEmpty() || (lawId != null &&ref.lawWords.isEmpty()))
        val numberKey = ref?.key ?: ArabicTextNormalizer.articleNumberSearchKey(text)
        // A number on its own (maybe with "مادة" and glue words) searches by the number.
        // A number beside real words keeps the words too: "الحبس 3 سنوات" is a topic search.
        val normalized = if (ref != null && ref.lawWords.isEmpty()) ref.number else ArabicTextNormalizer.normalize(text)

        val where = StringBuilder()
        val args = ArrayList<String>()

        // The whole search block must be wrapped in ONE outer pair of parentheses.
        // Without it SQL applies AND before OR, so "AND law_id = ?" would filter only
        // the last OR branch and rows from other laws would leak into a filtered search.
        if (direct) {
            // «مكرر» و«مكررًا» رقم واحد: الملف بيرقّم بالمكرر بالتنوين، والقارئ بيكتبه من غيره.
            // "مكرر" and "مكررًا" are the same number: the file numbers with the tanween, the reader types without it.
            val laws = if (refLaws.isNotEmpty()) refLaws else listOf(lawId!!)
            where.append("((a.article_number_search = ? OR a.article_number_search = ? || 'ا') AND a.law_id IN (" + laws.joinToString(",") { "?" } + "))")
            args.add(ref!!.key)
            args.add(ref!!.key)
            args.addAll(laws)
        } else if (normalized.isNotEmpty()) {
            val like = "%$normalized%"
            where.append("((a.normalized_text LIKE ? OR a.normalized_chapter LIKE ?")
            args.add(like)
            args.add(like)
            if (numberKey.isNotEmpty()) {
                where.append(" OR a.article_number_search LIKE ?")
                args.add("%$numberKey%")
            }
            if (ref == null || ref.lawWords.isNotEmpty()) {
                // Every word, anywhere in the article, in any order: "نائبا يعين" finds "يعين نائبا".
                // Punctuation, a missing or extra ال, and word order no longer matter.
                // A letter held too long ("الموووت") matches its collapsed form ("الموت") as well.
                val words = searchWords(normalized)
                if (words.size >= 2) {
                    where.append(" OR (")
                    words.forEachIndexed { i, w ->
                        if (i > 0) where.append(" AND ")
                        val variants = ArabicTextNormalizer.repeatedLetterVariants(w)
                        if (variants.isNotEmpty()) {
                            where.append("(")
                            where.append("a.normalized_text LIKE ?")
                            args.add("%$w%")
                            for (v in variants) {
                                where.append(" OR a.normalized_text LIKE ?")
                                args.add("%$v%")
                            }
                            where.append(")")
                        } else {
                            where.append("a.normalized_text LIKE ?")
                            args.add("%$w%")
                        }
                    }
                    where.append(")")
                } else if (words.size == 1) {
                    // One word only: the whole-query LIKE above needs the exact spelling, so a
                    // lengthened letter gets its own branch or the misspelling finds nothing.
                    for (v in ArabicTextNormalizer.repeatedLetterVariants(words[0])) {
                        where.append(" OR a.normalized_text LIKE ?")
                        args.add("%$v%")
                    }
                }
            }
            appendSynonyms(where, args, text, "a.")
            where.append("))")
        } else {
            where.append("1 = 1")
        }

        if (lawId != null) {
            where.append(" AND a.law_id = ?")
            args.add(lawId)
        }

        // An exact article-number match ("53", "المادة 53") is hoisted above every
        // row whose body merely contains that number.
        val exactNumberKey = if (ref != null) numberKey else ""
        val orderBy: String
        if (exactNumberKey.isNotEmpty()) {
            orderBy = "ORDER BY CASE WHEN a.article_number_search = ? THEN 0 ELSE 1 END, " +
                "l.hierarchy_level ASC, l.law_title ASC, a.sort_order ASC "
            args.add(exactNumberKey) // added in SQL text order, after the WHERE args
        } else {
            orderBy = "ORDER BY l.hierarchy_level ASC, l.law_title ASC, a.sort_order ASC "
        }

        val sql = "SELECT a.id, a.law_id, l.law_title, a.article_number, a.chapter, a.text, a.sort_order, " +
            "a.marker, a.note, a.amendment_text, l.status_line, l.status_warn, l.source_official, l.verification, l.last_verified_at, a.amend_history, l.source_url " +
            "FROM articles a JOIN laws l ON l.law_id = a.law_id " +
            "WHERE $where " + orderBy + "LIMIT ?"
        args.add(limit.toString())

        return mapArticles(readableDatabase.rawQuery(sql, args.toTypedArray()))
    }

    private fun lawTitles(): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        readableDatabase.rawQuery("SELECT law_id, law_title || ' ' || instrument FROM laws", null).use { c ->
            while (c.moveToNext()) out.add(c.getString(0) to c.getString(1))
        }
        return out
    }

    /** Query words worth matching: punctuation off, a leading ال off, question and filler words dropped. */
    private fun searchWords(normalized: String): List<String> {
        val all = normalized.split(Regex("[^\\u0621-\\u064A0-9]+")).filter { it.isNotEmpty() }
        val kept = all.filter { it !in com.maat.legal.util.SmartSearch.STOP_WORDS }
        // "يعرض عليه" keeps one word once the filler is dropped; ANDing what is left must
        // still use both words, or the two-word lookup finds nothing.
        return (if (kept.size >= 2 || all.size <= 1) kept else all)
            .map { if (it.startsWith("ال") && it.length > 4) it.substring(2) else it }
            .filter { it.length >= 2 }.distinct().take(8)
    }

    /** Adds OR branches for the formal terms behind colloquial wording; offline, from the bundled asset. */
    private fun appendSynonyms(where: StringBuilder, args: ArrayList<String>, text: String, prefix: String) {
        for (term in com.maat.legal.util.SynonymExpander.get(appContext).expand(text)) {
            where.append(" OR ${prefix}normalized_text LIKE ?")
            args.add("%$term%")
        }
    }

    fun countArticles(query: String?, lawId: String?): Int {
        val text = (query ?: "").trim()
        val normalized = ArabicTextNormalizer.normalize(text)
        val numberKey = ArabicTextNormalizer.articleNumberSearchKey(text)

        val where = StringBuilder()
        val args = ArrayList<String>()

        if (normalized.isNotEmpty()) {
            val like = "%$normalized%"
            where.append("((normalized_text LIKE ? OR normalized_chapter LIKE ?")
            args.add(like)
            args.add(like)
            if (numberKey.isNotEmpty()) {
                where.append(" OR article_number_search LIKE ?")
                args.add("%$numberKey%")
            }
            appendSynonyms(where, args, text, "")
            where.append("))")
        } else {
            where.append("1 = 1")
        }
        if (lawId != null) {
            where.append(" AND law_id = ?")
            args.add(lawId)
        }

        readableDatabase.rawQuery("SELECT COUNT(*) FROM articles WHERE $where", args.toTypedArray()).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    private fun mapArticles(c: Cursor): List<LawArticle> {
        val out = ArrayList<LawArticle>()
        c.use {
            while (c.moveToNext()) {
                out.add(
                    LawArticle(
                        id = c.getLong(0),
                        lawId = c.getString(1),
                        lawTitle = c.getString(2),
                        articleNumber = c.getString(3),
                        chapter = c.getString(4),
                        text = c.getString(5),
                        sortOrder = c.getInt(6),
                        marker = c.getString(7),
                        note = c.getString(8),
                        amendmentText = c.getString(9),
                        lawWarning = if (c.getInt(11) == 1) c.getString(10) else "",
                        lawSourceOfficial = c.getInt(12),
                        lawVerification = c.getString(13),
                        lastVerifiedAt = c.getString(14),
                        amendmentHistory = c.getString(15),
                        lawSourceUrl = c.getString(16)
                    )
                )
            }
        }
        return out
    }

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
        return mapArticles(readableDatabase.rawQuery(sql, null))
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
        return mapArticles(readableDatabase.rawQuery(sql, null))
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

    private fun lawExists(lawId: String): Boolean {
        readableDatabase.rawQuery("SELECT 1 FROM laws WHERE law_id = ? LIMIT 1", arrayOf(lawId)).use { c ->
            return c.moveToNext()
        }
    }

    private fun nextSortOrder(lawId: String): Int {
        readableDatabase.rawQuery("SELECT COALESCE(MAX(sort_order), 0) + 1 FROM articles WHERE law_id = ?", arrayOf(lawId)).use { c ->
            return if (c.moveToNext()) c.getInt(0) else 1
        }
    }

    /** One article by its law and number, or null when the content no longer has it. */
    fun getArticleByNumber(lawId: String, articleNumber: String): LawArticle? {
        val sql = "SELECT a.id, a.law_id, l.law_title, a.article_number, a.chapter, a.text, a.sort_order, " +
            "a.marker, a.note, a.amendment_text, l.status_line, l.status_warn, l.source_official, l.verification, l.last_verified_at, a.amend_history, l.source_url " +
            "FROM articles a JOIN laws l ON l.law_id = a.law_id WHERE a.law_id = ? AND a.article_number = ? LIMIT 1"
        return mapArticles(readableDatabase.rawQuery(sql, arrayOf(lawId, articleNumber))).firstOrNull()
    }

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
        const val UNCLASSIFIED_SECTION = "غير مصنّف"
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
