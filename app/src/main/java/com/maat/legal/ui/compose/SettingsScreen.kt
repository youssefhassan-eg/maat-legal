package com.maat.legal.ui.compose

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.data.UserSettings

/** القسمين اللي الدكتور طلبهم: عام، وتخصيص شكل التطبيق. */
/** The two sections the doctor asked for: general, and customising the app's look. */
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
    colourLabel: String,
    fontStatus: String,
    fontStep: Float,
    fontSizeLabel: String,
    fontFamilyLabel: String,
    fontWeightLabel: String,
    savedMessage: String,
    updateStatus: String,
    updateInstallLabel: String?,
    leaveText: String
) {
    // كل خاصية حالة قابلة للملاحظة، وإلا كومبوز مش هيعيد الرسم لما الشاشة تغيّرها.
    // Every field is observable state, or Compose will not redraw when the screen changes it.
    /** null معناها قائمة الأقسام؛ غير كده القسم المفتوح. */
    /** null means the list of sections; anything else is the open section. */
    var section by mutableStateOf(section)
    var language by mutableStateOf(language)
    var governorate by mutableStateOf(governorate)
    var university by mutableStateOf(university)
    var faculty by mutableStateOf(faculty)
    var modeLabel by mutableStateOf(modeLabel)
    /** لون التطبيق المختار، منفصل عن وضع الإضاءة. / The chosen app colour, apart from the lighting mode. */
    var colourLabel by mutableStateOf(colourLabel)
    var fontStatus by mutableStateOf(fontStatus)
    var fontStep by mutableStateOf(fontStep)
    var fontSizeLabel by mutableStateOf(fontSizeLabel)
    var fontFamilyLabel by mutableStateOf(fontFamilyLabel)
    var fontWeightLabel by mutableStateOf(fontWeightLabel)
    /** فاضي لما مفيش رسالة حفظ؛ بيتقري بصوت مسموع لما يتغير. */
    /** Empty when nothing was saved; read aloud when it changes. */
    var savedMessage by mutableStateOf(savedMessage)
    var updateStatus by mutableStateOf(updateStatus)
    var updateInstallLabel by mutableStateOf(updateInstallLabel)
    var leaveText by mutableStateOf(leaveText)
}

/** What the screen asks the activity to do. */
interface SettingsActions {
    fun onOpenSection(section: String)
    fun onBackToSections()
    fun onLanguage(language: String)
    fun onPickGovernorate()
    fun onPickUniversity()
    fun onPickFaculty()
    fun onSaveGeneral()
    fun onFontPreview(step: Int)
    fun onFontSet(step: Int)
    fun onModePick()
    fun onColourPick()
    fun onFontSizePick()
    fun onFontFamilyPick()
    fun onFontWeightPick()
    fun onLeaveToggle()
    fun onCheckUpdate()
    fun onInstallUpdate()
    fun onShareApp()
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
fun SettingsScreen(state: SettingsUiState, actions: SettingsActions, fontSteps: Int) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        when (state.section) {
            null -> SectionsMenu(state, actions)
            SettingsSection.GENERAL -> GeneralSection(state, actions)
            else -> LookSection(state, actions, fontSteps)
        }
    }
}

@Composable
private fun SectionsMenu(state: SettingsUiState, actions: SettingsActions) {
    // «الإعدادات» مكتوبة في الشريط فوق، فمش بتتكرر هنا تاني.
    // The bar above already says "settings", so it is not repeated here.
    ActionRow(stringResource(R.string.settings_section_general)) { actions.onOpenSection(SettingsSection.GENERAL) }
    ActionRow(stringResource(R.string.settings_section_look)) { actions.onOpenSection(SettingsSection.LOOK) }

    Heading(stringResource(R.string.update_heading))
    Text(
        text = state.updateStatus,
        color = LocalMaatColors.current.textSecondary,
        fontSize = 15.sp,
        modifier = Modifier
            .padding(top = 4.dp)
            .semantics { contentDescription = state.updateStatus }
    )
    GoldButton(stringResource(R.string.update_check), actions::onCheckUpdate)
    state.updateInstallLabel?.let { label -> ActionRow(label, actions::onInstallUpdate) }

    Heading(stringResource(R.string.settings_app_heading))
    ActionRow(stringResource(R.string.share_app), actions::onShareApp)
    // سطر الخروج إعداد لوحده، فبياخد عنوانه بدل ما يتلزق تحت «مشاركة التطبيق».
    // Leaving the app is its own setting, so it gets its own title instead of sitting under share.
    Heading(stringResource(R.string.settings_leave_heading))
    ActionRow(state.leaveText, actions::onLeaveToggle)

    Heading(stringResource(R.string.settings_help_heading))
    ActionRow(stringResource(R.string.err_button), actions::onErrorLog)
    ActionRow(stringResource(R.string.dev_contact), actions::onContactDeveloper)

    // آخر الشاشة: رقم الإصدار لوحده.
    // At the bottom of the screen: the version number alone.
    Text(
        text = stringResource(R.string.settings_version_only, com.maat.legal.util.toArabicDigitsOf(com.maat.legal.BuildConfig.VERSION_CODE)),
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
    Heading(stringResource(R.string.settings_section_general))

    Heading(stringResource(R.string.settings_language_heading))
    ChoiceRow(stringResource(R.string.settings_language_ar), state.language ==UserSettings.AR) { actions.onLanguage(UserSettings.AR) }
    ChoiceRow(stringResource(R.string.settings_language_en), state.language ==UserSettings.EN) { actions.onLanguage(UserSettings.EN) }

    Heading(stringResource(R.string.settings_governorate_heading))
    ActionRow(state.governorate.ifBlank { stringResource(R.string.settings_choose) }, actions::onPickGovernorate)

    Heading(stringResource(R.string.settings_university_heading))
    ActionRow(state.university.ifBlank { stringResource(R.string.settings_choose) }, "settings_university", actions::onPickUniversity)

    Heading(stringResource(R.string.settings_faculty_heading))
    ActionRow(state.faculty.ifBlank { stringResource(R.string.settings_choose) }, actions::onPickFaculty)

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
    ActionRow(stringResource(R.string.settings_back), actions::onBackToSections)
}

@Composable
private fun LookSection(state: SettingsUiState, actions: SettingsActions, fontSteps: Int) {
    Heading(stringResource(R.string.settings_section_look))

    Heading(stringResource(R.string.settings_theme_heading))
    ActionRow(state.modeLabel, actions::onModePick)
    // اللون صف مستقل عن وضع الإضاءة: كحلي أو ذهبي، وكل لون له نسخة فاتحة وداكنة.
    // The colour is its own row, apart from the lighting mode: navy or gold, each light and dark.
    Heading(stringResource(R.string.theme_color_label))
    ActionRow(state.colourLabel, actions::onColourPick)
    Heading(stringResource(R.string.settings_font_heading))
    ActionRow(state.fontSizeLabel, actions::onFontSizePick)
    Slider(
        value = state.fontStep,
        onValueChange = { actions.onFontPreview(it.toInt()) },
        onValueChangeFinished = { actions.onFontSet(state.fontStep.toInt()) },
        valueRange = 0f..(fontSteps - 1).toFloat(),
        steps = fontSteps - 2,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .semantics {
                // العنوان فوق الشريط بيسمّيه، فالشريط بيعلن قيمته بس من غير ما يكرر الاسم.
                // The heading above names it, so the slider announces only its value, not the name again.
                stateDescription = state.fontStatus
            }
    )
    // معاينة حجم الخط: السطر ده نفسه بيتكتب بالحجم المختار، عشان المستخدم يشوفه قبل ما يحفظ.
    // A font-size preview: this line itself is drawn at the chosen size, so it is seen before saving.
    Text(
        text = state.fontStatus,
        color = LocalMaatColors.current.text,
        fontSize = (14 + state.fontStep).sp,
        modifier = Modifier.padding(top = 6.dp)
    )

    Heading(stringResource(R.string.settings_font_family_heading))
    ActionRow(state.fontFamilyLabel, actions::onFontFamilyPick)

    Heading(stringResource(R.string.settings_font_weight_heading))
    ActionRow(state.fontWeightLabel, actions::onFontWeightPick)

    ActionRow(stringResource(R.string.settings_back), actions::onBackToSections)
}

/** عنوان قسم: ذهبي صغير زي الملف، وبيتقري عنوان عند قارئ الشاشة. */
/** A section title: small gold like the file, and read as a heading. */
@Composable
private fun Heading(text: String) {
    val c = LocalMaatColors.current
    Text(
        text = text,
        color = c.heading,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 22.dp, bottom = 2.dp)
            .semantics { heading(); contentDescription = text }
    )
}

/** صف عادي: الاسم في الأول، وسهم في الآخر، والصف كله بيتضغط. */
/** An ordinary row: the name first, an arrow at the end, and the whole row is pressable. */@Composable
private fun ActionRow(label: String, onClick: () -> Unit) = ActionRow(label, "", onClick)

/** صف بزرار وسم اختبار، عشان الفحوص تلاقيه من غير ما تعتمد على نصه. */
/** A row with a test tag, so a test finds it without depending on its wording. */
@Composable
private fun ActionRow(label: String, tag: String, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            .border(BorderStroke(1.dp, c.stroke), RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .then(if (tag.isBlank()) Modifier else Modifier.testTag(tag))
            .padding(horizontal = 16.dp)
    ) {
        Text(
            text = label,
            color = c.text,
            fontSize = 17.sp,
            modifier = Modifier.weight(1f)
        )
        // السهم بيفضل في آخر السطر، وبيتقلب مع اتجاه العربية.
        // The arrow stays at the end of the row and follows the Arabic direction.
        Icon(
            painter = painterResource(com.maat.legal.util.Rtl.chevron(LocalContext.current)),
            contentDescription = null,
            tint = c.accent2,
            modifier = Modifier.size(22.dp)
        )
    }
}

/** الزر الذهبي المتدرّج: للتدقيق على التحديث والحفظ بس. */
/** The gold gradient button: only for the update check and saving. */
@Composable
private fun GoldButton(label: String, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(c.heading, c.accent)))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = Color(0xFF0A1830), fontSize = 17.sp, fontWeight =FontWeight.Bold)
    }
}

/** صف اختيار واحد: الراديو بيعلن المختار، والسطر كله بيتضغط. */
/** A single-choice row: the radio announces what is chosen, and the whole row is pressable.*/
@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = c.heading, unselectedColor =c.accent2)
        )
        Text(
            text = label,
            color = c.text,
            fontSize = 17.sp,
            modifier = Modifier
                .padding(start = 12.dp)
                .weight(1f)
        )
    }
}
