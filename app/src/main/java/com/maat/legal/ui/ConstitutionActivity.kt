package com.maat.legal.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import com.maat.legal.R
import com.maat.legal.data.ConstitutionDoc
import com.maat.legal.data.ForeignConstitutionIndex
import com.maat.legal.data.UsConstitutionStore
import com.maat.legal.ui.compose.ConstitutionReaderActions
import com.maat.legal.ui.compose.ConstitutionReaderScreen
import com.maat.legal.ui.compose.ConstitutionReaderUiState
import com.maat.legal.util.AppExecutors
import com.maat.legal.util.ConstitutionText
import com.maat.legal.util.toArabicDigits

/**
 * قارئ دستور واحد: النص الإنجليزي كامل، وبحث برقم المادة أو بالاسم الإنجليزي، وتاريخ آخر تعديل
 * والمصدر الرسمي فوق. النص بيتقري من الجهاز (مضمّن أو منزّل)، فالشاشة دي بتشتغل من غير نت.
 *
 * One constitution's reader: the whole English text, search by article number or English name, and
 * the last-amendment date with the official source above it. The text is read from the device
 * (bundled or downloaded), so this screen works with no network.
 */
class ConstitutionActivity : BaseActivity() {

    internal lateinit var uiState: ConstitutionReaderUiState

    internal lateinit var actions: ConstitutionReaderActions

    /** وحدات النص كاملة، قبل أي تصفية. / The text's whole units, before any filtering. */
    internal var paragraphs: List<String> = emptyList()
        private set

    private var sourceUrl: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = intent.getStringExtra(EXTRA_NAME).orEmpty().ifBlank { getString(R.string.foreign_title) }
        uiState = ConstitutionReaderUiState(
            noticeTitle = getString(R.string.foreign_notice_title),
            notice = getString(R.string.foreign_notice),
            searchHint = getString(R.string.reader_search_hint),
            arabicHint = getString(R.string.reader_arabic_hint),
            emptyLine = getString(R.string.reader_empty),
            sourceLabel = getString(R.string.reader_source)
        )
        actions = Actions()
        setScreenContent { ConstitutionReaderScreen(uiState, actions) }
        load(intent.getStringExtra(EXTRA_CODE).orEmpty())
    }

    /** النص من الجهاز بره الخيط الرئيسي، والشاشة بتترسم فاضية وبعدين تتملى. */
    /** The text from the device off the main thread; the screen draws empty and fills in. */
    private fun load(code: String) {
        AppExecutors.diskIO.execute {
            val index = ForeignConstitutionIndex.load(this)
            val doc = index?.all?.firstOrNull { it.code == code }
            val text = doc?.let { UsConstitutionStore.text(this, it) }
            val units = text?.let { ConstitutionText.paragraphs(it) } ?: emptyList()
            AppExecutors.main {
                if (doc == null || isFinishing || isDestroyed) return@main
                sourceUrl = doc.source
                uiState.sourceUrl = doc.source
                uiState.amendedLine = amendedLine(doc)
                paragraphs = units
                showAll()
            }
        }
    }

    /**
     * تاريخ آخر تعديل كما في المصدر الرسمي: النص اللي فيه زي ما هو، أو «غير مذكور في المصدر الرسمي»
     * لو المصدر مايذكرش تاريخ. مفيش تاريخ بيتحسب ولا بيتخمّن.
     *
     * The last-amendment line as the official source states it: its text as it is, or "not stated in
     * the official source" when it names none. No date is computed or guessed.
     */
    private fun amendedLine(doc: ConstitutionDoc): String {
        val value = doc.amended.ifBlank { getString(R.string.foreign_amended_unknown) }
        return getString(R.string.foreign_amended_line, value)
    }

    private fun showAll() {
        uiState.arabicQuery = false
        uiState.lines = paragraphs
        uiState.countLine = getString(R.string.reader_count, paragraphs.size.toArabicDigits())
    }

    private fun search(query: String) {
        val q = query.trim()
        if (q.isEmpty()) {
            showAll()
            return
        }
        // استعلام عربي: الشاشة بتقول إن البحث في النصوص الإنجليزية بس، وما بترجّعش «مفيش نتيجة» من
        // غير سبب. / An Arabic query: the screen says search works on the English texts only, instead
        // of answering "no results" with no reason.
        if (ConstitutionText.hasArabicLetters(q)) {
            uiState.arabicQuery = true
            uiState.lines = emptyList()
            uiState.countLine = ""
            return
        }
        uiState.arabicQuery = false
        val hits = ConstitutionText.find(paragraphs, q)
        uiState.lines = hits.map { paragraphs[it] }
        uiState.countLine = getString(R.string.reader_count, hits.size.toArabicDigits())
    }

    private inner class Actions : ConstitutionReaderActions {
        override fun onQueryChange(text: String) {
            uiState.query = text
            search(text)
        }

        override fun onOpenSource() {
            if (sourceUrl.isBlank()) return
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(sourceUrl)))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this@ConstitutionActivity, R.string.link_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    companion object {
        private const val EXTRA_CODE = "constitution_code"
        private const val EXTRA_NAME = "constitution_name"

        /** نية فتح قارئ دستور: رمزه واسمه، فالاسم بيبان في الشريط من غير قراية على الخيط الرئيسي. */
        /** The intent that opens a reader: its code and name, so the bar has a title with no main-thread read. */
        fun intent(context: Context, doc: ConstitutionDoc): Intent =
            Intent(context, ConstitutionActivity::class.java)
                .putExtra(EXTRA_CODE, doc.code)
                .putExtra(EXTRA_NAME, doc.name)
    }
}
