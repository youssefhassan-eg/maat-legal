package com.maat.legal.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.maat.legal.util.ArabicTextNormalizer

/**
 * تصحيحات النصوص المنشورة: بتتكتب في article_updates وبترجع تتحط على المواد بعد أي إعادة تحميل
 * للمحتوى، عشان نص اتصحح ما يرجعش للنسخة القديمة.
 *
 * The published text corrections: they are written into article_updates and put back on the articles
 * after a content re-seed, so a corrected text never falls back to the old one.
 */
class ContentUpdateStore(base: Context) {

    private val context: Context = base.applicationContext

    private val connection: MaatDatabase get() = MaatDatabase.getInstance(context)

    // التصحيح محتاج يعرف إذا كان القانون موجود وترتيب المادة الجديدة، والاتنين في مخزن المحتوى.
    // A correction needs to know whether the law exists and the sort order of a new article, and both
    // live in the content store.
    private val content: ContentStore get() = Db.content(context)


    private fun ensureUpdates() {
        connection.writableDatabase.execSQL(
            "CREATE TABLE IF NOT EXISTS article_updates (" +
                "law_id TEXT NOT NULL, " +
                "article_number TEXT NOT NULL, " +
                "text TEXT NOT NULL, " +
                "version INTEGER NOT NULL DEFAULT 0, " +
                "PRIMARY KEY(law_id, article_number))"
        )
    }

    fun applyLawUpdate(version: Int, items: List<com.maat.legal.data.LawUpdate.Item>): Int {
        ensureUpdates()
        val db = connection.writableDatabase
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
                if (changed == 0 && item.chapter.isNotBlank() && content.lawExists(item.lawId)) {
                    val order = if (item.sortOrder >= 0) item.sortOrder else content.nextSortOrder(item.lawId)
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

    fun hasArticleUpdate(lawId: String, articleNumber: String): Boolean {
        ensureUpdates()
        connection.readableDatabase.rawQuery(
            "SELECT 1 FROM article_updates WHERE law_id = ? AND article_number = ? LIMIT 1",
            arrayOf(lawId, articleNumber)
        ).use { c -> return c.moveToNext() }
    }

    fun applyStoredUpdates(): Int {
        ensureUpdates()
        val rows = ArrayList<Triple<String, String, String>>()
        connection.readableDatabase.rawQuery("SELECT law_id, article_number, text FROM article_updates", null).use { c ->
            while (c.moveToNext()) rows.add(Triple(c.getString(0), c.getString(1), c.getString(2)))
        }
        if (rows.isEmpty()) return 0
        val db = connection.writableDatabase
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
}
