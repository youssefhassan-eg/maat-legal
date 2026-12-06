package com.maat.legal.util

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import com.maat.legal.data.LegalDatabaseHelper
import com.maat.legal.model.LawArticle
import java.io.File
import java.io.FileOutputStream

/**
 * Writes chosen articles to a PDF with the platform's own PdfDocument, no library.
 * Each entry is the same text the share button sends: status lines, citation, footnotes, source and the disclaimer.
 */
object PdfExport {
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 40

    data class Entry(val title: String, val body: String)

    fun entries(context: Context, articles: List<LawArticle>): List<Entry> {
        val db = LegalDatabaseHelper.getInstance(context)
        return articles.map { a ->
            val notes = db.getFootnotes(a.lawId, a.articleNumber)
            val foot = if (notes.isEmpty()) "" else "\n\n" +context.getString(com.maat.legal.R.string.footnotes_heading, toArabicDigitsOf(notes.size)) +":\n" + notes.joinToString("\n")
            Entry(
                "${a.lawTitle} - ${a.displayNumber}",
                a.statusBlock() + a.toCitation() + foot + "\n\n" + a.provenanceLines() +"\n\n" + context.getString(com.maat.legal.R.string.disclaimer)
            )
        }
    }

    /** Writes [entries] to [file] and returns the page count. */
    fun write(entries: List<Entry>, file: File, heading: String): Int {
        val doc = PdfDocument()
        val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 13f; color =0xFF000000.toInt() }
        val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 17f; typeface =Typeface.DEFAULT_BOLD; color = 0xFF000000.toInt() }
        val width = PAGE_W - 2 * MARGIN
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = MARGIN.toFloat()
        fun newPage() {
            page?.let { doc.finishPage(it) }
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
            y = MARGIN.toFloat()
        }
        fun layout(text: String, paint: TextPaint) = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
            .setLineSpacing(4f, 1f)
            .setIncludePad(false)
            .build()
        fun draw(l: StaticLayout) {
            for (i in 0 until l.lineCount) {
                val top = l.getLineTop(i).toFloat()
                val h = l.getLineBottom(i) - top
                if (page == null || y + h > PAGE_H - MARGIN) newPage()
                val c = page!!.canvas
                c.save()
                c.translate(MARGIN.toFloat(), y - top)
                c.clipRect(0f, top, width.toFloat(), top + h)
                l.draw(c)
                c.restore()
                y += h
            }
        }
        newPage()
        draw(layout(heading, title)); y += 12f
        entries.forEachIndexed { i, e ->
            if (i > 0) y += 18f
            draw(layout(e.title, title)); y += 6f
            draw(layout(e.body, body))
        }
        page?.let { doc.finishPage(it) }
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return pageNo
    }
}
