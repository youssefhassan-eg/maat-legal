package com.maat.legal.ui

import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.maat.legal.BuildConfig
import com.maat.legal.R
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.compose.SettingsActions
import com.maat.legal.ui.compose.SettingsScreen
import com.maat.legal.ui.compose.SettingsUiState
import com.maat.legal.update.UpdateCenter
import com.maat.legal.util.AccessibilityHelper
import com.maat.legal.util.ThemeManager
import com.maat.legal.util.toArabicDigitsOf

/**
 * Settings in Compose. One navy look, so there is no theme picker; text size is a slider;
 * the update check, share, error log and developer contact behave exactly as before.
 */
class SettingsActivity : BaseActivity(), SettingsActions {

    private var settings = com.maat.legal.data.UserSettings()
    // الحالة الأولى فاضية تمامًا: أي قراءة محتاجة Context هنا بتحصل قبل attachBaseContext
    // فبتضرب NPE. القيم الحقيقية بتتقرا في onCreate بعد super.onCreate.
    // The first state is empty: any Context read here happens before attachBaseContext and crashes
    // with an NPE. The real values are read in onCreate, after super.onCreate.
    internal var state by mutableStateOf(
        SettingsUiState(
            section = null,
            language = "",
            governorate = "",
            university = "",
            faculty = "",
            modeLabel = "",
            isNavy = false,
            fontStatus = "",
            fontScale = 1f,
            fontScaleNow = 1f,
            fontSizeLabel = "",
            fontFamilyLabel = "",
            fontWeightLabel = "",
            savedMessage = "",
            updateStatus = "",
            updateInstallLabel = null,
            leaveText = ""
        )
    )
    private var pendingAnnounce: String? = null
    // التحديث التلقائي بيتنفذ أول ما الفحص يلاقي نسخة أحدث، وبعدها بيتشال.
    // The automatic update runs as soon as the check finds a newer release, then it is cleared.
    internal var autoDownload = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.settings_title)
        pendingAnnounce = savedInstanceState?.getString(KEY_ANNOUNCE)

        // مكان الدراسة مابيتقراش من الجهاز خالص (SettingsStore مابيرجّعوش)، فالشاشة بتفتح بيه فاضي
        // والسحابة هي اللي بتملاه.
        // The study place is never read from the device (SettingsStore does not return it), so the
        // screen opens with it empty and the cloud is what fills it.
        settings = com.maat.legal.data.SettingsStore.load(this)
        state = SettingsUiState(
            section = null,
            language = settings.language,
            governorate = settings.governorate,
            university = settings.university,
            faculty = settings.faculty,
            modeLabel = modeLine(),
            isNavy = ThemeManager.isDark(this),
            fontStatus = fontLine(ThemeManager.fontScaleValue(this)),
            fontScale = ThemeManager.fontScaleValue(this),
            fontScaleNow = ThemeManager.fontScaleValue(this),
            fontSizeLabel = fontSizeLine(ThemeManager.fontStep(this)),
            fontFamilyLabel = fontFamilyLine(settings.fontFamily),
            fontWeightLabel = fontWeightLine(settings.fontWeight),
            savedMessage = "",
            updateStatus = getString(R.string.update_current, toArabicDigitsOf(BuildConfig.VERSION_CODE)),
            updateInstallLabel = null,
            leaveText = leaveText()
        )

        // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: backdrop, bar and content in a single composition.
        setScreenContent { SettingsScreen(state, this@SettingsActivity) }

        // حالة التحديث بتتقرا من مكانها اللي بيعيش أطول من الشاشة، فلو الشاشة اتعادت (تغيير الخط
        // أو الثيم) التنزيل بيكمل والنسبة بتفضل معروضة.
        // The update state is read from where it outlives the screen, so a recreate (font or theme
        // change) keeps the download and keeps its percentage on screen.
        autoDownload = intent.getBooleanExtra(EXTRA_AUTO_UPDATE, false)
        UpdateCenter.observe { renderUpdate(it) }
        if (autoDownload && UpdateCenter.stage is UpdateCenter.Stage.Idle) UpdateCenter.check()
        pullCloudSettings()
    }

    // ------------------------------------------------------------ SettingsActions

    /**
     * أثناء السحب: النسبة المنطوقة والمقياس اللي المؤشر عليه بيتحركوا مع الإصبع على طول، والشاشة
     * بتتعاد مرة واحدة عند رفع الإصبع.
     *
     * While dragging: the spoken percentage and the scale under the handle follow the finger at
     * once, and the screen rebuilds once when the finger lifts.
     */
    override fun onFontPreview(scale: Float) {
        val v = scale.coerceIn(ThemeManager.MIN_SCALE, ThemeManager.MAX_SCALE)
        state.fontScale = v
        state.fontStatus = fontLine(v)
    }

    override fun onFontSet(scale: Float) {
        val v = scale.coerceIn(ThemeManager.MIN_SCALE, ThemeManager.MAX_SCALE)
        if (Math.abs(v - ThemeManager.fontScaleValue(this)) < 0.005f) {
            state.fontScale = v
            state.fontStatus = fontLine(v)
            return
        }
        ThemeManager.setFontScaleValue(this, v)
        pendingAnnounce = fontLine(v)
        recreate()
    }

    override fun onLeaveToggle() {
        SessionGuard.setGoesHome(this, !SessionGuard.goesHome(this))
        state.leaveText = leaveText()
    }

    override fun onCheckUpdate() = UpdateCenter.check()

    override fun onInstallUpdate() {
        when (val s = UpdateCenter.stage) {
            is UpdateCenter.Stage.Available -> UpdateCenter.download(this, s.info)
            is UpdateCenter.Stage.Downloaded -> installOnce(s.file, s.versionCode)
            else -> Unit
        }
    }

    override fun onShareApp() {
        val send = android.content.Intent(android.content.Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(android.content.Intent.EXTRA_TEXT, getString(R.string.share_app_text, SHARE_URL))
        startActivity(android.content.Intent.createChooser(send, getString(R.string.share_app_chooser)))
    }

    override fun onErrorLog() = showErrorLog()

    override fun onContactDeveloper() = contactDeveloper()

    override fun onClose() = finish()

    // ------------------------------------------------------------ cloud

    /**
     * إعدادات المستخدم على Firebase هي المصدر، والمحلي كاش بيشتغل أوفلاين.
     * The user's Firebase settings are the source; the local copy is the offline cache.
     *
     * السحب بيحصل مرة عند فتح الشاشة، ولو السحابة فيها حاجة مختلفة الشاشة بتتبني بيها. مفيش سحب
     * بيعيد الشاشة على نفس القيمة، وإلا الشاشة كانت هتفضل تعيد بناء نفسها.
     * The pull runs once when the screen opens, and the screen rebuilds only when the cloud holds
     * something different; otherwise it would keep rebuilding on its own value.
     */
    private fun pullCloudSettings() {
        val user = SubmissionService.backend.currentUser() ?: return
        SubmissionService.backend.getUserSettings(user) { r ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val map = r.getOrNull() ?: return@runOnUiThread
                val merged = com.maat.legal.data.SettingsStore.fromCloud(map, settings)
                // مكان الدراسة بيتعرض من السحابة على طول من غير إعادة بناء؛ وإعادة البناء بتفضل
                // للشكل واللغة، لأنهم هما اللي بيتطبقوا من جديد.
                // The study place shows from the cloud at once with no rebuild; the rebuild stays
                // for the look and the language, which are what apply again.
                state.governorate = merged.governorate
                state.university = merged.university
                state.faculty = merged.faculty
                val lookBefore = settings.copy(governorate = "", university = "", faculty = "")
                val lookAfter = merged.copy(governorate = "", university = "", faculty = "")
                settings = merged
                com.maat.legal.data.SettingsStore.saveAppearance(this, merged)
                if (lookAfter != lookBefore) recreate()
            }
        }
    }

    /** بيرفع الإعدادات لمستند المستخدم؛ فشل الرفع مش بيمنع الحفظ المحلي. */
    /** Pushes the settings to the user's document; a failed push never blocks the local save.*/
    private fun pushCloudSettings() {
        val user = SubmissionService.backend.currentUser() ?: return
        SubmissionService.backend.saveUserSettings(
            user,
            com.maat.legal.data.SettingsStore.toAppearanceMap(settings)
        ) { }
    }

    // ------------------------------------------------------------ sections and general

    override fun onOpenSection(section: String) { state.section = section; state.savedMessage = "" }

    override fun onBackToSections() { state.section = null; state.savedMessage = "" }

    override fun onLanguage(language: String) { state.language = language }

    /**
     * «حفظ» بيحفظ القسم العام كله مرة واحدة، وبيقول «تم حفظ التغييرات» بصوت مسموع.
     * "Save" stores the whole general section at once and says the changes were saved, aloud.
     *
     * الشكل بيتطبق على طول زي ما الدكتور طلب (شريط الحجم بيعاين وهو بيتسحب)، فمفيش زرار حفظ ليه.
     * The look applies immediately, as the doctor asked (the size slider previews while it is dragged),
     * so that section has no save button.
     */
    override fun onSaveGeneral() {
        val languageBefore = com.maat.legal.util.AppLanguage.current(this)
        // الشاشة دي مابقاش فيها اختيار محافظة ولا جامعة، فاللي بيتحفظ هو اللي بيتعرض فيها بس:
        // اللغة. مكان الدراسة بيتكتب من شاشة إنشاء الحساب أو تعديل الملف، بمجرد ما الطالب يختاره.
        // This screen has no governorate or university choice any more, so what is saved is what it
        // shows: the language. The study place is written from the create-account or profile-edit
        // screen, once the student picks it.
        settings = settings.copy(language = state.language)
        com.maat.legal.data.SettingsStore.saveAppearance(this, settings)
        pushCloudSettings()
        // مفيش كتابة مكان الدراسة على مستند الحساب من هنا: الشاشة دي مابقاش فيها اختيار محافظة ولا
        // جامعة، والقيم اللي جواها بتيجي من مخزن الجهاز اللي ممكن يكون فيه مكان حساب تاني. المكانين
        // الشرعيين هما شاشة إنشاء الحساب وشاشة تعديل الملف، واللي بيكتبهم هو اختيار الطالب نفسه.
        // Nothing writes the study place onto the account document from here: this screen has no
        // governorate or university choice any more, and its values come from a device-wide store that
        // may hold another account's place. The two legitimate writers are the create-account screen
        // and the profile-edit screen, and what they write is the student's own choice.
        state.savedMessage = getString(R.string.settings_saved)
        AccessibilityHelper.announce(this, state.savedMessage)
        // اللغة الجديدة بتتطبق أول ما تفتح أي شاشة، والشاشة دي بتفضل زي ما هي علشان رسالة الحفظ
        // تفضل مقروءة. لو المستخدم رجع لنفس الشاشة بعد ما يخرج، بتتعاد باللغة الجديدة.
        // The new language applies as soon as any screen opens; this screen stays as it is so the
        // saved message stays readable. If the user comes back to it after leaving, it reopens in
        // the new language.
        if (com.maat.legal.util.AppLanguage.normalise(state.language) != languageBefore) {
            AccessibilityHelper.announce(this, getString(R.string.settings_language_applies))
        }
    }

    // ------------------------------------------------------------ look

    /**
     * اختيار السمة من الخيارين: «أبيض وذهبي» بيفتح الوضع الفاتح بلون الذهبي، و«كحلي» بيفتح الوضع
     * الداكن بلون الكحلي. الشاشة بتتعاد علشان الستايل الجديد يتطبق، والاختيار بيتقال بالصوت.
     *
     * Picking one of the two themes: "white and gold" opens the light mode with the gold colour, and
     * "navy" opens the dark mode with the navy colour. The screen is recreated so the new style
     * applies, and the choice is announced.
     */
    override fun onThemeOption(navy: Boolean) {
        val mode = if (navy) ThemeManager.MODE_DARK else ThemeManager.MODE_LIGHT
        val colour = if (navy) ThemeManager.COLOUR_NAVY else ThemeManager.COLOUR_GOLD
        val same = ThemeManager.mode(this) == mode && ThemeManager.colourKey(this) == colour
        ThemeManager.setMode(this, mode)
        ThemeManager.setColour(this, colour)
        settings = settings.copy(appTheme = mode)
        com.maat.legal.data.SettingsStore.saveAppearance(this, settings)
        pushCloudSettings()
        AccessibilityHelper.announce(this, getString(R.string.theme_selected_announce, getString(if (navy) R.string.theme_navy else R.string.theme_gold)))
        if (!same) recreate()
    }

    /** اختيار السمة: فاتح أو داكن، وبعدها الشاشة بتتعاد علشان الألوان تتطبق. */
    /** Pick the theme: light or dark; the screen is recreated so the colours apply. */
    override fun onModePick() {
        val names = ThemeManager.modes.map {
            getString(
                when (it) {
                    ThemeManager.MODE_LIGHT -> R.string.mode_light
                    ThemeManager.MODE_SYSTEM -> R.string.mode_system
                    else -> R.string.mode_dark
                }
            )
        }.toTypedArray()
        val checked = ThemeManager.modes.indexOf(ThemeManager.mode(this)).coerceAtLeast(0)
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(R.string.settings_theme_heading)
            .setSingleChoiceItems(names, checked) { dialog, which ->
                val mode = ThemeManager.modes[which]
                if (ThemeManager.mode(this) == mode) {
                    dialog.dismiss()
                    return@setSingleChoiceItems
                }
                ThemeManager.setMode(this, mode)
                settings = settings.copy(appTheme = mode)
                com.maat.legal.data.SettingsStore.saveAppearance(this, settings)
                pushCloudSettings()
                dialog.dismiss()
                recreate()
            }
            .show()
    }

    override fun onFontSizePick() {
        val small = getString(R.string.settings_size_small)
        val medium = getString(R.string.settings_size_medium)
        val large = getString(R.string.settings_size_large)
        val n = ThemeManager.fontSteps.size
        val currentLabel = when {
            ThemeManager.fontStep(this) <= n / 3 -> small
            ThemeManager.fontStep(this) <= (n * 2) / 3 -> medium
            else -> large
        }
        pick(getString(R.string.settings_font_heading), listOf(small, medium, large), currentLabel) { chosen ->
            val step = when (chosen) {
                small -> 0
                medium -> n / 2
                else -> n - 1
            }
            onFontSet(ThemeManager.fontSteps[step])
            state.fontSizeLabel = fontSizeLine(ThemeManager.fontStep(this))
        }
    }

    override fun onFontFamilyPick() {
        val labels = listOf(
            getString(R.string.font_family_default),
            getString(R.string.font_family_amiri),
            getString(R.string.font_family_naskh)
        )
        pick(getString(R.string.settings_font_family_heading), labels, state.fontFamilyLabel) { chosen ->
            val key = when (chosen) {
                labels[1] -> com.maat.legal.data.UserSettings.FONT_AMIRI
                labels[2] -> com.maat.legal.data.UserSettings.FONT_NASKH
                else -> com.maat.legal.data.UserSettings.FONT_DEFAULT
            }
            settings = settings.copy(fontFamily = key)
            com.maat.legal.data.SettingsStore.saveAppearance(this, settings)
            pushCloudSettings()
            state.fontFamilyLabel = fontFamilyLine(key)
            recreate()
        }
    }

    override fun onFontWeightPick() {
        val labels = listOf(
            getString(R.string.font_weight_light),
            getString(R.string.font_weight_normal),
            getString(R.string.font_weight_bold)
        )
        pick(getString(R.string.settings_font_weight_heading), labels, state.fontWeightLabel) { chosen ->
            val key = when (chosen) {
                labels[0] -> com.maat.legal.data.UserSettings.WEIGHT_LIGHT
                labels[2] -> com.maat.legal.data.UserSettings.WEIGHT_BOLD
                else -> com.maat.legal.data.UserSettings.WEIGHT_NORMAL
            }
            settings = settings.copy(fontWeight = key)
            com.maat.legal.data.SettingsStore.saveAppearance(this, settings)
            pushCloudSettings()
            state.fontWeightLabel = fontWeightLine(key)
            recreate()
        }
    }

    override fun onDestroy() {
        UpdateCenter.stopObserving()
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_ANNOUNCE, pendingAnnounce)
    }

    companion object { private const val KEY_ANNOUNCE = "announce"; const val EXTRA_AUTO_UPDATE = "auto_update"; const val SHARE_URL = "https://github.com/youssefhassan-eg/maat-legal/releases/latest" }
}
