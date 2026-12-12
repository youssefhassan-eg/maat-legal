package com.maat.legal.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.maat.legal.R
import com.maat.legal.model.MemoTemplate
import com.maat.legal.model.SavedMemo
import com.maat.legal.ui.compose.MemoEditorScreen
import com.maat.legal.ui.compose.MemoForm
import com.maat.legal.util.MemoText
import dagger.hilt.android.AndroidEntryPoint
import java.util.Calendar
import kotlinx.coroutines.launch

/**
 * محرر المذكرة بقى Compose: الخانات والقيم بتتكتب في نفس الشاشة، والمعاينة بتتحدث مع كل حرف،
 * والحفظ والنسخ زي ما كانوا. النص القانوني والتمبلتات ما اتلمسوش، الشكل بس اللي اتغير.
 */
@AndroidEntryPoint
class MemoEditorActivity : BaseActivity() {

    /**
     * صاحب النص: بيكتب كل خانة في الحالة المحفوظة مع كل تعديل، فإعادة الشاشة أو موت العملية مش
     * بيضيّعوا اللي المستخدم كتبه.
     *
     * The owner of the text: it writes every field into the saved state on every edit, so a rebuilt
     * screen or a killed process does not lose what the user wrote.
     */
    private val viewModel: MemoEditorViewModel by viewModels()

    private var template: MemoTemplate? = null

    /** خانة خانة في حالة واحدة، والمعاينة بتتبني منها هي كمان. */
    private val form = mutableStateOf(MemoForm())
    private val preview = mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // النص المحفوظ بيتحط على الشاشة من أول لحظة، قبل قراءة القالب: إعادة الشاشة (تغيير ثيم أو
        // خط أو دوران) أو قراءة قالب اتأخرت أو فشلت مايضيّعوش اللي المستخدم كتبه.
        // The saved text is on the screen from the first moment, before the template is read: a
        // rebuilt screen (theme, font or rotation) or a slow or failed template read never loses
        // what the user wrote.
        form.value = viewModel.form.value
        val id = intent.getStringExtra(EXTRA_TEMPLATE_ID).orEmpty()
        // القالب بيتقرا من قاعدة البيانات بره الخيط الرئيسي، والشاشة بتتبني لما يوصل.
        // The template is read from the database off the main thread, and the screen is built when
        // it arrives.
        com.maat.legal.util.AppExecutors.diskIO.execute {
            val tpl = runCatching { com.maat.legal.data.Db.content(this).getTemplate(id) }.getOrNull()
            com.maat.legal.util.AppExecutors.main {
                if (isFinishing || isDestroyed) return@main
                if (tpl == null) {
                    finish()
                    return@main
                }
                template = tpl
                title = tpl.title

                // القيم الافتراضية بتتحط مرة واحدة في عمر المذكرة، ولو فيه نص محفوظ هو اللي بيفضل.
                // The defaults are set once in the memo's life, and any saved text is what stays.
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
                viewModel.startWith(f)
                form.value = viewModel.form.value
                preview.value = render()

                // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
                // The screen is on one Compose host: backdrop, bar and content in a single composition.
                setScreenContent {
                    MemoEditorScreen(
                        heading = getString(R.string.editor_heading) + ": " + tpl.title,
                        form = form.value,
                        preview = preview.value,
                        onFormChange = { viewModel.setForm(it) },
                        onSave = { save() },
                        onCopy = { copy() }
                    )
                }
                loaded = true
                lifecycleScope.launch {
                    repeatOnLifecycle(Lifecycle.State.STARTED) {
                        viewModel.form.collect { showForm(it) }
                    }
                }
            }
        }
    }

    /**
     * نفس الطريق اللي الشاشة بتمشيه لما خانة تتغير: النص بيتحفظ في الحالة الأولى، وبعدها المعاينة
     * بتتبني من جديد. الاختبار بيدخل من هنا عشان يفحص إعادة الشاشة وموت العملية.
     *
     * The same path the screen takes when a field changes: the text is saved into the state first,
     * then the preview is built again. The test enters here to check a rebuild and a process death.
     */
    internal fun editForTest(form: MemoForm) = viewModel.setForm(form)

    /** الخانات زي ما الشاشة شايفاها دلوقتي. / The fields as the screen sees them right now. */
    internal val formNow: MemoForm get() = form.value

    /** الخانات والمعاينة اللي الشاشة بترسمهم دلوقتي. / The fields and preview the screen draws now. */
    private fun showForm(f: MemoForm) {
        form.value = f
        preview.value = render()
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
            com.maat.legal.data.Db.user(applicationContext).saveMemo(memo)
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
