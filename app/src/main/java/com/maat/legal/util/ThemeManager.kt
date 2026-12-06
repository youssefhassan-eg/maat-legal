package com.maat.legal.util

import android.content.Context
import android.content.res.Configuration
import com.maat.legal.R

/**
 * The app look, stored on the device: a colour theme (palette), a light/dark mode (on, off or follow
 * the system, which is the default) and the reading text size. No account, no network.
 */
object ThemeManager {
    private const val PREFS = "maat_look"
    private const val KEY_THEME = "theme"
    private const val KEY_COLOUR = "colour"
    private const val KEY_MODE = "mode"
    private const val KEY_STEP = "font_step"
    private const val KEY_FONT_FAMILY = "font_family"
    private const val KEY_FONT_WEIGHT = "font_weight"

    const val MODE_SYSTEM = "system"
    const val MODE_LIGHT = "light"
    const val MODE_DARK = "dark"
    /**
     * التلات اختيارات اللي في الإعدادات: حسب النظام، فاتح، داكن.
     * )الافتراضي للمستخدم الجديد، ولما النظام ما يحددش، هو الداكن (الكحلي والذهبي.
     *
     * The three choices in settings: follow the system, light, dark. The default for a new user, and
     * whenever the system does not say, is dark (navy and gold).
     */
    val modes = listOf(MODE_SYSTEM, MODE_LIGHT, MODE_DARK)

    /** A colour theme: one light and one dark style. [key] is what is stored. */
    data class ThemeOption(val key: String, val light: Int, val dark: Int, val nameRes: Int, val descRes: Int) {
        /** The style for the current resolved mode, set by [theme]. */
        var style: Int = light
    }

    // The doctor's call, December 2026: navy is the default look; the gold stays as a choice
    // in settings, never as the default. Each option pins its own style, so picking gold never
    // leaks the old gray dark variant. The older four themes stay defined but hidden until
    // their colours are fixed; a stored key for one of them falls back to navy for now.
    /**
     * سمة واحدة بمتغيرين: الداكنة كحلي وذهبي، والفاتحة ذهبي وأبيض. الشاشات واحدة، والفرق في القيم.
     * One theme with two variants: dark is navy and gold, light is gold and white. The screens are
     * the same; only the values differ.
     */
    val themes = listOf(
        // الفاتحة بقت الذهبي والأبيض: ألوانها من Theme.Maat.Light، مش من نسخة الكحلي الفاتحة
        // اللي كانت بتسحب أزرق للفواتح. الداكنة كحلي وذهبي من Theme.Maat.Dark.
        // Light is gold and white now: its colours come from Theme.Maat.Light, not from the old
        // navy-light variant that pulled blue into the light mode. Dark is navy and gold.
        ThemeOption("maat", R.style.Theme_Maat_Light, R.style.Theme_Maat_NavyDark, R.string.theme_maat, R.string.theme_maat_desc)
    )

    /** Defined but not offered: contrast, sepia, ocean and forest return once their palettes pass review. */
    val hiddenThemes = listOf(
        ThemeOption("contrast", R.style.Theme_Maat_ContrastDark, R.style.Theme_Maat_ContrastDark, R.string.theme_contrast, R.string.theme_contrast_desc),
        ThemeOption("sepia", R.style.Theme_Maat_Sepia, R.style.Theme_Maat_Sepia, R.string.theme_sepia2, R.string.theme_sepia2_desc),
        ThemeOption("ocean", R.style.Theme_Maat_OceanDark, R.style.Theme_Maat_OceanDark, R.string.theme_ocean, R.string.theme_ocean_desc),
        ThemeOption("forest", R.style.Theme_Maat_ForestDark, R.style.Theme_Maat_ForestDark, R.string.theme_forest, R.string.theme_forest_desc)
    )

    /** Text size steps, as a multiple of the phone's own font size. */
    // سقف حجم الخط تحت الضعف: ملاحظة الدكتور إن السقف كان مبالغًا فيه.
    // The top text size stays under double: the doctor's note was that the cap was too much.
    val fontSteps = floatArrayOf(0.9f, 1.0f, 1.15f, 1.3f, 1.45f, 1.6f, 1.75f)

    // لون التطبيق منفصل عن وضع الإضاءة: كحلي أو ذهبي، وكل لون له نسخة فاتحة ونسخة داكنة،
    // فالمستخدم عنده أربع توليفات، وده اللي في ملفي التصميم.
    // The app colour is separate from the lighting mode: navy or gold, and each colour has a light
    // and a dark version, so the user has four combinations, which is what the two design files show.
    const val COLOUR_NAVY = "navy"
    const val COLOUR_GOLD = "gold"

    /** A colour: one style for the light mode and one for the dark mode. */
    data class ColourOption(val key: String, val light: Int, val dark: Int, val nameRes: Int, val descRes: Int)

    val colours = listOf(
        ColourOption(COLOUR_NAVY, R.style.Theme_Maat_NavyLight, R.style.Theme_Maat_NavyDark, R.string.theme_navy, R.string.theme_navy_desc),
        ColourOption(COLOUR_GOLD, R.style.Theme_Maat_GoldLight, R.style.Theme_Maat_GoldDark, R.string.theme_gold, R.string.theme_gold_desc)
    )
    const val DEFAULT_STEP = 1

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** سمة واحدة بس؛ المفتاح ثابت، والاختيار الحقيقي بقى في [mode]. */
    /** There is only one theme now; the key is fixed and the real choice lives in [mode]. */
    fun themeKey(c: Context): String = "maat"

    /** محفوظة للتوافق مع الإعدادات القديمة: أي مفتاح قديم بيتحول للسمة الواحدة. */
    /** Kept for old stored settings: any old key resolves to the one theme. */
    fun setThemeKey(c: Context, key: String) { prefs(c).edit().putString(KEY_THEME, "maat").apply() }

    /** السمة المختارة: فاتح أو داكن، والافتراضي داكن. */
    /** The chosen theme: light or dark, dark by default. */
    fun mode(c: Context): String {
        val raw = prefs(c).getString(KEY_MODE, MODE_DARK)
        return if (raw == MODE_LIGHT || raw == MODE_DARK || raw == MODE_SYSTEM) raw!! else MODE_DARK
    }

    fun setMode(c: Context, mode: String) { prefs(c).edit().putString(KEY_MODE, mode).apply() }

    fun isDark(c: Context): Boolean = when (mode(c)) {
        MODE_DARK -> true
        MODE_LIGHT -> false
        else -> (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==Configuration.UI_MODE_NIGHT_YES
    }

    /** اللون المختار؛ أي مفتاح قديم مش معروف بيرجع للكحلي، لون التطبيق. */
    /** The chosen colour; an unknown old key falls back to navy, the app's own colour. */
    fun colourKey(c: Context): String {
        val raw = prefs(c).getString(KEY_COLOUR, COLOUR_NAVY) ?: COLOUR_NAVY
        return if (colours.any { it.key == raw }) raw else COLOUR_NAVY
    }

    fun setColour(c: Context, key: String) { prefs(c).edit().putString(KEY_COLOUR, key).apply() }

    fun colour(c: Context): ColourOption = colours.firstOrNull { it.key == colourKey(c) } ?: colours[0]

    /** الستايل اللي بيتطبق: نسخة اللون المختار، فاتحة أو داكنة حسب وضع الإضاءة. */
    /** The style to apply: the chosen colour's light or dark version, per the lighting mode. */
    fun theme(c: Context): ThemeOption {
        val t = themes.firstOrNull { it.key == themeKey(c) } ?: themes[0]
        val col = colour(c)
        t.style = if (isDark(c)) col.dark else col.light
        return t
    }

    fun fontStep(c: Context): Int = prefs(c).getInt(KEY_STEP, DEFAULT_STEP).coerceIn(0, fontSteps.size - 1)
    fun setFontStep(c: Context, step: Int) { prefs(c).edit().putInt(KEY_STEP, step.coerceIn(0, fontSteps.size - 1)).apply() }

    /** One string that changes whenever the look changes; activities compare it to know when to recreate. */
    fun signature(c: Context): String = themeKey(c) + "|" + colourKey(c) + "|" + mode(c) + "|" + isDark(c) + "|" +fontStep(c)

    fun percent(step: Int): Int = Math.round(fontSteps[step] * 100f)

    // ---------------------------------------------------------------- font family and weight

    /** الخط المختار: الافتراضي (تجوال)، أميري، أو نسخ. */
    /** The chosen font: the default (Tajawal), Amiri, or Naskh. */
    fun fontFamily(c: Context): String =
        prefs(c).getString(KEY_FONT_FAMILY, com.maat.legal.data.UserSettings.FONT_DEFAULT)
            ?: com.maat.legal.data.UserSettings.FONT_DEFAULT

    fun setFontFamily(c: Context, key: String) { prefs(c).edit().putString(KEY_FONT_FAMILY, key).apply() }

    /** وزن الخط: أخف، عادي، أو أثقل. */
    /** The text weight: lighter, normal, or heavier. */
    fun fontWeight(c: Context): String =
        prefs(c).getString(KEY_FONT_WEIGHT, com.maat.legal.data.UserSettings.WEIGHT_NORMAL)
            ?: com.maat.legal.data.UserSettings.WEIGHT_NORMAL

    fun setFontWeight(c: Context, key: String) { prefs(c).edit().putString(KEY_FONT_WEIGHT, key).apply() }

    /**
     * بيمشي الخط المختار على الشاشة، لازم يتنادى قبل ما الشاشة ترسم أول عنصر.
     * Applies the chosen font to the screen; it must be called before the screen draws anything.
     */
    fun applyFontOverlay(activity: android.app.Activity) {
        val overlay = when (fontFamily(activity)) {
            com.maat.legal.data.UserSettings.FONT_AMIRI -> R.style.ThemeOverlay_Maat_Font_Amiri
            com.maat.legal.data.UserSettings.FONT_NASKH -> R.style.ThemeOverlay_Maat_Font_Naskh
            else -> 0
        }
        if (overlay != 0) activity.theme.applyStyle(overlay, true)
    }

    /** The context with the chosen text size applied on top of the phone's own setting. */
    fun wrap(base: Context): Context {
        val cfg = Configuration(base.resources.configuration)
        cfg.fontScale = base.resources.configuration.fontScale * fontSteps[fontStep(base)]
        return base.createConfigurationContext(cfg)
    }
}
