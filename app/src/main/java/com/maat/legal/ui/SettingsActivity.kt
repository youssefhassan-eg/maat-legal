package com.maat.legal.ui

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.maat.legal.BuildConfig
import com.maat.legal.R
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.compose.SettingsActions
import com.maat.legal.ui.compose.SettingsScreen
import com.maat.legal.ui.compose.SettingsUiState
import com.maat.legal.update.UpdateCenter
import com.maat.legal.util.AccessibilityHelper
import com.maat.legal.util.ThemeManager
import com.maat.legal.util.toArabicDigits
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * Settings in Compose. One navy look, so there is no theme picker; text size is a slider;
 * the update check, share, error log and developer contact behave exactly as before.
 */
@AndroidEntryPoint
class SettingsActivity : BaseActivity(), SettingsActions {

    /** صاحب قراءة وكتابة إعدادات السحابة. / The owner of the cloud settings read and write. */
    private val cloud: SettingsCloudViewModel by viewModels()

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
            leaveText = "",
            ringtoneName = "",
            vibrateText = ""
        )
    )
    private var pendingAnnounce: String? = null
    // التحديث التلقائي بيتنفذ أول ما الفحص يلاقي نسخة أحدث، وبعدها بيتشال.
    // The automatic update runs as soon as the check finds a newer release, then it is cleared.
    internal var autoDownload = false
    internal var autoInstallAfterDownload = false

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
            updateStatus = getString(R.string.update_current, BuildConfig.VERSION_CODE.toArabicDigits()),
            updateInstallLabel = null,
            leaveText = leaveText(),
            ringtoneName = com.maat.legal.calls.CallRingtones.label(this),
            vibrateText = getString(
                if (com.maat.legal.data.SettingsStore.callVibrate(this)) R.string.settings_on else R.string.settings_off
            )
        )

        // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: backdrop, bar and content in a single composition.
        setScreenContent { SettingsScreen(state, this@SettingsActivity) }

        // حالة التحديث بتتقرا من مكانها اللي بيعيش أطول من الشاشة، فلو الشاشة اتعادت (تغيير الخط
        // أو الثيم) التنزيل بيكمل والنسبة بتفضل معروضة.
        // The update state is read from where it outlives the screen, so a recreate (font or theme
        // change) keeps the download and keeps its percentage on screen.
        autoDownload = intent.getBooleanExtra(EXTRA_AUTO_UPDATE, false)
        autoInstallAfterDownload = autoDownload
        UpdateCenter.observe { renderUpdate(it) }
        if (autoDownload && UpdateCenter.stage is UpdateCenter.Stage.Idle) UpdateCenter.check()
        pullCloudSettings()
        // الحالة اللي وصلت قبل ما الشاشة تسمع بتتطبق فورًا، وبعدها كل تغيير بيوصل من الـStateFlow.
        // The state that already arrived is applied at once, before the screen starts listening, and
        // every change after that arrives from the live StateFlow.
        render(cloud.state.value)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                cloud.state.collect { render(it) }
            }
        }
    }

    /**
     * الرجوع للشاشة: التنزيل ممكن يكون خلص وهي متوقفة، فلو الحوار طلب التثبيت التلقائي بنكمّل التثبيت،
     * وإلا بنعيد رسم حالة الملف عشان الزر يقول اللي بعده: تثبيت، أو إذن، أو إعادة تنزيل.
     *
     * Coming back to the screen: the download may have finished while it was paused, so an automatic
     * install carries on; otherwise the file's state is drawn again so the button says what comes next:
     * install, permission, or download again.
     */
    override fun onResume() {
        super.onResume()
        (UpdateCenter.stage as? UpdateCenter.Stage.Downloaded)?.let { downloaded ->
            if (autoInstallAfterDownload && (Build.VERSION.SDK_INT < 26 || packageManager.canRequestPackageInstalls())) {
                autoInstallAfterDownload = false
                handleDownloadedUpdate(downloaded.file, downloaded.versionCode)
            } else {
                renderUpdate(downloaded)
            }
        }
    }

    // ------------------------------------------------------------ SettingsActions

    /**
     * أثناء السحب: النسبة المنطوقة والمقياس اللي المؤشر عليه بيتحركوا مع الإصبع على طول، والشاشة
     * بتتعاد مرة واحدة عند رفع الإصبع.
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
        // اللقطة اللي الشاشة بتحفظها بتتحدّث مع الإعداد، وإلا أي حفظ تاني بيكتب القيمة القديمة،
        // والسحابة تفضل على القديم فترجّع الخط للافتراضي أول ما الشاشة تتفتح تاني.
        // The snapshot the screen saves moves with the setting; otherwise any other save writes the
        // old value, the cloud stays old, and the text goes back to the default the next time the
        // screen opens.
        settings = settings.copy(fontScale = v, fontStep = ThemeManager.nearestStep(v))
        pushCloudSettings()
        pendingAnnounce = fontLine(v)
        recreate()
    }

    override fun onLeaveToggle() {
        SessionGuard.setGoesHome(this, !SessionGuard.goesHome(this))
        state.leaveText = leaveText()
    }

    /**
     * اختيار رنة المكالمات من التليفون: بنفتح شاشة الرنّات بتاعة أندرويد نفسها، واللي يختاره
     * الطالب بيتخزن على الجهاز وبيترن بيه المكالمة الجاية.
     *
     * Picking the call ringtone from the phone: Android's own ringtone screen opens, and whatever the
     * student picks is stored on the device and rings the next call.
     */
    override fun onPickRingtone() {
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            val current = com.maat.legal.data.SettingsStore.callRingtone(this@SettingsActivity)
            if (current.isNotBlank()) putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(current))
        }
        try {
            pickRingtone.launch(intent)
        } catch (e: Throwable) {
            // مفيش شاشة رنّات على الجهاز ده: بنقولها بالكلام بدل ما الشاشة تفضل زي ما هي من غير سبب.
            // No ringtone screen on this device: it is said out loud instead of doing nothing.
            state.savedMessage = getString(R.string.settings_call_ringtone_no_picker)
        }
    }

    /** اللي رجع من شاشة الرنّات: بنحفظ الرنة واسمها، والـnull معناه رجوع لرنة التطبيق. */
    /** What came back from the ringtone screen: the ring and its name; null means the app's own ring. */
    private val pickRingtone = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != RESULT_OK) return@registerForActivityResult
        val data = result.data ?: return@registerForActivityResult
        val picked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        }
        if (picked == null) {
            com.maat.legal.calls.CallRingtones.set(this, "", "")
        } else {
            val name = try {
                RingtoneManager.getRingtone(this, picked)?.getTitle(this)
            } catch (e: Throwable) {
                null
            } ?: getString(R.string.settings_call_ringtone_picked)
            com.maat.legal.calls.CallRingtones.set(this, picked.toString(), name)
        }
        state.ringtoneName = com.maat.legal.calls.CallRingtones.label(this)
    }

    /** مفتاح الفايبرشن: بيتقلب وبيتخزن، والمكالمة الجاية بتحترمه. / The vibration switch: flipped, stored, and the next call obeys it. */
    override fun onToggleCallVibrate() {
        val on = !com.maat.legal.data.SettingsStore.callVibrate(this)
        com.maat.legal.data.SettingsStore.setCallVibrate(this, on)
        state.vibrateText = getString(if (on) R.string.settings_on else R.string.settings_off)
    }

    override fun onCheckUpdate() = UpdateCenter.check()

    override fun onInstallUpdate() {
        when (val s = UpdateCenter.stage) {
            is UpdateCenter.Stage.Available -> UpdateCenter.download(this, s.info)
            is UpdateCenter.Stage.Downloaded -> when (state.updateInstallLabel) {
                getString(R.string.update_redownload) -> { autoDownload = true; UpdateCenter.check() }
                getString(R.string.update_open_permission) -> openInstallPermissionSettings()
                else -> handleDownloadedUpdate(s.file, s.versionCode)
            }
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
        cloud.pull(com.maat.legal.lessons.SubmissionService.backend)
    }

    /**
     * دمج إعدادات السحابة في إعدادات الشاشة: مكان الدراسة بيظهر على طول، وإعادة البناء بتفضل للشكل
     * واللغة، لأنهم هما اللي بيتطبقوا من جديد. الخريطة نصوص وأرقام، فمفيش حاجة هنا محتاجة Context
     * غير إعادة البناء نفسها.
     *
     * Merging the cloud settings into the screen's settings: the study place shows at once, and the
     * rebuild stays for the look and the language, which are what apply again. The map is text and
     * numbers, so nothing here needs a Context except the rebuild itself.
     */
    private fun render(cloudState: SettingsCloudState) {
        val map = cloudState.map ?: return
        applyCloud(map)
    }

    private fun applyCloud(map: Map<String, Any>) {
        // وقت آخر تغيير للحجم على الجهاز ده بيتسلّم للدمج، فالأحدث بين الجهاز والسحابة هو اللي يطبق.
        // This device's last text-size change goes into the merge, so the newer of the device and the
        // cloud is what applies.
        val merged = com.maat.legal.data.SettingsStore.fromCloud(
            map, settings, com.maat.legal.util.ThemeManager.fontScaleChangedAt(this)
        )
        state.governorate = merged.governorate
        state.university = merged.university
        state.faculty = merged.faculty
        val lookBefore = settings.copy(governorate = "", university = "", faculty = "")
        val lookAfter = merged.copy(governorate = "", university = "", faculty = "")
        settings = merged
        com.maat.legal.data.SettingsStore.saveAppearance(this, merged)
        if (lookAfter != lookBefore) recreate()
    }

    /** بيرفع الإعدادات لمستند المستخدم؛ فشل الرفع مش بيمنع الحفظ المحلي. */
    private fun pushCloudSettings() {
        cloud.push(
            com.maat.legal.data.SettingsStore.toAppearanceMap(settings, ThemeManager.fontScaleValue(this)),
            com.maat.legal.lessons.SubmissionService.backend
        )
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
