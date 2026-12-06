package com.maat.legal.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.maat.legal.R
import com.maat.legal.data.LegalDatabaseHelper
import com.maat.legal.model.MemoTemplate
import com.maat.legal.model.SavedMemo
import com.maat.legal.ui.compose.MaatTheme
import com.maat.legal.ui.compose.MemoEditorScreen
import com.maat.legal.ui.compose.MemoForm
import com.maat.legal.util.MemoText
import java.util.Calendar

/**
 * محرر المذكرة بقى Compose: الخانات والقيم بتتكتب في نفس الشاشة، والمعاينة بتتحدث مع كل حرف،
 * والحفظ والنسخ زي ما كانوا. النص القانوني والتمبلتات ما اتلمسوش، الشكل بس اللي اتغير.
 *
 * The memo editor is Compose now: the fields and their values live in the same screen, the preview
 * follows every keystroke, and save and copy behave as before. The legal wording and the templates
 * are untouched; only the screen changed.
 */
class MemoEditorActivity : BaseActivity() {

    private var template: MemoTemplate? = null

    /** خانة خانة في حالة واحدة، والمعاينة بتتبني منها هي كمان. */
    /** The fields in one state, and the preview is built from that same state. */
    private val form = mutableStateOf(MemoForm())
    private val preview = mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(EXTRA_TEMPLATE_ID).orEmpty()
        // القالب بيتقرا من قاعدة البيانات بره الخيط الرئيسي، والشاشة بتتبني لما يوصل.
        // The template is read from the database off the main thread, and the screen is built when
        // it arrives.
        com.maat.legal.util.AppExecutors.diskIO.execute {
            val tpl = runCatching { LegalDatabaseHelper.getInstance(this).getTemplate(id) }.getOrNull()
            com.maat.legal.util.AppExecutors.main {
                if (isFinishing || isDestroyed) return@main
                if (tpl == null) {
                    finish()
                    return@main
                }
                template = tpl
                title = tpl.title

                if (savedInstanceState == null) {
                    val c = Calendar.getInstance()
                    var f = MemoForm(
                        recipient = tpl.defaultRecipientHint,
                        datePrefix = getString(R.string.default_date_prefix),
                        date = "${c.get(Calendar.DAY_OF_MONTH)}/${c.get(Calendar.MONTH) +1}/${c.get(Calendar.YEAR)}"
                    )
                    val article = intent.getStringExtra(EXTRA_ARTICLE_TEXT).orEmpty()
                    if (article.isNotEmpty()) {
                        f = if (intent.getStringExtra(EXTRA_SLOT) == SLOT_FACTS) f.copy(facts =article)
                        else f.copy(articles = article)
                    }
                    form.value = f
                }
                preview.value = render()

                val root = ComposeView(this).apply {
                    setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                    setContent {
                        MaatTheme {
                            MemoEditorScreen(
                                heading = getString(R.string.editor_heading) + ": " + tpl.title,
                                form = form.value,
                                preview = preview.value,
                                onFormChange = {
                                    form.value = it
                                    preview.value = render()
                                },
                                onSave = { save() },
                                onCopy = { copy() }
                            )
                        }
                    }
                }
                setContentView(root)
                loaded = true
            }
        }
    }

    /** صح لما القالب يوصل والشاشة تتبني. / True once the template is in and the screen is built. */
    internal var loaded: Boolean = false
        private set

    private fun values(): Map<String, String> {
        val f = form.value
        return mapOf(
            "RECIPIENT" to f.recipient,
            "ORGANIZATION" to f.organization,
            "SENDER_NAME" to f.senderName,
            "SENDER_CAPACITY" to f.capacity,
            "FACTS" to f.facts,
            "LEGAL_ARTICLES" to f.articles,
            "DATE_PREFIX" to f.datePrefix,
            "DATE_FULL" to f.date
        )
    }

    private fun render(): String {
        val t = template ?: return ""
        val v = values()
        return listOf(t.headerFormula, t.bodyStructure, t.closingFormula)
            .joinToString("\n\n") { MemoText.fill(this, it, v) }
    }

    private fun copy() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(getString(R.string.preview_heading), render()))
        Toast.makeText(this, R.string.memo_copied, Toast.LENGTH_SHORT).show()
    }

    private fun save() {
        val t = template ?: return
        val v = values()
        val parts = v.getValue("DATE_FULL").trim().split("/")
        val org = v.getValue("ORGANIZATION").trim()
        val memo = SavedMemo(
            templateId = t.templateId,
            title = if (org.isEmpty()) t.title else t.title + " - " + org,
            senderName = v.getValue("SENDER_NAME"),
            senderCapacity = v.getValue("SENDER_CAPACITY"),
            organization = org,
            recipient = v.getValue("RECIPIENT"),
            facts = v.getValue("FACTS"),
            attachedArticles = v.getValue("LEGAL_ARTICLES"),
            datePrefix = v.getValue("DATE_PREFIX"),
            dateDay = parts.getOrElse(0) { "" },
            dateMonth = parts.getOrElse(1) { "" },
            dateYear = parts.getOrElse(2) { "" },
            fullRenderedText = render()
        )
        com.maat.legal.util.AppExecutors.diskIO.execute {
            LegalDatabaseHelper.getInstance(applicationContext).saveMemo(memo)
            runOnUiThread {
                Toast.makeText(this, R.string.memo_saved, Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    companion object {
        const val EXTRA_TEMPLATE_ID = "template_id"
        const val EXTRA_ARTICLE_TEXT = "article_text"
        const val EXTRA_SLOT = "slot"
        const val SLOT_ARTICLES = "articles"
        const val SLOT_FACTS = "facts"

        fun intent(context: Context, templateId: String, articleText: String? = null, slot:String = SLOT_ARTICLES): Intent =
            Intent(context, MemoEditorActivity::class.java)
                .putExtra(EXTRA_TEMPLATE_ID, templateId)
                .putExtra(EXTRA_ARTICLE_TEXT, articleText)
                .putExtra(EXTRA_SLOT, slot)
    }
}
