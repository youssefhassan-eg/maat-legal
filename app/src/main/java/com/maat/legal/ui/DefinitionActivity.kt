package com.maat.legal.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import com.maat.legal.R
import com.maat.legal.lessons.DefinitionRepository
import com.maat.legal.ui.compose.DefinitionScreen

/**
 * شاشة تعريف واحد. تجيب التعريف من المستودع ثم ترسمه بالكومبوز؛ ولو التعريف غير موجود تقول
 * ذلك وتغلق نفسها. لا تُغيّر نصًا ولا تضيف شرحًا: العرض فقط. والخروج بسهم الشريط العلوي.
 *
 * One definition screen. It reads the entry from the repository and draws it in Compose; a missing
 * entry is said out loud and the screen closes. It never edits the wording or adds an explanation:
 * display only. The top bar's arrow is the only way out.
 */
class DefinitionActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(EXTRA_ID).orEmpty()
        val entry = DefinitionRepository.find(this, id)
        if (entry == null) {
            Toast.makeText(this, R.string.defs_missing, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        title = entry.term
        // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: backdrop, bar and content in a single composition.
        setScreenContent {
            DefinitionScreen(
                                    term = entry.term,
                                    definition = entry.definition,
                                    sourceLine = entry.sourceLine,
                                    verificationNote = entry.verificationNote,
                                    sourceUrl = entry.sourceUrl,
                                    onOpenSource = { openSource(entry.sourceUrl) }
                                )
        }
    }

    /**
     * يفتح صفحة المصدر في المتصفح، ولو مفيش متصفح يقول للمستخدم بدل ما يقع.
     * Opens the source page; if no browser can take it, the person is told instead of crashing.
     */
    private fun openSource(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            Toast.makeText(this, R.string.link_failed, Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        const val EXTRA_ID = "definition_id"
    }
}
