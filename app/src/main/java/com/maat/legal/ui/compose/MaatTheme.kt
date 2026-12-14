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
 * نقطة توقف الذهبي: نسبة ارتفاع الشاشة اللي عندها يبدأ الذهبي، وهي واحدة في النسختين بالظبط.
 * الذهبي بيصعد من الحد السفلي ويقف عند النقطة دي، فمايوصلش لنص الشاشة (سميرة، الجولة التالتة، البند ١).
 *
 * The gold's stop point: the share of the screen height where the gold begins, exactly the same in
 * both versions. The gold rises from the bottom edge and stops at this point, so it never reaches
 * the middle of the screen (Samira, round three, item 1).
 */
const val PAGE_GOLD_TOP = 0.62f

/**
 * درجات تدرّج الصفحة. النسب واحدة في النسختين، فالتدرّج بيقف عند نفس النقطة في الكحلي والأبيض
 * والذهبي؛ اللي بيتغيّر الألوان بس.
 *
 * The page gradient's stops. The fractions are the same in both versions, so the gradient stops at
 * the same point in navy and in gold-and-white; only the colours change.
 */
fun maatPageStops(isDark: Boolean): List<Pair<Float, Int>> = if (isDark) listOf(
    // تدرّج ملف سميرة للكحلي: 132A4C فوق، وبعده 16304F و1A3757، والذهب بيصعد من الحد السفلي
    // ويقف عند PAGE_GOLD_TOP زي الفاتح بالظبط (سميرة، الجولة التالتة، البند ١).
    // Samira's navy gradient: 132A4C at the top, then 16304F and 1A3757, with the gold rising from
    // the bottom edge and stopping at PAGE_GOLD_TOP exactly like the light version.
    // الذهبي بيتكتب معتم زي النسخة الفاتحة، مش شفاف فوق الكحلي: الشفافية كانت بتخلط الذهبي بالكحلي
    // فيطلع بني عند الحد السفلي. آخر درجة هي نفس ذهب آخر درجة في الأبيض والذهبي بالظبط.
    // The gold is written opaque like the light version, not translucent over the navy: the
    // translucency mixed the gold into the navy and came out brown at the bottom edge. The last stop
    // is the very same gold as the light version's last stop.
    0f to 0xFF132A4C.toInt(), 0.42f to 0xFF16304F.toInt(), PAGE_GOLD_TOP to 0xFF1A3757.toInt(),
    0.78f to 0xFF6E5F42.toInt(), 0.90f to 0xFFC9A961.toInt(), 1f to 0xFFE7C987.toInt()
) else listOf(
    0f to 0xFFFFFFFF.toInt(), 0.42f to 0xFFFFFFFF.toInt(), PAGE_GOLD_TOP to 0xFFFCF8ED.toInt(),
    0.78f to 0xFFF7EDCF.toInt(), 0.90f to 0xFFF0DEAB.toInt(), 1f to 0xFFE7C987.toInt()
)

/** تدرّج الصفحة كفرشاة Compose. / The page gradient as a Compose brush. */
fun maatPageBrush(isDark: Boolean): androidx.compose.ui.graphics.Brush {
    val stops = maatPageStops(isDark).map { it.first to Color(it.second) }
    return androidx.compose.ui.graphics.Brush.verticalGradient(colorStops = stops.toTypedArray())
}

/**
 * الكثافة اللي كومبوز بيرسم بيها: الـdp زي ما هو، وحجم النص هو حجم الهاتف × المقياس المختار،
 * محسوب مرة واحدة. الشاشة بتحط مقياس التطبيق على سياقها (ThemeManager.wrap)، فلو كومبوز ضربه
 * تاني الحجم كان بيطلع مربّع المقياس: ١٥٠٪ بتترسم ٢٢٥٪، والتخطيط بيتكسر على أكبر درجة.
 *
 * The density Compose draws with: dp stays where it is, and the text size is the phone's own size
 * times the chosen scale, worked out once. The screen already puts the app's scale on its context
 * (ThemeManager.wrap), so multiplying by it again in Compose squared the scale: 150% was drawn at
 * 225%, and the layout broke at the top step.
 */
fun maatDensity(base: Density, context: Context): Density =
    Density(base.density, ThemeManager.textScaleFor(context))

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
    // The reading size the person picked in settings, continuously: sp grows, dp stays where it is.
    val context = LocalContext.current
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalMaatColors provides colors,
        LocalDensity provides maatDensity(density, context)
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
