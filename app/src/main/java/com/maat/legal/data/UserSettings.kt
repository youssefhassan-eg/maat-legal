package com.maat.legal.data

import com.maat.legal.util.ThemeManager

/**
 * إعدادات المستخدم كاملة، في مكان واحد.
 * Every setting a user can change, in one place.
 */
data class UserSettings(
    /** "ar" or "en". Arabic is the app's own language and the default. */
    val language: String = AR,
    /** One of [Governorates.ALL]; empty until the user picks one. */
    val governorate: String = "",
    /** A university name from [Universities.ALL]; empty until picked. */
    val university: String = "",
    /** A faculty name from the chosen university, or a general one; empty until picked. */
    val faculty: String = "",
    /** لون التطبيق: "navy" (الافتراضي) أو "gold". */
    val themeKey: String = THEME_KEY_NAVY,
    /** السمة: "dark" (الافتراضية) أو "light". */
    val appTheme: String = THEME_DARK,
    /** Index into ThemeManager.fontSteps. */
    val fontStep: Int = 1,
    /**
     * المقياس المستمر اللي المستخدم ظبطه بالسحب، وهو الحقيقة اللي بتتطبق على النص. صفر معناه
     * «مش متسجل» فالدرجة [fontStep] هي اللي بتحكم، وده حال النسخ القديمة.
     *
     * The continuous scale the user set by dragging, and the truth applied to the text. Zero means
     * "not recorded", so [fontStep] decides, which is the case for older installs.
     */
    val fontScale: Float = 0f,
    /** "default", "amiri" or "naskh". */
    val fontFamily: String = FONT_DEFAULT,
    /** "light", "normal" or "bold". */
    val fontWeight: String = WEIGHT_NORMAL
) {
    companion object {
        const val AR = "ar"
        const val EN = "en"
        const val THEME_DARK = "dark"
        const val THEME_LIGHT = "light"
        const val FONT_DEFAULT = "default"
        const val FONT_AMIRI = "amiri"
        const val FONT_NASKH = "naskh"
        const val WEIGHT_LIGHT = "light"
        const val WEIGHT_NORMAL = "normal"
        const val WEIGHT_BOLD = "bold"

        /**
         * مفاتيح لون التطبيق، بنفس نصوص [ThemeManager] اللي بيحفظها ويعرضها، عشان النص الخام
         * "navy" مايتكتبش في مكان تاني ويغيّر معنى القيمة لوحده.
         *
         * The app colour keys, carrying the same strings [ThemeManager] stores and shows, so the raw
         * "navy" is not written anywhere else and cannot drift from what the theme reads.
         */
        const val THEME_KEY_NAVY = ThemeManager.COLOUR_NAVY
        const val THEME_KEY_GOLD = ThemeManager.COLOUR_GOLD

        val LANGUAGES = listOf(AR, EN)
        val THEME_KEYS = listOf(THEME_KEY_NAVY, THEME_KEY_GOLD)
        val APP_THEMES = listOf(THEME_DARK, THEME_LIGHT)
        val FONT_FAMILIES = listOf(FONT_DEFAULT, FONT_AMIRI, FONT_NASKH)
        val FONT_WEIGHTS = listOf(WEIGHT_LIGHT, WEIGHT_NORMAL, WEIGHT_BOLD)
    }
}
