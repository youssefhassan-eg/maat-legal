package com.maat.legal.ui

import com.maat.legal.R
import com.maat.legal.util.ThemeManager

/**
 * سطور الشاشة المكتوبة: اسم الوضع، وحالة الخط، واسم العائلة والوزن، والدرجة، وسطر الخروج.
 * كلها بترجع نص جاهز للعرض من الموارد، ومافيش فيها أي حالة.
 *
 * The screen's written lines: the mode name, the font status, the family and weight names, the size
 * label, and the leave row. All of them return display text from resources and hold no state.
 */

internal fun SettingsActivity.leaveText() = getString(
    if (SessionGuard.goesHome(this)) R.string.leave_row_home else R.string.leave_row_same
)

internal fun SettingsActivity.fontLine(scale: Float): String {
    var line = getString(R.string.font_status, ThemeManager.percent(scale))
    if (scale <= ThemeManager.MIN_SCALE + 0.001f) line += ". " + getString(R.string.font_at_min)
    if (scale >= ThemeManager.MAX_SCALE - 0.001f) line += ". " + getString(R.string.font_at_max)
    return line
}

/** الوضع الحالي: حسب النظام، فاتح، أو داكن. / The current mode: system, light, or dark. */
internal fun SettingsActivity.modeLine(): String = getString(
    when (ThemeManager.mode(this)) {
        ThemeManager.MODE_LIGHT -> R.string.mode_light
        ThemeManager.MODE_SYSTEM -> R.string.mode_system
        else -> R.string.mode_dark
    }
)

internal fun SettingsActivity.fontFamilyLine(key: String): String = getString(
    when (key) {
        com.maat.legal.data.UserSettings.FONT_AMIRI -> R.string.font_family_amiri
        com.maat.legal.data.UserSettings.FONT_NASKH -> R.string.font_family_naskh
        else -> R.string.font_family_default
    }
)

internal fun SettingsActivity.fontWeightLine(key: String): String = getString(
    when (key) {
        com.maat.legal.data.UserSettings.WEIGHT_LIGHT -> R.string.font_weight_light
        com.maat.legal.data.UserSettings.WEIGHT_BOLD -> R.string.font_weight_bold
        else -> R.string.font_weight_normal
    }
)

/** ثلاث درجات مسمّاة فوق الشريط، والشريط نفسه بيمشي على السبع درجات كلها. */
/** Three named sizes above the slider, while the slider itself walks all seven steps. */
internal fun SettingsActivity.fontSizeLine(step: Int): String {
    val n = ThemeManager.fontSteps.size
    val res = when {
        step <= n / 3 -> R.string.settings_size_small
        step <= (n * 2) / 3 -> R.string.settings_size_medium
        else -> R.string.settings_size_large
    }
    return getString(R.string.settings_size_label, getString(res))
}
