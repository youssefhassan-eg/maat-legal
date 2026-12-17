package com.maat.legal.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.data.UserSettings
import com.maat.legal.util.toArabicDigits

/** القسمين اللي الدكتور طلبهم: عام، وتخصيص شكل التطبيق. */
object SettingsSection {
    const val GENERAL = "general"
    const val LOOK = "look"
}

/** Everything the settings screen shows, held by the activity. */
class SettingsUiState(
    section: String?,
    language: String,
    governorate: String,
    university: String,
    faculty: String,
    modeLabel: String,
    /** الوضع الحالي كحلي ولا أبيض وذهبي. / Whether the current look is navy or white and gold. */
    isNavy: Boolean,
    fontStatus: String,
    /** المقياس اللي المؤشر واقف عليه دلوقتي، وممكن يكون تحت السحب. / The scale the handle is on now, possibly mid-drag. */
    fontScale: Float,
    /** المقياس المطبوع على الشاشة حاليًا، وبيتحسب منه حجم سطر المعاينة. / The scale the screen is drawn at now, the base for the preview line's size. */
    fontScaleNow: Float,
    fontSizeLabel: String,
    fontFamilyLabel: String,
    fontWeightLabel: String,
    savedMessage: String,
    updateStatus: String,
    updateInstallLabel: String?,
    leaveText: String,
    ringtoneName: String,
    vibrateText: String
) {
    // كل خاصية حالة قابلة للملاحظة، وإلا كومبوز مش هيعيد الرسم لما الشاشة تغيّرها.
    // Every field is observable state, or Compose will not redraw when the screen changes it.
    /** null معناها قائمة الأقسام؛ غير كده القسم المفتوح. */
    var section by mutableStateOf(section)
    var language by mutableStateOf(language)
    var governorate by mutableStateOf(governorate)
    var university by mutableStateOf(university)
    var faculty by mutableStateOf(faculty)
    var modeLabel by mutableStateOf(modeLabel)
    var isNavy by mutableStateOf(isNavy)
    var fontStatus by mutableStateOf(fontStatus)
    var fontScale by mutableStateOf(fontScale)
    var fontScaleNow by mutableStateOf(fontScaleNow)
    var fontSizeLabel by mutableStateOf(fontSizeLabel)
    var fontFamilyLabel by mutableStateOf(fontFamilyLabel)
    var fontWeightLabel by mutableStateOf(fontWeightLabel)
    /** فاضي لما مفيش رسالة حفظ؛ بيتقري بصوت مسموع لما يتغير. */
    var savedMessage by mutableStateOf(savedMessage)
    /** اسم رنة المكالمات اللي مختارة دلوقتي. / The name of the call ringtone chosen now. */
    var ringtoneName by mutableStateOf(ringtoneName)
    /** «شغال» أو «مقفول» جنب مفتاح الفايبرشن. / "on" or "off" next to the vibration switch. */
    var vibrateText by mutableStateOf(vibrateText)
    var updateStatus by mutableStateOf(updateStatus)
    var updateInstallLabel by mutableStateOf(updateInstallLabel)
    var leaveText by mutableStateOf(leaveText)
}

/** What the screen asks the activity to do. */
interface SettingsActions {
    fun onOpenSection(section: String)
    fun onBackToSections()
    fun onLanguage(language: String)
    fun onSaveGeneral()
    fun onFontPreview(scale: Float)
    fun onFontSet(scale: Float)
    fun onModePick()
    /** اختيار السمة: أبيض وذهبي، أو كحلي. / Pick the theme: white and gold, or navy. */
    fun onThemeOption(navy: Boolean)
    fun onFontSizePick()
    fun onFontFamilyPick()
    fun onFontWeightPick()
    /** فتح اختيار رنة من التليفون. / Open the phone's own ringtone picker. */
    fun onPickRingtone()
    /** فتح وقفل فايبرشن المكالمة الجاية. / Turn the next call's vibration on or off. */
    fun onToggleCallVibrate()
    fun onLeaveToggle()
    fun onCheckUpdate()
    fun onInstallUpdate()
    fun onShareApp()
    /** فتح دليل الاستخدام الكامل. / Open the full usage guide. */
    fun onOpenGuide()
    /** إعادة جولة التعريف من أولها. / Replay the intro tour from its first screen. */
    fun onReplayTour()
    fun onErrorLog()
    fun onContactDeveloper()
    fun onClose()
}

/**
 * الإعدادات: قائمة أقسام، وكل قسم جواه إعداداته.
 * Settings: a list of sections, and each section holds its own settings.
 *
 * القوائم المنسدلة هنا بتتفتح كنافذة اختيار واحد، لأن قارئ الشاشة بيقرا الاختيارات واحد واحد
 * وبيعلن المختار، والقائمة المنسدلة العادية على أندرويد أصعب عليه.
 * The dropdowns open as a single-choice picker, because a screen reader reads the options one by
 * one and announces the chosen one; a plain Android dropdown is harder for it.
 */
@Composable
fun SettingsScreen(state: SettingsUiState, actions: SettingsActions) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        when (state.section) {
            null -> SectionsMenu(state, actions)
            SettingsSection.GENERAL -> GeneralSection(state, actions)
            else -> LookSection(state, actions)
        }
    }
}

@Composable
private fun SectionsMenu(state: SettingsUiState, actions: SettingsActions) {
    // «الإعدادات» مكتوبة في الشريط فوق، فمش بتتكرر هنا تاني.
    // The bar above already says "settings", so it is not repeated here.
    SettingsActionRow(stringResource(R.string.settings_section_general)) { actions.onOpenSection(SettingsSection.GENERAL) }
    SettingsActionRow(stringResource(R.string.settings_section_look)) { actions.onOpenSection(SettingsSection.LOOK) }

    SettingsHeading(stringResource(R.string.update_heading))
    Text(
        text = state.updateStatus,
        color = LocalMaatColors.current.textSecondary,
        fontSize = 15.sp,
        modifier = Modifier
            .padding(top = 4.dp)
            .semantics { contentDescription = state.updateStatus }
    )
    GoldButton(stringResource(R.string.update_check), actions::onCheckUpdate)
    state.updateInstallLabel?.let { label -> SettingsActionRow(label, actions::onInstallUpdate) }

    SettingsHeading(stringResource(R.string.settings_app_heading))
    SettingsActionRow(stringResource(R.string.share_app), actions::onShareApp)
    // سطر الخروج إعداد لوحده، فبياخد عنوانه بدل ما يتلزق تحت «مشاركة التطبيق».
    // Leaving the app is its own setting, so it gets its own title instead of sitting under share.
    SettingsHeading(stringResource(R.string.settings_leave_heading))
    SettingsActionRow(state.leaveText, actions::onLeaveToggle)

    SettingsHeading(stringResource(R.string.settings_help_heading))
    // دليل الاستخدام وجولة التعريف في مكان واحد ثابت، فلا تصير نسختان تختلفان.
    // The usage guide and the intro tour sit in one fixed place, so there are never two copies.
    SettingsActionRow(stringResource(R.string.guide_settings_row), actions::onOpenGuide)
    SettingsActionRow(stringResource(R.string.guide_settings_tour_row), actions::onReplayTour)
    SettingsActionRow(stringResource(R.string.err_button), actions::onErrorLog)
    SettingsActionRow(stringResource(R.string.dev_contact), actions::onContactDeveloper)

    // آخر الشاشة: رقم الإصدار لوحده.
    // At the bottom of the screen: the version number alone.
    Text(
        text = stringResource(R.string.settings_version_only, com.maat.legal.BuildConfig.VERSION_NAME),
        color = LocalMaatColors.current.textSecondary,
        fontSize = 14.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 28.dp, bottom = 8.dp)
    )
}

@Composable
private fun GeneralSection(state: SettingsUiState, actions: SettingsActions) {
    SettingsHeading(stringResource(R.string.settings_section_general))

    SettingsHeading(stringResource(R.string.settings_language_heading))
    ChoiceRow(stringResource(R.string.settings_language_ar), state.language ==UserSettings.AR) { actions.onLanguage(UserSettings.AR) }
    ChoiceRow(stringResource(R.string.settings_language_en), state.language ==UserSettings.EN) { actions.onLanguage(UserSettings.EN) }

    // المحافظة والجامعة انتقلوا لشاشة إنشاء الحساب، والكلية بقت وصف ثابت للتطبيق كله، فمفيش
    // اختيار مكان الدراسة هنا خلاص.
    // The governorate and the university moved to the create-account screen, and the faculty is now
    // a fixed label for the whole app, so there is no place-of-study choice here any more.

    // رنة المكالمات والفايبرشن: بتاعين التليفون ده، فمكانهم في «عام» مع بقية إعدادات الجهاز.
    // The call ringtone and the vibration belong to this phone, so they sit in "general" with the
    // rest of the device settings.
    SettingsHeading(stringResource(R.string.settings_call_heading))
    SettingsActionRow(
        stringResource(R.string.settings_call_ringtone, state.ringtoneName),
        "settings_call_ringtone"
    ) { actions.onPickRingtone() }
    SettingsActionRow(
        stringResource(R.string.settings_call_vibrate, state.vibrateText),
        "settings_call_vibrate"
    ) { actions.onToggleCallVibrate() }

    GoldButton(stringResource(R.string.settings_save), actions::onSaveGeneral)
    if (state.savedMessage.isNotEmpty()) {
        Text(
            text = state.savedMessage,
            color = LocalMaatColors.current.textSecondary,
            fontSize = 15.sp,
            modifier = Modifier
                .padding(top = 8.dp)
                // رسالة الحفظ بتتعلن لوحدها لما تظهر.
                // The save message announces itself when it appears.
                .semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
    SettingsActionRow(stringResource(R.string.settings_back), actions::onBackToSections)
}

@Composable
private fun LookSection(state: SettingsUiState, actions: SettingsActions) {
    SettingsHeading(stringResource(R.string.settings_section_look))

    SettingsHeading(stringResource(R.string.settings_theme_heading))
    // خياران بس: «أبيض وذهبي» و«كحلي»، وكل خيار بيعرض لونه هو من الثيم نفسه،
    // والمحدد بحد ذهبي 1.6 وعلامة صح 13. / Only two options, each showing its own theme colour;
    // the chosen one carries a 1.6 gold edge and a 13 check.
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        ThemeOptionCard(
            selected = !state.isNavy,
            label = stringResource(R.string.theme_gold),
            surface = Color(0xFFFFFDF8),
            dot = Color(0xFFB08A2E),
            tag = "theme_option_light",
            modifier = Modifier.weight(1f)
        ) { actions.onThemeOption(false) }
        ThemeOptionCard(
            selected = state.isNavy,
            label = stringResource(R.string.theme_navy),
            surface = Color(0xFF1E3A6B),
            dot = Color(0xFF2C4F8C),
            tag = "theme_option_navy",
            modifier = Modifier.weight(1f)
        ) { actions.onThemeOption(true) }
    }

    SettingsHeading(stringResource(R.string.settings_font_heading))
    // المؤشر وحده بيغيّر الحجم؛ مفيش سطر بياخدك لقايمة اختيار فوقه زي ملف التصميم.
    // The slider alone changes the size; there is no row above it opening a list of choices, as the
    // design file has it.
    FontSizeSlider(
        scale = state.fontScale,
        statusLine = state.fontStatus,
        name = stringResource(R.string.settings_font_heading),
        onPreview = { actions.onFontPreview(it) },
        onCommit = { actions.onFontSet(it) }
    )
    // معاينة حجم الخط: السطر ده نفسه بيتكتب بالحجم اللي المؤشر عليه، فبيتبع الإصبع لحظة بلحظة
    // من غير ما الشاشة تتعاد. النسبة بين مقياس السحب والمقياس المطبوع هي اللي بتكبر النص.
    // A font-size preview: this line is drawn at the size the handle is on, so it follows the finger
    // at once without rebuilding the screen. The ratio between the dragged scale and the applied one
    // is what grows the text.
    Text(
        text = state.fontStatus,
        color = Color(0xFF6B675C),
        fontSize = (14.5f * (state.fontScale / state.fontScaleNow.coerceAtLeast(0.01f))).sp,
        modifier = Modifier.padding(top = 6.dp)
    )

    SettingsHeading(stringResource(R.string.settings_font_family_heading))
    SettingsActionRow(state.fontFamilyLabel, actions::onFontFamilyPick)

    SettingsHeading(stringResource(R.string.settings_font_weight_heading))
    SettingsActionRow(state.fontWeightLabel, actions::onFontWeightPick)

    SettingsActionRow(stringResource(R.string.settings_back), actions::onBackToSections)
}
