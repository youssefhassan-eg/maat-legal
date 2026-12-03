package com.maat.legal.util

import android.content.Context
import android.content.res.Configuration
import com.maat.legal.R

/** The app theme and reading text size, stored on the device. No account, no network. */
object ThemeManager {
    private const val PREFS = "maat_look"
    private const val KEY_THEME = "theme"
    private const val KEY_STEP = "font_step"

    data class ThemeOption(val key: String, val style: Int, val nameRes: Int, val descRes: Int)

    val themes = listOf(
        ThemeOption("light", R.style.Theme_Maat_Light, R.string.theme_light, R.string.theme_light_desc),
        ThemeOption("dark", R.style.Theme_Maat_Dark, R.string.theme_dark, R.string.theme_dark_desc),
        ThemeOption("contrast_dark", R.style.Theme_Maat_ContrastDark, R.string.theme_contrast_dark, R.string.theme_contrast_dark_desc),
        ThemeOption("contrast_light", R.style.Theme_Maat_ContrastLight, R.string.theme_contrast_light, R.string.theme_contrast_light_desc),
        ThemeOption("sepia", R.style.Theme_Maat_Sepia, R.string.theme_sepia, R.string.theme_sepia_desc)
    )

    /** Text size steps, as a multiple of the phone's own font size. */
    val fontSteps = floatArrayOf(0.9f, 1.0f, 1.15f, 1.3f, 1.5f, 1.75f, 2.0f)
    const val DEFAULT_STEP = 1

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun themeKey(c: Context): String = prefs(c).getString(KEY_THEME, "light") ?: "light"
    fun setThemeKey(c: Context, key: String) { prefs(c).edit().putString(KEY_THEME, key).apply() }
    fun theme(c: Context): ThemeOption = themes.firstOrNull { it.key == themeKey(c) } ?: themes[0]

    fun fontStep(c: Context): Int = prefs(c).getInt(KEY_STEP, DEFAULT_STEP).coerceIn(0, fontSteps.size - 1)
    fun setFontStep(c: Context, step: Int) { prefs(c).edit().putInt(KEY_STEP, step.coerceIn(0, fontSteps.size - 1)).apply() }

    /** One string that changes whenever the look changes; activities compare it to know when to recreate. */
    fun signature(c: Context): String = themeKey(c) + "|" + fontStep(c)

    fun percent(step: Int): Int = Math.round(fontSteps[step] * 100f)

    /** The context with the chosen text size applied on top of the phone's own setting. */
    fun wrap(base: Context): Context {
        val cfg = Configuration(base.resources.configuration)
        cfg.fontScale = base.resources.configuration.fontScale * fontSteps[fontStep(base)]
        return base.createConfigurationContext(cfg)
    }
}
