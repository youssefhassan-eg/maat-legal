package com.maat.legal.ui.compose

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.maat.legal.R
import com.maat.legal.util.ThemeManager

/**
 * The app's own colours, read from the same theme attributes the XML screens use. Compose has no
 * way to see ?attr/maatText, so every Compose screen reads them once here and takes them from
 * [LocalMaatColors]; that is what keeps a Compose screen on the navy page instead of drawing
 * near-black text on it.
 */
@Immutable
data class MaatColors(
    val bg: Color,
    val card: Color,
    val stroke: Color,
    val text: Color,
    val textSecondary: Color,
    /** عناوين الأقسام: ذهبي مختلف عن الذهبي بتاع الأزرار. / Section titles: a gold of their own. */
    val heading: Color,
    val accent: Color,
    val onAccent: Color,
    val accent2: Color,
    val onAccent2: Color,
    val divider: Color,
    val selected: Color,
    /** The page background drawable (?attr/maatAppBg): the real gradient, not one flat colour. */
    val appBg: Int,
    val isDark: Boolean
)

val LocalMaatColors = staticCompositionLocalOf {
    MaatColors(
        bg = Color(0xFF0A1830),
        card = Color(0xFF122A4D),
        stroke = Color(0xFF33517E),
        text = Color(0xFFEAF1FB),
        textSecondary = Color(0xFFA9BEDD),
        heading = Color(0xFFDDB955),
        accent = Color(0xFF7FB2E8),
        onAccent = Color(0xFF071527),
        accent2 = Color(0xFF9CC3EE),
        onAccent2 = Color(0xFF0A1A30),
        divider = Color(0xFF2E4A70),
        selected = Color(0xFF1E3E6B),
        appBg = 0,
        isDark = true
    )
}

private val ATTRS = intArrayOf(
    R.attr.maatBg,
    R.attr.maatCard,
    R.attr.maatStroke,
    R.attr.maatText,
    R.attr.maatTextSecondary,
    R.attr.maatAccent,
    R.attr.maatOnAccent,
    R.attr.maatAccent2,
    R.attr.maatOnAccent2,
    R.attr.maatDivider,
    R.attr.maatSelected,
    R.attr.maatAppBg,
    R.attr.maatHeading
)

/** The current look as Compose colours. Cheap enough to call once per composition of a screen. */
fun maatColors(context: Context): MaatColors {
    val a = context.theme.obtainStyledAttributes(ATTRS)
    val bg = Color(a.getColor(0, 0xFF0A1830.toInt()))
    val colors = MaatColors(
        bg = bg,
        card = Color(a.getColor(1, 0xFF122A4D.toInt())),
        stroke = Color(a.getColor(2, 0xFF33517E.toInt())),
        text = Color(a.getColor(3, 0xFFEAF1FB.toInt())),
        textSecondary = Color(a.getColor(4, 0xFFA9BEDD.toInt())),
        heading = Color(a.getColor(12, 0xFFDDB955.toInt())),
        accent = Color(a.getColor(5, 0xFF7FB2E8.toInt())),
        onAccent = Color(a.getColor(6, 0xFF071527.toInt())),
        accent2 = Color(a.getColor(7, 0xFF9CC3EE.toInt())),
        onAccent2 = Color(a.getColor(8, 0xFF0A1A30.toInt())),
        divider = Color(a.getColor(9, 0xFF2E4A70.toInt())),
        selected = Color(a.getColor(10, 0xFF1E3E6B.toInt())),
        appBg = a.getResourceId(11, 0),
        isDark = bg.luminance() < 0.4f
    )
    a.recycle()
    return colors
}

/**
 * تدرّج الصفحة نفسه، بنفس درجات ملف التصميم، بيتُرسم في Compose مباشرة بدل ما يعتمد على
 * drawable ممكن ما يرسمش. كحلي فوق والذهب بيطلع من تحت، وفي الفاتح أبيض فوق والذهبي الفاتح تحت.
 *
 * The page gradient itself, at the design file's stops, drawn directly in Compose instead of relying
 * on a drawable that may not paint. Navy on top with the gold rising from below; in light, white on
 * top with the light gold below.
 */
fun maatPageBrush(isDark: Boolean): androidx.compose.ui.graphics.Brush {
    val stops = if (isDark) listOf(
        // الكحلي بيفضل كحلي لآخر الصفحة، والذهب لمعة خفيفة جدًا عند الحرف بس — مفيش بنّي في ثيم كحلي.
        // The navy stays navy to the last of the page, with only a very faint gold glint at the very
        // edge: there is no brown in a navy theme.
        // تدرّج ملف سميرة للكحلي: 132A4C فوق، وبعده 16304F و1A3757 و1C3A5C، والتوهج الذهبي
        // بيتضاف فوقه في PageBackdrop. / Samira's navy gradient, with the gold glow added on top in
        // PageBackdrop.
        0f to Color(0xFF132A4C), 0.40f to Color(0xFF16304F), 0.70f to Color(0xFF1A3757), 1f to Color(0xFF1C3A5C)
    ) else listOf(
        0f to Color(0xFFFFFFFF), 0.42f to Color(0xFFFFFFFF), 0.62f to Color(0xFFFCF8ED),
        0.78f to Color(0xFFF7EDCF), 0.90f to Color(0xFFF0DEAB), 1f to Color(0xFFE7C987)
    )
    return androidx.compose.ui.graphics.Brush.verticalGradient(colorStops =stops.toTypedArray())
}

/**
 * Wraps a Compose screen in the app's look: the same palette as the XML screens, the chosen
 * reading size, and a dark or light Material scheme that matches the page it sits on.
 */
@Composable
fun MaatTheme(colors: MaatColors = maatColors(LocalContext.current), content: @Composable () -> Unit) {
    val scheme = if (colors.isDark) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            primaryContainer = colors.selected,
            onPrimaryContainer = colors.text,
            secondary = colors.accent2,
            onSecondary = colors.onAccent2,
            background = colors.bg,
            onBackground = colors.text,
            surface = colors.card,
            onSurface = colors.text,
            surfaceVariant = colors.card,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.stroke,
            outlineVariant = colors.divider,
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005)
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            primaryContainer = colors.selected,
            onPrimaryContainer = colors.text,
            secondary = colors.accent2,
            onSecondary = colors.onAccent2,
            background = colors.bg,
            onBackground = colors.text,
            surface = colors.card,
            onSurface = colors.text,
            surfaceVariant = colors.card,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.stroke,
            outlineVariant = colors.divider
        )
    }
    // The reading size the person picked in settings: sp grows, dp stays where it is.
    val context = LocalContext.current
    val step = ThemeManager.fontSteps[ThemeManager.fontStep(context)]
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalMaatColors provides colors,
        LocalDensity provides Density(density.density, density.fontScale * step)
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
