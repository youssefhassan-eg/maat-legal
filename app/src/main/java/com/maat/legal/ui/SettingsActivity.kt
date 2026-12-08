package com.maat.legal.ui

import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.maat.legal.BuildConfig
import com.maat.legal.R
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.failureCode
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
    private var autoDownload = false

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

    private fun leaveText() = getString(
        if (SessionGuard.goesHome(this)) R.string.leave_row_home else R.string.leave_row_same
    )

    private fun fontLine(scale: Float): String {
        var line = getString(R.string.font_status, ThemeManager.percent(scale))
        if (scale <= ThemeManager.MIN_SCALE + 0.001f) line += ". " + getString(R.string.font_at_min)
        if (scale >= ThemeManager.MAX_SCALE - 0.001f) line += ". " + getString(R.string.font_at_max)
        return line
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

    /** الوضع الحالي: حسب النظام، فاتح، أو داكن. / The current mode: system, light, or dark. */
    private fun modeLine(): String = getString(
        when (ThemeManager.mode(this)) {
            ThemeManager.MODE_LIGHT -> R.string.mode_light
            ThemeManager.MODE_SYSTEM -> R.string.mode_system
            else -> R.string.mode_dark
        }
    )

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

    private fun fontFamilyLine(key: String): String = getString(
        when (key) {
            com.maat.legal.data.UserSettings.FONT_AMIRI -> R.string.font_family_amiri
            com.maat.legal.data.UserSettings.FONT_NASKH -> R.string.font_family_naskh
            else -> R.string.font_family_default
        }
    )

    private fun fontWeightLine(key: String): String = getString(
        when (key) {
            com.maat.legal.data.UserSettings.WEIGHT_LIGHT -> R.string.font_weight_light
            com.maat.legal.data.UserSettings.WEIGHT_BOLD -> R.string.font_weight_bold
            else -> R.string.font_weight_normal
        }
    )

    /** ثلاث درجات مسمّاة فوق الشريط، والشريط نفسه بيمشي على السبع درجات كلها. */
    /** Three named sizes above the slider, while the slider itself walks all seven steps. */
    private fun fontSizeLine(step: Int): String {
        val n = ThemeManager.fontSteps.size
        val res = when {
            step <= n / 3 -> R.string.settings_size_small
            step <= (n * 2) / 3 -> R.string.settings_size_medium
            else -> R.string.settings_size_large
        }
        return getString(R.string.settings_size_label, getString(res))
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
    /** نافذة اختيار واحد: قارئ الشاشة بيقرا الاختيارات واحد واحد وبيعلن المختار. */
    /** A single-choice picker: a screen reader reads the options one by one and announces the pick. */
    private fun pick(title: String, options: List<String>, current: String, onChosen: (String) -> Unit) {
        if (options.isEmpty()) return
        val checked = options.indexOf(current).coerceAtLeast(0)
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(getString(R.string.settings_pick_title, title))
            .setSingleChoiceItems(options.toTypedArray(), checked) { d, which ->
                d.dismiss()
                onChosen(options[which])
            }
            .setNegativeButton(R.string.settings_close, null)
            .show()
    }

    // ------------------------------------------------------------ help

    /** A message to the developer: the phone's mail app opens with the address and a subject.*/
    private fun contactDeveloper() {
        val intent = android.content.Intent(android.content.Intent.ACTION_SENDTO).apply {
            data = android.net.Uri.parse("mailto:" +android.net.Uri.encode(com.maat.legal.util.ErrorLog.contactEmail(this@SettingsActivity)))
            putExtra(android.content.Intent.EXTRA_SUBJECT, getString(R.string.dev_contact_subject))
        }
        try {
            startActivity(intent)
        } catch (e: Throwable) {
            com.maat.legal.util.ErrorLog.record(this, "dev_contact", e)
            android.widget.Toast.makeText(this, R.string.err_no_mail_app, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    /** What went wrong, on this device only, with two ways to send it to the teacher. */
    private fun showErrorLog() {
        val lines = com.maat.legal.util.ErrorLog.recent(this)
        val text = if (lines.isEmpty()) getString(R.string.err_empty) else com.maat.legal.util.ErrorLog.reportText(this)
        val dp = resources.displayMetrics.density
        val box = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding((20 * dp).toInt(), (8 * dp).toInt(), (20 * dp).toInt(), 0)
        }
        val view = android.widget.TextView(this).apply {
            setTextAppearance(R.style.Maat_Body)
            this.text = text
            tag = "err_text"
            isFocusable = true
            minHeight = (56 * dp).toInt()
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        val scroll = android.widget.ScrollView(this).apply { addView(view) }
        box.addView(scroll, android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, (240 * dp).toInt()))
        val status = android.widget.TextView(this).apply {
            setTextAppearance(R.style.Maat_Body)
            tag = "err_status"
            isFocusable = true
            minHeight = (56 * dp).toInt()
            accessibilityLiveRegion = android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        box.addView(status, android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT))

        val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(R.string.err_dialog_title)
            .setView(box)
            .setPositiveButton(R.string.err_send_mail) { _, _ ->
                try {
                    startActivity(com.maat.legal.util.ErrorLog.mailIntent(this))
                } catch (e: Throwable) {
                    com.maat.legal.util.ErrorLog.record(this, "error_mail", e)
                    android.widget.Toast.makeText(this, R.string.err_no_mail_app, android.widget.Toast.LENGTH_LONG).show()
                }
            }
            .setNeutralButton(R.string.err_send_report, null)
            .setNegativeButton(R.string.err_clear) { _, _ ->
                com.maat.legal.util.ErrorLog.clear(this)
                android.widget.Toast.makeText(this, R.string.err_cleared, android.widget.Toast.LENGTH_SHORT).show()
            }
            .create()
        dialog.setOnShowListener {
            AccessibilityHelper.focusFor(view)

dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                if (lines.isEmpty()) {
                    status.text = getString(R.string.err_empty)
                    return@setOnClickListener
                }
                status.text = getString(R.string.loading)
                com.maat.legal.util.ErrorLog.upload(this, "manual", lines.last()) { r ->
                    runOnUiThread {
                        status.text = when {
                            r.isSuccess -> getString(R.string.err_sent)
                            r.exceptionOrNull()?.message == "LIMIT" -> getString(R.string.err_limit)
                            else -> getString(R.string.err_send_failed)
                        }
                    }
                }
            }
        }
        dialog.show()
    }

    // ------------------------------------------------------------- app update

    /** الشاشة بتترجم حالة التحديث لكلام مفهوم، وبتسيب التنزيل يكمل لو الشاشة اتعادت. */
    /** The screen turns the update stage into plain words, and lets a download survive a recreate. */
    private fun renderUpdate(s: UpdateCenter.Stage) {
        state.updateInstallLabel = null
        when (s) {
            UpdateCenter.Stage.Idle ->
                state.updateStatus = getString(R.string.update_current, toArabicDigitsOf(BuildConfig.VERSION_CODE))
            UpdateCenter.Stage.Checking ->
                state.updateStatus = getString(R.string.update_checking)
            UpdateCenter.Stage.NoUpdate ->
                state.updateStatus = getString(R.string.update_none, toArabicDigitsOf(BuildConfig.VERSION_CODE))
            is UpdateCenter.Stage.Available -> {
                val v = toArabicDigitsOf(s.info.versionCode)
                state.updateStatus = getString(R.string.update_available, v)
                state.updateInstallLabel = getString(R.string.update_download, v)
                if (autoDownload) {
                    autoDownload = false
                    UpdateCenter.download(this, s.info)
                }
            }
            is UpdateCenter.Stage.Downloading ->
                state.updateStatus = getString(R.string.update_downloading, toArabicDigitsOf(s.percent))
            is UpdateCenter.Stage.Downloaded -> {
                state.updateStatus = getString(R.string.update_downloaded, toArabicDigitsOf(s.versionCode))
                installOnce(s.file, s.versionCode)
            }
            is UpdateCenter.Stage.Failed ->
                // كود NO_DIGEST ليه جملة بتقول السبب للدكتور، مش «تعذّر التحديث» وبس.
                // The NO_DIGEST code gets a line that says the reason, not just "could not update".
                state.updateStatus = when (s.code) {
                    "NO_DIGEST" -> getString(R.string.update_no_digest) + " (" + s.code + ")"
                    else -> if (s.duringDownload) getString(R.string.update_download_failed) + " (" + s.code + ")"
                        else getString(R.string.update_failed) + " (" + s.code + ")"
                }
        }
    }

    /** المثبّت بيتفتح مرة واحدة لكل تنزيل، مش مع كل شاشة بتتعاد. */
    /** The installer opens once per download, not with every screen that is recreated. */
    private fun installOnce(file: java.io.File, version: Int) {
        if (UpdateCenter.installHandled) return
        UpdateCenter.markInstallHandled()
        installApk(file, version)
    }

    private fun installApk(file: java.io.File, version: Int) {
        state.updateStatus = getString(R.string.update_downloaded, toArabicDigitsOf(version))
        // البصمة قبل التثبيت: الملف لازم يكون موقّع بنفس توقيع التطبيق المستطّب. توقيع مختلف — أو
        // توقيع مش مقروء — معناه إن الملف مش من عندنا، فالتثبيت بيترفض ويبان السبب.
        // The fingerprint before installing: the file has to be signed with the same certificate as
        // the installed app. A different one — or one that cannot be read — means the file is not
        // ours, so the install is refused and the reason is shown.
        if (!signedLikeUs(file)) {
            state.updateStatus = getString(R.string.update_signature_failed)
            return
        }
        if (android.os.Build.VERSION.SDK_INT >= 26 &&!packageManager.canRequestPackageInstalls()) {
            state.updateStatus = getString(R.string.update_need_permission)
            try {

startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:$packageName")))
            } catch (e: Throwable) {
                state.updateStatus = getString(R.string.update_need_permission)
            }
            return
        }
        try {
            val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val i = android.content.Intent(android.content.Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(i)
        } catch (e: Throwable) {
            state.updateStatus = getString(R.string.update_install_failed) + " (" +failureCode(e) + ")"
        }
    }

    /** بيقارن توقيع ملف الـAPK اللي نزل بتوقيع التطبيق المستطّب. */
    /** Compares the downloaded APK's certificate with the installed app's. */
    @Suppress("DEPRECATION")
    private fun signedLikeUs(file: java.io.File): Boolean = try {
        val flags = android.content.pm.PackageManager.GET_SIGNATURES
        val mine = packageManager.getPackageInfo(packageName, flags).signatures
            ?.map { it.toCharsString() }?.toSet().orEmpty()
        val theirs = packageManager.getPackageArchiveInfo(file.absolutePath, flags)?.signatures
            ?.map { it.toCharsString() }?.toSet().orEmpty()
        mine.isNotEmpty() && theirs.isNotEmpty() && mine == theirs
    } catch (e: Throwable) {
        false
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
