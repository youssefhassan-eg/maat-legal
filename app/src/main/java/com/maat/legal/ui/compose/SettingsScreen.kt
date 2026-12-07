package com.maat.legal.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.data.UserSettings
import com.maat.legal.util.ThemeManager
import kotlin.math.roundToInt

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
    var isNavy by mutableStateOf(isNavy)
    var fontStatus by mutableStateOf(fontStatus)
    var fontScale by mutableStateOf(fontScale)
    var fontScaleNow by mutableStateOf(fontScaleNow)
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
    fun onSaveGeneral()
    fun onFontPreview(scale: Float)
    fun onFontSet(scale: Float)
    fun onModePick()
    /** اختيار السمة: أبيض وذهبي، أو كحلي. / Pick the theme: white and gold, or navy. */
    fun onThemeOption(navy: Boolean)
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

    // المحافظة والجامعة انتقلوا لشاشة إنشاء الحساب، والكلية بقت وصف ثابت للتطبيق كله، فمفيش
    // اختيار مكان الدراسة هنا خلاص.
    // The governorate and the university moved to the create-account screen, and the faculty is now
    // a fixed label for the whole app, so there is no place-of-study choice here any more.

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
private fun LookSection(state: SettingsUiState, actions: SettingsActions) {
    Heading(stringResource(R.string.settings_section_look))

    Heading(stringResource(R.string.settings_theme_heading))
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

    Heading(stringResource(R.string.settings_font_heading))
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

    Heading(stringResource(R.string.settings_font_family_heading))
    ActionRow(state.fontFamilyLabel, actions::onFontFamilyPick)

    Heading(stringResource(R.string.settings_font_weight_heading))
    ActionRow(state.fontWeightLabel, actions::onFontWeightPick)

    ActionRow(stringResource(R.string.settings_back), actions::onBackToSections)
}

/**
 * خيار سمة واحد: معاينة 40×40 بنصف قطر 10 بلون السطح ونقطة اللون، والاسم تحتها،
 * والمحدد بحد ذهبي 1.6 وعلامة صح 13. مساحة اللمس 48 على الأقل، وبيتقري خيار اختيار واحد.
 *
 * One theme option: a 40x40 preview with a 10 radius showing the surface and the dot colour, the
 * name under it, and the chosen one carries a 1.6 gold edge and a 13 check. At least a 48 touch
 * area, read as a single-choice option.
 */
@Composable
private fun ThemeOptionCard(
    selected: Boolean,
    label: String,
    surface: Color,
    dot: Color,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = LocalMaatColors.current
    val spoken = if (selected) label + "، " + stringResource(R.string.theme_selected_short) else label
    Column(
        modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(c.card)
            .border(
                width = if (selected) 1.6.dp else 1.dp,
                color = if (selected) Color(0xFFB08A2E) else c.stroke,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable { onClick() }
            .padding(10.dp)
            .testTag(tag)
            .semantics {
                role = Role.RadioButton
                this.selected = selected
                contentDescription = spoken
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(surface)
                .border(1.dp, Color(0x33B08A2E), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(dot))
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            Text(label, color = c.text, fontSize = 13.sp)
            if (selected) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = Color(0xFFB08A2E),
                    modifier = Modifier.padding(start = 4.dp).size(13.dp)
                )
            }
        }
    }
}

/**
 * مؤشر حجم الخط: مسار 6 كريمي والممتلئ ذهبي والمقبض 24 أبيض بحد ذهبي 1.6، و«أ» صغيرة على اليمين
 * و«أ» كبيرة على الشمال. السحب مستمر: المؤشر والنص بيتحركوا مع الإصبع في كل بكسل، مفيش قفزات
 * بين أحجام ثابتة. وقارئ الشاشة بيزوّد وينقص من غير ما يشوف الشاشة، لأن الشريط معلن كـadjustable
 * بمدى مستمر.
 *
 * The text-size slider: a 6 cream track with a gold filled part and a 24 white handle edged in
 * gold, a small "أ" on the right and a large one on the left. The drag is continuous: the handle and
 * the text move with the finger pixel by pixel, with no jumps between fixed sizes. A screen reader
 * raises and lowers it without seeing the screen, because the bar is declared adjustable over a
 * continuous range.
 */
@Composable
private fun FontSizeSlider(
    scale: Float,
    statusLine: String,
    name: String,
    onPreview: (Float) -> Unit,
    onCommit: (Float) -> Unit
) {
    val c = LocalMaatColors.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val gold = Color(0xFFB08A2E)
    val cream = Color(0xFFEFE6CB)
    val min = ThemeManager.MIN_SCALE
    val max = ThemeManager.MAX_SCALE
    // النسبة اللي المؤشر عليها من أول الشريط: صفر عند أصغر حجم وواحد عند أكبره.
    // The handle's fraction along the track: zero at the smallest size and one at the largest.
    fun fractionOf(v: Float): Float = (v.coerceIn(min, max) - min) / (max - min)
    fun scaleAt(fraction: Float): Float = min + (max - min) * fraction.coerceIn(0f, 1f)
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // أول عنصر في العربي هو اليمين، فالألف الصغيرة بتتكتب الأول والكبيرة الآخر.
        // The first child is the right in Arabic, so the small alef comes first and the large last.
        Text("أ", color = c.textSecondary, fontSize = 12.sp)
        Box(
            Modifier
                .weight(1f)
                .padding(horizontal = 10.dp)
                .height(48.dp)
                .testTag("font_slider")
                .semantics {
                    contentDescription = name
                    stateDescription = statusLine
                    // مدى مستمر: قارئ الشاشة بيحرك المؤشر حركات صغيرة، مفيش درجات ثابتة.
                    // A continuous range: the screen reader moves the handle in small moves, with no
                    // fixed steps.
                    progressBarRangeInfo = ProgressBarRangeInfo(scale, min..max)
                    setProgress { target ->
                        val v = target.coerceIn(min, max)
                        onPreview(v)
                        onCommit(v)
                        true
                    }
                }
                .pointerInput(min, max, rtl) {
                    fun xFraction(x: Float): Float {
                        val f = (x / size.width).coerceIn(0f, 1f)
                        return if (rtl) 1f - f else f
                    }
                    detectTapGestures { off ->
                        val v = scaleAt(xFraction(off.x))
                        onPreview(v)
                        onCommit(v)
                    }
                }
                .pointerInput(min, max, rtl) {
                    // القيمة بتتغير مع كل حركة إصبع، والحفظ عند رفع الإصبع.
                    // The value changes with every finger movement, and it is saved on lift.
                    var last = scale
                    fun xFraction(x: Float): Float {
                        val f = (x / size.width).coerceIn(0f, 1f)
                        return if (rtl) 1f - f else f
                    }
                    detectDragGestures(
                        onDragStart = { off -> last = scaleAt(xFraction(off.x)); onPreview(last) },
                        onDrag = { change, _ -> last = scaleAt(xFraction(change.position.x)); onPreview(last) },
                        onDragEnd = { onCommit(last) }
                    )
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val midY = size.height / 2f
                val inset = 12.dp.toPx()
                val usable = size.width - inset * 2
                val f = fractionOf(scale)
                val handleX = if (rtl) inset + usable * (1f - f) else inset + usable * f
                drawRoundRect(
                    color = cream,
                    topLeft = androidx.compose.ui.geometry.Offset(inset, midY - 3.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(usable, 6.dp.toPx()),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )
                val startX = if (rtl) handleX else inset
                val endX = if (rtl) inset + usable else handleX
                drawRoundRect(
                    color = gold,
                    topLeft = androidx.compose.ui.geometry.Offset(minOf(startX, endX), midY - 3.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(kotlin.math.abs(endX - startX), 6.dp.toPx()),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )
                drawCircle(color = Color.White, radius = 12.dp.toPx(), center = androidx.compose.ui.geometry.Offset(handleX, midY))
                drawCircle(color = gold, radius = 12.dp.toPx(), center = androidx.compose.ui.geometry.Offset(handleX, midY), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6.dp.toPx()))
            }
        }
        Text("أ", color = c.textSecondary, fontSize = 20.sp)
    }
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
