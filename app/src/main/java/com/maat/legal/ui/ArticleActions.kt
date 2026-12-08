package com.maat.legal.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.maat.legal.R
import com.maat.legal.databinding.SheetArticleActionsBinding
import com.maat.legal.model.LawArticle
import com.maat.legal.util.toArabicDigits

/** The article dialog (text, favorite, more actions) shared by search and favorites. */object ArticleActions {

    /** Set by the screen that opens an article so it can refresh when a favorite changes. */
    var onFavoriteChanged: (() -> Unit)? = null

    fun showArticle(context: Context, article: LawArticle, onFavoriteChanged: () -> Unit = {}) {
        com.maat.legal.data.PreferencesManager(context).lastRead = article.lawId + "|" +article.articleNumber
        this.onFavoriteChanged = onFavoriteChanged
        context.startActivity(ArticleActivity.intent(context, article))
    }

    /** One part of the article: its tag and the exact words shown for it. */
    data class ArticlePart(val tag: String, val text: String)

    /**
     * The article broken into the parts the reader hears in order. The Compose screen and the
     * XML column both take their words from here, so the two can never drift apart.
     */
    fun articleParts(context: Context, article: LawArticle): List<ArticlePart> {
        val user = com.maat.legal.data.Db.user(context)
        val out = ArrayList<ArticlePart>()
        val note = user.getNote(article.lawId, article.articleNumber)
        if (note.isNotBlank()) out += ArticlePart("my_note", context.getString(R.string.note_shown, note))
        out += ArticlePart("status", article.statusBlock())
        if (com.maat.legal.data.Db.updates(context).hasArticleUpdate(article.lawId, article.articleNumber)) {
            out += ArticlePart("update_marker", context.getString(R.string.article_updated_marker))
        }
        out += ArticlePart("body", article.bodyText)
        val footnotes = footnoteBlock(context, article)
        if (footnotes.isNotBlank()) out += ArticlePart("footnotes", footnotes.trim())
        val amendment = article.amendmentLine()
        if (amendment.isNotBlank()) out += ArticlePart("amendment", amendment.trim())
        val provenance = article.provenanceLines()
        if (provenance.isNotBlank()) out += ArticlePart("provenance", provenance.trim())
        out += ArticlePart("disclaimer", context.getString(R.string.disclaimer))
        if (article.lawSourceUrl.isNotBlank()) out += ArticlePart("gazette_link", context.getString(R.string.gazette_link))
        return out.filter { it.text.isNotBlank() }
    }

    /** Opens the page the law's text was read from. */
    fun openGazette(context: Context, url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
        } catch (e: Exception) {
            Toast.makeText(context, R.string.link_failed, Toast.LENGTH_SHORT).show()
        }
    }

    /** The article body as one column of focusable parts, without any scroll container. */
    fun contentColumn(context: Context, article: LawArticle): android.view.View {
        val dp = context.resources.displayMetrics.density
        val col = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(0, 0, 0, (8 * dp).toInt())
        }
        val tv = android.util.TypedValue()
        context.theme.resolveAttribute(android.R.attr.textColorPrimary, tv, true)
        articleParts(context, article).forEach { part ->
            if (part.tag == "gazette_link") {
                col.addView(gazetteLink(context, article.lawSourceUrl))
                return@forEach
            }
            col.addView(android.widget.TextView(context).apply {
                tag = part.tag
                text = part.text
                textSize = 18f
                setTextColor(if (tv.resourceId != 0) context.getColor(tv.resourceId) else tv.data)
                isFocusable = true
                importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_YES
                minHeight = (56 * dp).toInt()
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
            })
        }
        return col
    }

    /** "راجع الجريدة الرسمية" as a real link to the page the law was read from. */
    private fun gazetteLink(context: Context, url: String): android.view.View {
        val dp = context.resources.displayMetrics.density
        val tv = android.widget.TextView(context)
        tv.tag = "gazette_link"
        tv.text = context.getString(R.string.gazette_link)
        tv.textSize = 18f
        tv.isFocusable = true
        tv.minHeight = (56 * dp).toInt()
        tv.gravity = android.view.Gravity.CENTER_VERTICAL
        tv.paintFlags = tv.paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
        tv.setTextColor(themeColor(context, com.maat.legal.R.attr.maatAccent2))
        tv.contentDescription = context.getString(R.string.gazette_link_desc)
        tv.setOnClickListener { openGazette(context, url) }
        return tv
    }

    private fun themeColor(context: Context, attr: Int): Int {
        val a = context.theme.obtainStyledAttributes(intArrayOf(attr))
        val c = a.getColor(0, 0)
        a.recycle()
        return c
    }

    /** One focusable TextView per part, so TalkBack reads the amendment line as its own sentence. */
    fun articleView(context: Context, article: LawArticle): android.view.View =android.widget.ScrollView(context).apply { addView(contentColumn(context, article)) }

    /** Footnotes as separate lines after the article text, never mixed into it. */
    private fun footnoteBlock(context: Context, article: LawArticle): String {
        val notes = com.maat.legal.data.Db.content(context).getFootnotes(article.lawId, article.articleNumber)
        if (notes.isEmpty()) return ""
        return "\n\n" + context.getString(R.string.footnotes_heading, notes.size.toArabicDigits()) + ":\n" + notes.joinToString("\n")
    }

    fun showSheet(context: Context, article: LawArticle) {
        // الحواشي بتتقرا من قاعدة البيانات مرة واحدة قبل ما الورقة تفتح، مش عند كل ضغطة نسخ أو مشاركة.
        // The footnotes are read from the database once before the sheet opens, not on every copy or
        // share press.
        com.maat.legal.util.AppExecutors.diskIO.execute {
            val footnotes = runCatching { footnoteBlock(context, article) }.getOrDefault("")
            com.maat.legal.util.AppExecutors.main { showSheetWith(context, article, footnotes) }
        }
    }

    private fun showSheetWith(context: Context, article: LawArticle, footnotes: String) {
        val sheet = BottomSheetDialog(context)
        val b = SheetArticleActionsBinding.inflate(android.view.LayoutInflater.from(context))
        sheet.setContentView(b.root)
        b.actCopy.setOnClickListener {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(article.displayNumber, article.statusBlock() + article.toCitation() + footnotes + "\n\n" +article.provenanceLines() + "\n\n" + context.getString(R.string.disclaimer)))
            Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show()
            sheet.dismiss()
        }
        b.actShare.setOnClickListener {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, article.statusBlock() + article.toCitation() +footnotes + "\n\n" + article.provenanceLines() + "\n\n" +context.getString(R.string.disclaimer))
            }
            context.startActivity(
                Intent.createChooser(send, context.getString(R.string.share_chooser))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            sheet.dismiss()
        }
        b.actNote.setOnClickListener {
            sheet.dismiss()
            editNote(context, article)
        }
        b.actMemo.setOnClickListener {
            sheet.dismiss()
            chooseTemplate(context, article)
        }
        sheet.setOnShowListener { com.maat.legal.util.AccessibilityHelper.focusFor(b.sheetTitle) }
        sheet.show()
    }

    /** A personal note on one article, kept on the device. Saving an empty note removes it.*/
    fun editNote(context: Context, article: LawArticle, onSaved: () -> Unit = {}) {
        // الملاحظة المحفوظة بتتقرا بره الخيط الرئيسي، والحوار بيفتح عليها.
        // The saved note is read off the main thread, and the dialog opens with it.
        com.maat.legal.util.AppExecutors.diskIO.execute {
            val existing = runCatching {
                com.maat.legal.data.Db.user(context).getNote(article.lawId, article.articleNumber)
            }.getOrDefault("")
            com.maat.legal.util.AppExecutors.main { showNoteDialog(context, article, existing, onSaved) }
        }
    }

    private fun showNoteDialog(context: Context, article: LawArticle, existing: String, onSaved: () -> Unit) {
        val db = com.maat.legal.data.Db.user(context)
        val dp = context.resources.displayMetrics.density
        val field = android.widget.EditText(context).apply {
            tag = "note_field"
            hint = context.getString(R.string.note_hint)
            contentDescription = context.getString(R.string.note_field_desc, article.lawTitle, article.displayNumber)
            setText(existing)
            minLines = 4
            minHeight = (56 * dp).toInt()
            gravity = android.view.Gravity.TOP or android.view.Gravity.START
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        val box = android.widget.FrameLayout(context).apply { setPadding((20 * dp).toInt(), (8 * dp).toInt(), (20 * dp).toInt(), 0); addView(field) }
        AlertDialog.Builder(context)
            .setTitle(context.getString(R.string.note_title, article.lawTitle, article.displayNumber))
            .setView(box)
            .setPositiveButton(R.string.note_save) { _, _ ->
                val text = field.text.toString()
                // الحفظ بره الخيط الرئيسي، والرسالة والحدث بعد ما يرجع.
                // The save runs off the main thread; the toast and the callback follow when it returns.
                com.maat.legal.util.AppExecutors.diskIO.execute {
                    runCatching { db.setNote(article.lawId, article.articleNumber, text) }
                    com.maat.legal.util.AppExecutors.main {
                        Toast.makeText(context, if (text.isBlank()) R.string.note_removed else R.string.note_saved, Toast.LENGTH_SHORT).show()
                        onSaved()
                    }
                }
            }
            .setNegativeButton(R.string.close, null)
            .show()
    }

    private fun chooseTemplate(context: Context, article: LawArticle) {
        // قايمة القوالب بتتقرا بره الخيط الرئيسي، والحوار بيفتح عليها.
        // The template list is read off the main thread, and the dialog opens with it.
        com.maat.legal.util.AppExecutors.diskIO.execute {
            val templates = runCatching { com.maat.legal.data.Db.content(context).getTemplates(null) }.getOrDefault(emptyList())
            com.maat.legal.util.AppExecutors.main { showTemplateDialog(context, article, templates) }
        }
    }

    private fun showTemplateDialog(context: Context, article: LawArticle, templates: List<com.maat.legal.model.MemoTemplate>) {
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
