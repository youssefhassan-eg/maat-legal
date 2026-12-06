package com.maat.legal.data

/**
 * إعدادات المستخدم كاملة، في مكان واحد.
 * Every setting a user can change, in one place.
 *
 * The same shape is stored in three places: the local cache (SharedPreferences), the Firebase
 * document under the user, and the copy the screens read. Firebase is the source; the local copy
 * is what makes the app work with no network.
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
    /** لون التطبيق: "navy" (أو )الافتراضي "gold". */
    /** The app colour: "navy" (the default) or "gold". */
    val themeKey: String = "navy",
    /** السمة: "dark" (أو )الافتراضية "light". */
    /** The theme: "dark" (the default) or "light". */
    val appTheme: String = THEME_DARK,
    /** Index into ThemeManager.fontSteps. */
    val fontStep: Int = 1,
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

        val LANGUAGES = listOf(AR, EN)
        val APP_THEMES = listOf(THEME_DARK, THEME_LIGHT)
        val FONT_FAMILIES = listOf(FONT_DEFAULT, FONT_AMIRI, FONT_NASKH)
        val FONT_WEIGHTS = listOf(WEIGHT_LIGHT, WEIGHT_NORMAL, WEIGHT_BOLD)
    }
}
