package com.maat.legal.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.Toast
import com.maat.legal.ui.BaseActivity
import com.maat.legal.R
import com.maat.legal.data.LegalDatabaseHelper
import com.maat.legal.databinding.ActivityMemoEditorBinding
import com.maat.legal.model.MemoTemplate
import com.maat.legal.model.SavedMemo
import com.maat.legal.util.AccessibilityHelper
import com.maat.legal.util.MemoText
import java.util.Calendar

/** Pick-a-template form with real input fields and a live preview. */
class MemoEditorActivity : BaseActivity() {

    private lateinit var binding: ActivityMemoEditorBinding
    private var template: MemoTemplate? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMemoEditorBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val id = intent.getStringExtra(EXTRA_TEMPLATE_ID).orEmpty()
        val tpl = LegalDatabaseHelper.getInstance(this).getTemplate(id)
        if (tpl == null) {
            finish()
            return
        }
        template = tpl
        title = tpl.title
        binding.editorHeading.text = getString(R.string.editor_heading) + ": " + tpl.title
        AccessibilityHelper.markHeading(binding.editorHeading)
        AccessibilityHelper.markHeading(binding.previewHeading)

        if (savedInstanceState == null) {
            binding.etRecipient.setText(tpl.defaultRecipientHint)
            binding.etDatePrefix.setText(R.string.default_date_prefix)
            val c = Calendar.getInstance()
            binding.etDate.setText("${c.get(Calendar.DAY_OF_MONTH)}/${c.get(Calendar.MONTH) + 1}/${c.get(Calendar.YEAR)}")
            val article = intent.getStringExtra(EXTRA_ARTICLE_TEXT).orEmpty()
            if (article.isNotEmpty()) {
                if (intent.getStringExtra(EXTRA_SLOT) == SLOT_FACTS) binding.etFacts.setText(article)
                else binding.etArticles.setText(article)
            }
        }

        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = updatePreview()
        }
        allFields().forEach { it.addTextChangedListener(watcher) }
        binding.btnSave.setOnClickListener { save() }
        binding.btnCopy.setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(getString(R.string.preview_heading), render()))
            Toast.makeText(this, R.string.memo_copied, Toast.LENGTH_SHORT).show()
        }
        updatePreview()
        AccessibilityHelper.focusFor(binding.editorHeading)
    }

    private fun allFields(): List<EditText> = listOf(
        binding.etRecipient, binding.etOrg, binding.etSenderName, binding.etCapacity,
        binding.etFacts, binding.etArticles, binding.etDatePrefix, binding.etDate
    )

    private fun values(): Map<String, String> = mapOf(
        "RECIPIENT" to binding.etRecipient.text.toString(),
        "ORGANIZATION" to binding.etOrg.text.toString(),
        "SENDER_NAME" to binding.etSenderName.text.toString(),
        "SENDER_CAPACITY" to binding.etCapacity.text.toString(),
        "FACTS" to binding.etFacts.text.toString(),
        "LEGAL_ARTICLES" to binding.etArticles.text.toString(),
        "DATE_PREFIX" to binding.etDatePrefix.text.toString(),
        "DATE_FULL" to binding.etDate.text.toString()
    )

    private fun render(): String {
        val t = template ?: return ""
        val v = values()
        return listOf(t.headerFormula, t.bodyStructure, t.closingFormula)
            .joinToString("\n\n") { MemoText.fill(this, it, v) }
    }

    private fun updatePreview() {
        binding.tvPreview.text = render()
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
        Thread {
            LegalDatabaseHelper.getInstance(applicationContext).saveMemo(memo)
            runOnUiThread {
                Toast.makeText(this, R.string.memo_saved, Toast.LENGTH_SHORT).show()
                finish()
            }
        }.start()
    }

    companion object {
        const val EXTRA_TEMPLATE_ID = "template_id"
        const val EXTRA_ARTICLE_TEXT = "article_text"
        const val EXTRA_SLOT = "slot"
        const val SLOT_ARTICLES = "articles"
        const val SLOT_FACTS = "facts"

        fun intent(context: Context, templateId: String, articleText: String? = null, slot: String = SLOT_ARTICLES): Intent =
            Intent(context, MemoEditorActivity::class.java)
                .putExtra(EXTRA_TEMPLATE_ID, templateId)
                .putExtra(EXTRA_ARTICLE_TEXT, articleText)
                .putExtra(EXTRA_SLOT, slot)
    }
}
