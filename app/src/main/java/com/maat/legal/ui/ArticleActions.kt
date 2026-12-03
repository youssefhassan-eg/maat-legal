package com.maat.legal.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.maat.legal.R
import com.maat.legal.data.LegalDatabaseHelper
import com.maat.legal.databinding.SheetArticleActionsBinding
import com.maat.legal.model.LawArticle

/** The article dialog (text, favorite, more actions) shared by search and favorites. */
object ArticleActions {

    fun showArticle(context: Context, article: LawArticle, onFavoriteChanged: () -> Unit = {}) {
        val db = LegalDatabaseHelper.getInstance(context)
        val isFav = db.isFavorite(article.lawId, article.articleNumber)
        AlertDialog.Builder(context)
            .setTitle("${article.lawTitle} - ${article.displayNumber}")
            .setView(articleView(context, article))
            .setPositiveButton(if (isFav) R.string.remove_favorite else R.string.add_favorite) { _, _ ->
                val added = db.toggleFavorite(article.lawId, article.articleNumber)
                Toast.makeText(
                    context,
                    if (added) R.string.favorite_added else R.string.favorite_removed,
                    Toast.LENGTH_SHORT
                ).show()
                onFavoriteChanged()
            }
            .setNeutralButton(R.string.more_actions) { _, _ -> showSheet(context, article) }
            .setNegativeButton(R.string.close, null)
            .show()
    }

    /** One focusable TextView per part, so TalkBack reads the amendment line as its own sentence. */
    fun articleView(context: Context, article: LawArticle): android.view.View {
        val dp = context.resources.displayMetrics.density
        val col = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding((20 * dp).toInt(), (8 * dp).toInt(), (20 * dp).toInt(), (8 * dp).toInt())
        }
        val tv = android.util.TypedValue()
        context.theme.resolveAttribute(android.R.attr.textColorPrimary, tv, true)
        fun part(tag: String, t: String) {
            if (t.isBlank()) return
            col.addView(android.widget.TextView(context).apply {
                this.tag = tag
                text = t.trim()
                textSize = 17f
                setTextColor(if (tv.resourceId != 0) context.getColor(tv.resourceId) else tv.data)
                isFocusable = true
                importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_YES
                minHeight = (56 * dp).toInt()
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
            })
        }
        part("status", article.statusBlock())
        part("body", article.bodyText)
        part("footnotes", footnoteBlock(context, article))
        part("amendment", article.amendmentLine())
        part("provenance", article.provenanceLines())
        part("disclaimer", context.getString(R.string.disclaimer))
        return android.widget.ScrollView(context).apply { addView(col) }
    }

    /** Footnotes as separate lines after the article text, never mixed into it. */
    private fun footnoteBlock(context: Context, article: LawArticle): String {
        val notes = LegalDatabaseHelper.getInstance(context).getFootnotes(article.lawId, article.articleNumber)
        if (notes.isEmpty()) return ""
        return "\n\n" + context.getString(R.string.footnotes_heading, com.maat.legal.util.toArabicDigitsOf(notes.size)) + ":\n" + notes.joinToString("\n")
    }

    private fun showSheet(context: Context, article: LawArticle) {
        val sheet = BottomSheetDialog(context)
        val b = SheetArticleActionsBinding.inflate(android.view.LayoutInflater.from(context))
        sheet.setContentView(b.root)
        b.actCopy.setOnClickListener {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(article.displayNumber, article.statusBlock() + article.toCitation() + footnoteBlock(context, article) + "\n\n" + article.provenanceLines() + "\n\n" + context.getString(R.string.disclaimer)))
            Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show()
            sheet.dismiss()
        }
        b.actShare.setOnClickListener {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, article.statusBlock() + article.toCitation() + footnoteBlock(context, article) + "\n\n" + article.provenanceLines() + "\n\n" + context.getString(R.string.disclaimer))
            }
            context.startActivity(
                Intent.createChooser(send, context.getString(R.string.share_chooser))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            sheet.dismiss()
        }
        b.actMemo.setOnClickListener {
            sheet.dismiss()
            chooseTemplate(context, article)
        }
        sheet.setOnShowListener { com.maat.legal.util.AccessibilityHelper.focusFor(b.sheetTitle) }
        sheet.show()
    }

    private fun chooseTemplate(context: Context, article: LawArticle) {
        val templates = LegalDatabaseHelper.getInstance(context).getTemplates(null)
        if (templates.isEmpty()) {
            Toast.makeText(context, R.string.no_templates, Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(context)
            .setTitle(R.string.choose_template)
            .setItems(templates.map { it.title }.toTypedArray()) { _, which ->
                chooseSlot(context, article, templates[which].templateId)
            }
            .setNegativeButton(R.string.close, null)
            .show()
    }

    private fun chooseSlot(context: Context, article: LawArticle, templateId: String) {
        val labels = arrayOf(
            context.getString(R.string.slot_articles),
            context.getString(R.string.slot_facts)
        )
        AlertDialog.Builder(context)
            .setTitle(R.string.choose_slot)
            .setItems(labels) { _, which ->
                context.startActivity(
                    MemoEditorActivity.intent(
                        context, templateId, article.toCitation(),
                        if (which == 0) MemoEditorActivity.SLOT_ARTICLES else MemoEditorActivity.SLOT_FACTS
                    )
                )
            }
            .setNegativeButton(R.string.close, null)
            .show()
    }
}
