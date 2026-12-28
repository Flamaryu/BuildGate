package dev.buildgate.app.shared.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import dev.buildgate.app.shared.designsystem.BgRadius
import dev.buildgate.app.shared.designsystem.DarkBgExtendedColors
import dev.buildgate.app.shared.designsystem.LightBgExtendedColors
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.designsystem.OledBgExtendedColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class BuildGateThemeMode(val label: String, val icon: String) {
    SYSTEM("System", "📱"),
    LIGHT("Light", "☀️"),
    DARK("Dark", "🌙"),
    OLED("OLED", "🖤");

    fun next(): BuildGateThemeMode = when (this) {
        SYSTEM -> LIGHT
        LIGHT -> DARK
        DARK -> OLED
        OLED -> SYSTEM
    }
}

object BuildGateThemePreferences {
    private val _themeMode = MutableStateFlow(parseMode(loadPersistedThemeModeName()))
    val themeMode: StateFlow<BuildGateThemeMode> = _themeMode.asStateFlow()

    private fun parseMode(raw: String?): BuildGateThemeMode =
        BuildGateThemeMode.entries.find { it.name == raw } ?: BuildGateThemeMode.SYSTEM

    fun reloadFromStorage() {
        _themeMode.value = parseMode(loadPersistedThemeModeName())
    }

    fun setThemeMode(mode: BuildGateThemeMode) {
        _themeMode.value = mode
        savePersistedThemeModeName(mode.name)
    }

    fun cycleThemeMode() {
        setThemeMode(_themeMode.value.next())
    }
}

internal val LightColorScheme: ColorScheme = lightColorScheme(
    primary = Palette.Ink,
    onPrimary = Palette.White,
    primaryContainer = Palette.Sunken,
    onPrimaryContainer = Palette.Ink,
    inversePrimary = Palette.NightText,
    secondary = Palette.InkSoft,
    onSecondary = Palette.White,
    secondaryContainer = Palette.ConfirmedPale,
    onSecondaryContainer = Palette.Ink,
    tertiary = Palette.RetestedText,
    onTertiary = Palette.White,
    tertiaryContainer = Palette.RetestedPale,
    onTertiaryContainer = Palette.RetestedText,
    background = Palette.Page,
    onBackground = Palette.Ink,
    surface = Palette.White,
    onSurface = Palette.Ink,
    surfaceVariant = Palette.Sunken,
    onSurfaceVariant = Palette.InkSoft,
    surfaceTint = Palette.White,
    inverseSurface = Palette.Ink,
    inverseOnSurface = Palette.Page,
    error = Palette.FoundText,
    onError = Palette.White,
    errorContainer = Palette.FoundPale,
    onErrorContainer = Palette.FoundInk,
    outline = Palette.LineStrong,
    outlineVariant = Palette.Line,
    scrim = Palette.Black,
    surfaceBright = Palette.White,
    surfaceDim = Palette.Sunken,
    surfaceContainerLowest = Palette.White,
    surfaceContainerLow = Palette.White,
    surfaceContainer = Palette.White,
    surfaceContainerHigh = Palette.White,
    surfaceContainerHighest = Palette.Sunken
)

internal val DarkColorScheme: ColorScheme = darkColorScheme(
    primary = Palette.NightText,
    onPrimary = Palette.Ink,
    primaryContainer = Palette.NightSunken,
    onPrimaryContainer = Palette.NightText,
    inversePrimary = Palette.Ink,
    secondary = Palette.NightTextSoft,
    onSecondary = Palette.Ink,
    secondaryContainer = Palette.ConfirmedDeep,
    onSecondaryContainer = Palette.ConfirmedPale,
    tertiary = Palette.Retested,
    onTertiary = Palette.Ink,
    tertiaryContainer = Palette.RetestedDeep,
    onTertiaryContainer = Palette.RetestedPale,
    background = Palette.NightPage,
    onBackground = Palette.NightText,
    surface = Palette.NightSurface,
    onSurface = Palette.NightText,
    surfaceVariant = Palette.NightSunken,
    onSurfaceVariant = Palette.NightTextSoft,
    surfaceTint = Palette.NightSurface,
    inverseSurface = Palette.NightText,
    inverseOnSurface = Palette.NightPage,
    error = Palette.Found,
    onError = Palette.Ink,
    errorContainer = Palette.FoundDeep,
    onErrorContainer = Palette.FoundPale,
    outline = Palette.NightLineStrong,
    outlineVariant = Palette.NightLine,
    scrim = Palette.Black,
    surfaceBright = Palette.NightSunken,
    surfaceDim = Palette.NightPage,
    surfaceContainerLowest = Palette.NightPage,
    surfaceContainerLow = Palette.NightSurface,
    surfaceContainer = Palette.NightSurface,
    surfaceContainerHigh = Palette.NightSurface,
    surfaceContainerHighest = Palette.NightSunken
)

internal val OledColorScheme: ColorScheme = DarkColorScheme.copy(
    background = Palette.Black,
    surface = Palette.OledSurface,
    surfaceVariant = Palette.OledSunken,
    surfaceTint = Palette.OledSurface,
    inverseOnSurface = Palette.Black,
    surfaceBright = Palette.OledSunken,
    surfaceDim = Palette.Black,
    surfaceContainerLowest = Palette.Black,
    surfaceContainerLow = Palette.OledSurface,
    surfaceContainer = Palette.OledSurface,
    surfaceContainerHigh = Palette.OledSurface,
    surfaceContainerHighest = Palette.OledSunken
)

private val BuildGateShapes = Shapes(
    extraSmall = BgRadius.smallShape,
    small = BgRadius.controlShape,
    medium = BgRadius.controlShape,
    large = BgRadius.panelShape,
    extraLarge = BgRadius.panelShape
)

@Composable
fun BuildGateTheme(
    themeMode: BuildGateThemeMode = BuildGateThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        BuildGateThemeMode.SYSTEM -> isSystemInDarkTheme()
        BuildGateThemeMode.LIGHT -> false
        BuildGateThemeMode.DARK, BuildGateThemeMode.OLED -> true
    }
    val (colorScheme, extendedColors) = when {
        themeMode == BuildGateThemeMode.OLED -> OledColorScheme to OledBgExtendedColors
        isDark -> DarkColorScheme to DarkBgExtendedColors
        else -> LightColorScheme to LightBgExtendedColors
    }

    CompositionLocalProvider(LocalBgColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildGateTypography(),
            shapes = BuildGateShapes,
            content = content
        )
    }
}
