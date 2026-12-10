package com.maat.legal.ui

import android.os.Bundle
import android.widget.Toast
import com.maat.legal.R
import com.maat.legal.lessons.DefinitionRepository
import com.maat.legal.ui.compose.DefinitionScreen

/**
 * شاشة تعريف واحد. تجيب التعريف من المستودع ثم ترسمه بالكومبوز؛ ولو التعريف غير موجود تقول
 * ذلك وتغلق نفسها. لا تُغيّر نصًا ولا تضيف شرحًا: العرض فقط. والخروج بسهم الشريط العلوي.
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
     * يفتح صفحة المصدر في المتصفح، ولو مفيش متصفح أو الرابط مش رابط ويب بيقول للمستخدم.
     * Opens the source page; a missing browser or a link that is not a web address is reported.
     */
    private fun openSource(url: String) {
        ExternalLink.open(this, url)
    }

    companion object {
        const val EXTRA_ID = "definition_id"
    }
}
