package com.maat.legal.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.maat.legal.BuildConfig
import com.maat.legal.R
import com.maat.legal.update.ReleaseInfo
import com.maat.legal.update.ReleaseNotes
import com.maat.legal.update.UpdateCenter
import com.maat.legal.update.UpdateText
import com.maat.legal.ui.compose.UpdatePromptActions
import com.maat.legal.ui.compose.UpdatePromptScreen
import com.maat.legal.ui.compose.UpdatePromptUi
import com.maat.legal.util.toArabicDigits

/**
 * سؤال التحديث عند فتح التطبيق: عنوان، ورقم النسخة، و«الجديد في النسخة» بالجديد والإصلاحات، وبعدهم
 * «نعم» أو «لا».
 *
 * «نعم» بتفتح شاشة التنزيل ([UpdateActivity]) بالعدّاد وسؤال التثبيت، و«لا» بتقفل الشاشة كلها
 * والتطبيق بيكمل شغله في مكانه — مفيش أي توجيه للإعدادات، ومفيش سؤال تاني في نفس الفتحة.
 *
 * The update question on launch: a heading, the version name, "what is new in this version" with the
 * additions and the fixes, and then "yes" or "no".
 *
 * "Yes" opens the download screen ([UpdateActivity]) with its counter and install question, and "no"
 * closes the whole screen while the app carries on where it was — with no direction to the settings
 * screen at all, and no second asking in the same run.
 */
class UpdatePromptActivity : BaseActivity() {

    /** الحالة اللي الشاشة بترسمها. / The state the screen draws. */
    internal var ui by mutableStateOf(
        UpdatePromptUi(
            heading = "",
            versionText = "",
            question = "",
            notesHeading = "",
            notes = emptyList(),
            notesUnavailable = null
        )
    )
        private set

    /** الإصدار اللي الشاشة بتسأل عليه. / The release the screen asks about. */
    internal var info: ReleaseInfo? = null
        private set

    /** ضغطة واحدة بس: «نعم» أو «لا»، مش الاتنين. / One press only: "yes" or "no", not both. */
    private var answered = false

    private val actions = object : UpdatePromptActions {
        override fun onYes() = accept()

        override fun onNo() = decline()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.update_screen_title)
        info = infoFrom(intent)
        ui = promptFor(info)
        setScreenContent { UpdatePromptScreen(ui, actions) }
    }

    /**
     * «لا»: الشاشة بتقفل والتطبيق بيكمل شغله، والسؤال مابيرجعش في نفس الفتحة. مفيش أي شاشة تانية
     * بتتفتح، ولا الإعدادات.
     *
     * "No": the screen closes, the app carries on, and the question does not come back in the same
     * run. No other screen opens, the settings screen included.
     */
    internal fun decline() {
        if (answered) return
        answered = true
        UpdateCenter.markPromptDeclined()
        finish()
    }

    /**
     * «نعم»: شاشة التنزيل، وبعدها الشاشة دي بتقفل. التنزيل نفسه بيبدأ هناك، فالشاشة دي مابتلمسش
     * الشبكة ولا الملفات.
     *
     * "Yes": the download screen, and this screen closes after it. The download itself starts there,
     * so this screen touches neither the network nor the files.
     */
    internal fun accept() {
        if (answered) return
        answered = true
        val release = info
        if (release != null) startActivity(UpdateActivity.intent(this, release))
        finish()
    }

    /** الحالة من الإصدار: رقم النسخة بالاسم، والسؤال، والملاحظات فقرات قصيرة. */
    /** The state from the release: the version by name, the question, and the notes as short paragraphs. */
    private fun promptFor(release: ReleaseInfo?): UpdatePromptUi {
        val notes = ReleaseNotes.paragraphs(release?.notes.orEmpty())
        return UpdatePromptUi(
            heading = getString(R.string.update_dialog_title),
            versionText = if (release == null) "" else UpdateText.versionLine(this, release),
            question = getString(
                R.string.update_prompt_question,
                BuildConfig.VERSION_NAME.toArabicDigits()
            ),
            notesHeading = getString(R.string.update_notes_heading),
            notes = notes,
            notesUnavailable = if (notes.isEmpty()) getString(R.string.update_notes_unavailable) else null
        )
    }

    companion object {
        // رقم البناء الداخلي بيتنقل في الـIntent للمقارنة بس، ومابيتعرضش على الشاشة في أي حال.
        // The internal build number travels in the intent for comparison only, and is never shown on
        // the screen at all.
        private const val EXTRA_CODE = "code"
        private const val EXTRA_TAG = "tag"
        private const val EXTRA_URL = "url"
        private const val EXTRA_SHA = "sha"
        private const val EXTRA_SIZE = "size"
        private const val EXTRA_VERSION = "version"
        private const val EXTRA_NOTES = "notes"

        fun intent(context: Context, info: ReleaseInfo): Intent =
            Intent(context, UpdatePromptActivity::class.java)
                .putExtra(EXTRA_CODE, info.versionCode)
                .putExtra(EXTRA_TAG, info.tag)
                .putExtra(EXTRA_URL, info.apkUrl)
                .putExtra(EXTRA_SHA, info.sha256)
                .putExtra(EXTRA_SIZE, info.sizeBytes)
                .putExtra(EXTRA_VERSION, info.displayVersion)
                .putExtra(EXTRA_NOTES, info.notes)

        /** الإصدار اللي جاي مع الشاشة، أو null لو الشاشة اتفتحت من غير إصدار. */
        internal fun infoFrom(intent: Intent): ReleaseInfo? {
            val url = intent.getStringExtra(EXTRA_URL)?.takeIf { it.isNotBlank() } ?: return null
            return ReleaseInfo(
                versionCode = intent.getIntExtra(EXTRA_CODE, 0),
                tag = intent.getStringExtra(EXTRA_TAG).orEmpty(),
                apkUrl = url,
                notes = intent.getStringExtra(EXTRA_NOTES).orEmpty(),
                sizeBytes = intent.getLongExtra(EXTRA_SIZE, 0L),
                sha256 = intent.getStringExtra(EXTRA_SHA).orEmpty(),
                displayVersion = intent.getStringExtra(EXTRA_VERSION).orEmpty()
            )
        }
    }
}
