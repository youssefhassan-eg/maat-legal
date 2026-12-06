package com.maat.legal.data

import android.database.Cursor
import com.maat.legal.model.LawArticle

/**
 * تحويل صفوف جدول المواد لكائنات مادة، في مكان واحد بيتشارك فيه مخزن المحتوى ومخزن البحث.
 *
 * Turning article rows into article objects, in one place shared by the content store and the
 * search store.
 */
internal object ArticleRows {

    internal fun map(c: Cursor): List<LawArticle> {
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
}
