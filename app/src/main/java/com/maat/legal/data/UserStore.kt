package com.maat.legal.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.maat.legal.model.LawArticle
import com.maat.legal.model.SavedMemo

/**
 * بيانات المستخدم: المفضلة والملاحظات وملخصات الدروس والمذكرات المحفوظة. دي الحاجة الوحيدة في
 * قاعدة البيانات اللي لازم تفضل بعد أي إعادة تحميل للمحتوى، فمكانها هنا لوحدها.
 *
 * The user's own data: favorites, notes, lesson summaries and saved memos. This is the only data in
 * the database that has to survive a content re-seed, so it lives here on its own.
 */
class UserStore(base: Context) {

    private val context: Context = base.applicationContext

    // الاتصال بياخد من MaatDatabase كل مرة، فلو حد صفّر الـsingleton (الاختبارات) مفيش مقبض قديم.
    // The connection comes from MaatDatabase every time, so a reset singleton (tests) leaves no
    // stale handle behind.
    private val connection: MaatDatabase get() = MaatDatabase.getInstance(context)

    fun countFavoriteRows(): Int {
        connection.readableDatabase.rawQuery("SELECT COUNT(*) FROM favorites", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }


    fun isFavorite(lawId: String, articleNumber: String): Boolean {
        connection.readableDatabase.rawQuery(
            "SELECT 1 FROM favorites WHERE law_id = ? AND article_number = ? LIMIT 1",
            arrayOf(lawId, articleNumber)
        ).use { c -> return c.moveToFirst() }
    }

    fun toggleFavorite(lawId: String, articleNumber: String): Boolean {
        if (isFavorite(lawId, articleNumber)) {
            connection.writableDatabase.delete(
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
        connection.writableDatabase.insertWithOnConflict(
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
        return ArticleRows.map(connection.readableDatabase.rawQuery(sql, null))
    }

    private fun ensureNotes() {
        connection.writableDatabase.execSQL(
            "CREATE TABLE IF NOT EXISTS article_notes (" +
                "law_id TEXT NOT NULL, article_number TEXT NOT NULL, note TEXT NOT NULL, updated_at INTEGER NOT NULL, " +
                "PRIMARY KEY(law_id, article_number))"
        )
    }


    fun getNote(lawId: String, articleNumber: String): String {
        ensureNotes()
        connection.readableDatabase.rawQuery(
            "SELECT note FROM article_notes WHERE law_id = ? AND article_number = ?", arrayOf(lawId, articleNumber)
        ).use { c -> return if (c.moveToFirst()) c.getString(0) else "" }
    }

    fun setNote(lawId: String, articleNumber: String, note: String) {
        ensureNotes()
        val text = note.trim()
        if (text.isEmpty()) {
            connection.writableDatabase.delete("article_notes", "law_id = ? AND article_number = ?", arrayOf(lawId, articleNumber))
            return
        }
        val v = ContentValues().apply {
            put("law_id", lawId); put("article_number", articleNumber); put("note", text); put("updated_at", System.currentTimeMillis())
        }
        connection.writableDatabase.insertWithOnConflict("article_notes", null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getNotedArticles(): List<LawArticle> {
        ensureNotes()
        val sql = "SELECT a.id, a.law_id, l.law_title, a.article_number, a.chapter, a.text, a.sort_order, " +
            "a.marker, a.note, a.amendment_text, l.status_line, l.status_warn, l.source_official, l.verification, l.last_verified_at, a.amend_history, l.source_url " +
            "FROM article_notes n " +
            "JOIN articles a ON a.law_id = n.law_id AND a.article_number = n.article_number " +
            "JOIN laws l ON l.law_id = a.law_id ORDER BY n.updated_at DESC"
        return ArticleRows.map(connection.readableDatabase.rawQuery(sql, null))
    }

    private fun ensureLessonSummaries() {
        connection.writableDatabase.execSQL(
            "CREATE TABLE IF NOT EXISTS lesson_summaries (" +
                "lesson_id TEXT NOT NULL PRIMARY KEY, summary TEXT NOT NULL, updated_at INTEGER NOT NULL)"
        )
    }


    fun getLessonSummary(lessonId: String): String {
        ensureLessonSummaries()
        connection.readableDatabase.rawQuery(
            "SELECT summary FROM lesson_summaries WHERE lesson_id = ?", arrayOf(lessonId)
        ).use { c -> return if (c.moveToFirst()) c.getString(0) else "" }
    }

    fun setLessonSummary(lessonId: String, summary: String) {
        ensureLessonSummaries()
        val text = summary.trim()
        if (text.isEmpty()) {
            connection.writableDatabase.delete("lesson_summaries", "lesson_id = ?", arrayOf(lessonId))
            return
        }
        val v = ContentValues().apply {
            put("lesson_id", lessonId); put("summary", text); put("updated_at", System.currentTimeMillis())
        }
        connection.writableDatabase.insertWithOnConflict("lesson_summaries", null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }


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
            connection.writableDatabase.insert("saved_memos", null, values)
        } else {
            connection.writableDatabase.update("saved_memos", values, "id = ?", arrayOf(memo.id.toString()))
            memo.id
        }
    }


    fun getMemos(): List<SavedMemo> {
        val out = ArrayList<SavedMemo>()
        connection.readableDatabase.rawQuery(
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
        connection.writableDatabase.delete("saved_memos", "id = ?", arrayOf(id.toString()))
    }
}
