package dev.buildgate.app.shared.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import dev.buildgate.app.shared.designsystem.BgExtendedColors
import dev.buildgate.app.shared.designsystem.DarkBgExtendedColors
import dev.buildgate.app.shared.designsystem.LightBgExtendedColors
import dev.buildgate.app.shared.designsystem.OledBgExtendedColors

/** The colors a theme may change. Colors with a meaning (stages, due today, done, problems) are not here on purpose. */
@Immutable
class ThemeTones(
    val page: Color,
    val card: Color,
    val sunken: Color,
    val line: Color,
    val softText: Color,
    val text: Color,
    val action: Color,
    val onAction: Color,
    val band: Color
)

/** Adding a theme: give it light and dark tones here. `ThemeContrastTest` checks that it can be read. */
enum class BuildGateColorTheme(val label: String, val light: ThemeTones?, val dark: ThemeTones?) {
    /** The original look, defined by `LightColorScheme` and its dark versions. */
    INK("Ink", light = null, dark = null),
    TIDE(
        "Tide",
        light = ThemeTones(
            page = Color(0xFFE1F4FB), card = Color(0xFFFFFFFF), sunken = Color(0xFFC7E5F2), line = Color(0xFFBCD8E4),
            softText = Color(0xFF2F5665), text = Color(0xFF011C26),
            action = Color(0xFF025066), onAction = Color(0xFFFFFFFF),
            band = Color(0xFF025066)
        ),
        dark = ThemeTones(
            page = Color(0xFF00141D), card = Color(0xFF01222D), sunken = Color(0xFF013646), line = Color(0xFF174353),
            softText = Color(0xFFA4C0CC), text = Color(0xFFEBF5FA),
            action = Color(0xFF9EE3FF), onAction = Color(0xFF011C26),
            band = Color(0xFF04556D)
        )
    ),
    MOSS(
        "Moss",
        light = ThemeTones(
            page = Color(0xFFE7F4E9), card = Color(0xFFFFFFFF), sunken = Color(0xFFD1E6D5), line = Color(0xFFC5D9C8),
            softText = Color(0xFF3E5743), text = Color(0xFF091D0E),
            action = Color(0xFF035725), onAction = Color(0xFFFFFFFF),
            band = Color(0xFF035725)
        ),
        dark = ThemeTones(
            page = Color(0xFF06160A), card = Color(0xFF0F2314), sunken = Color(0xFF1B3822), line = Color(0xFF29452F),
            softText = Color(0xFFADC1B0), text = Color(0xFFEFF6F0),
            action = Color(0xFFB4E6BD), onAction = Color(0xFF091D0E),
            band = Color(0xFF0F5D2B)
        )
    ),
    BERRY(
        "Berry",
        light = ThemeTones(
            page = Color(0xFFFDEAF2), card = Color(0xFFFFFFFF), sunken = Color(0xFFF4D6E3), line = Color(0xFFE6CAD6),
            softText = Color(0xFF664454), text = Color(0xFF280E1B),
            action = Color(0xFF782051), onAction = Color(0xFFFFFFFF),
            band = Color(0xFF782051)
        ),
        dark = ThemeTones(
            page = Color(0xFF1E0A14), card = Color(0xFF2E1421), sunken = Color(0xFF472235), line = Color(0xFF543041),
            softText = Color(0xFFCEB1BE), text = Color(0xFFFBF0F5),
            action = Color(0xFFFFC4DE), onAction = Color(0xFF280E1B),
            band = Color(0xFF7C2957)
        )
    ),
    EMBER(
        "Ember",
        light = ThemeTones(
            page = Color(0xFFFDECE5), card = Color(0xFFFFFFFF), sunken = Color(0xFFF4D9CD), line = Color(0xFFE6CDC2),
            softText = Color(0xFF66483A), text = Color(0xFF281107),
            action = Color(0xFF772E02), onAction = Color(0xFFFFFFFF),
            band = Color(0xFF772E02)
        ),
        dark = ThemeTones(
            page = Color(0xFF1E0C05), card = Color(0xFF2F170C), sunken = Color(0xFF472718), line = Color(0xFF543426),
            softText = Color(0xFFCEB4A9), text = Color(0xFFFBF1ED),
            action = Color(0xFFFECAB4), onAction = Color(0xFF281107),
            band = Color(0xFF7D3409)
        )
    ),
    GRAPHITE(
        "Graphite",
        light = ThemeTones(
            page = Color(0xFFF0F0F1), card = Color(0xFFFFFFFF), sunken = Color(0xFFDFDFE1), line = Color(0xFFD2D2D4),
            softText = Color(0xFF4F5051), text = Color(0xFF18181A),
            action = Color(0xFF46484C), onAction = Color(0xFFFFFFFF),
            band = Color(0xFF46484C)
        ),
        dark = ThemeTones(
            page = Color(0xFF111213), card = Color(0xFF1D1E1F), sunken = Color(0xFF303032), line = Color(0xFF3C3D3F),
            softText = Color(0xFFBABABC), text = Color(0xFFF3F3F4),
            action = Color(0xFFD6D7DB), onAction = Color(0xFF18181A),
            band = Color(0xFF4B4D51)
        )
    );

    companion object {
        fun fromName(raw: String?): BuildGateColorTheme = entries.find { it.name == raw } ?: INK
    }
}

/** How bright the screen is drawn, once "System" has been resolved. */
enum class ThemeBrightness { LIGHT, DARK, OLED }

@Composable
fun BuildGateThemeMode.brightness(): ThemeBrightness = when (this) {
    BuildGateThemeMode.SYSTEM -> if (isSystemInDarkTheme()) ThemeBrightness.DARK else ThemeBrightness.LIGHT
    BuildGateThemeMode.LIGHT -> ThemeBrightness.LIGHT
    BuildGateThemeMode.DARK -> ThemeBrightness.DARK
    BuildGateThemeMode.OLED -> ThemeBrightness.OLED
}

@Immutable
class ThemeColors(val scheme: ColorScheme, val extended: BgExtendedColors)

fun themeColors(theme: BuildGateColorTheme, brightness: ThemeBrightness): ThemeColors {
    val ink = when (brightness) {
        ThemeBrightness.LIGHT -> ThemeColors(LightColorScheme, LightBgExtendedColors)
        ThemeBrightness.DARK -> ThemeColors(DarkColorScheme, DarkBgExtendedColors)
        ThemeBrightness.OLED -> ThemeColors(OledColorScheme, OledBgExtendedColors)
    }
    val light = theme.light ?: return ink
    val dark = theme.dark ?: return ink
    val tones = if (brightness == ThemeBrightness.LIGHT) light else dark
    val opposite = if (brightness == ThemeBrightness.LIGHT) dark else light
    val isOled = brightness == ThemeBrightness.OLED
    val page = if (isOled) Palette.Black else tones.page
    val card = if (isOled) tones.page else tones.card
    val onBand = contentColorOn(tones.band)

    return ThemeColors(
        scheme = ink.scheme.copy(
            primary = tones.action,
            onPrimary = tones.onAction,
            primaryContainer = tones.sunken,
            onPrimaryContainer = tones.text,
            inversePrimary = opposite.action,
            secondary = tones.softText,
            onSecondary = tones.onAction,
            background = page,
            onBackground = tones.text,
            surface = card,
            onSurface = tones.text,
            surfaceVariant = tones.sunken,
            onSurfaceVariant = tones.softText,
            surfaceTint = card,
            inverseSurface = tones.text,
            inverseOnSurface = page,
            outline = tones.softText,
            outlineVariant = tones.line,
            surfaceBright = if (brightness == ThemeBrightness.LIGHT) card else tones.sunken,
            surfaceDim = if (brightness == ThemeBrightness.LIGHT) tones.sunken else page,
            surfaceContainerLowest = if (brightness == ThemeBrightness.LIGHT) card else page,
            surfaceContainerLow = card,
            surfaceContainer = card,
            surfaceContainerHigh = card,
            surfaceContainerHighest = tones.sunken
        ),
        extended = ink.extended.copy(
            line = tones.line,
            brandBand = tones.band,
            onBrandBand = onBand,
            onBrandBandSoft = onBand
        )
    )
}

private const val READABLE_CONTRAST = 4.5f

/** Ink where it can be read on [fill], white where it can't. */
fun contentColorOn(fill: Color): Color {
    val inkContrast = (fill.luminance() + 0.05f) / (Palette.Ink.luminance() + 0.05f)
    return if (inkContrast >= READABLE_CONTRAST) Palette.Ink else Palette.White
}
