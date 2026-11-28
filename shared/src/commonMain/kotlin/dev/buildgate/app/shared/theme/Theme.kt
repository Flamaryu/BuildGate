package dev.buildgate.app.shared.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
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

private val LightColorScheme = lightColorScheme(
    primary = PrimaryViolet,
    onPrimary = OnPrimaryWhite,
    primaryContainer = PrimaryContainerSoft,
    onPrimaryContainer = OnPrimaryContainerDark,
    secondary = SecondaryCoral,
    onSecondary = OnSecondaryWhite,
    secondaryContainer = SecondaryContainerSoft,
    onSecondaryContainer = OnSecondaryContainerDark,
    tertiary = VerificationMint,
    onTertiary = OnPrimaryWhite,
    tertiaryContainer = VerificationContainer,
    onTertiaryContainer = OnVerificationDark,
    background = LightBackground,
    onBackground = OnLightTextPrimary,
    surface = LightSurface,
    onSurface = OnLightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = OnLightTextSecondary
)

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryViolet,
    onPrimary = OnPrimaryWhite,
    primaryContainer = OnPrimaryContainerDark,
    onPrimaryContainer = PrimaryContainerSoft,
    secondary = SecondaryCoral,
    onSecondary = OnSecondaryWhite,
    secondaryContainer = OnSecondaryContainerDark,
    onSecondaryContainer = SecondaryContainerSoft,
    tertiary = VerificationMint,
    onTertiary = OnVerificationDark,
    tertiaryContainer = OnVerificationDark,
    onTertiaryContainer = VerificationContainer,
    background = DarkBackground,
    onBackground = OnDarkTextPrimary,
    surface = DarkSurface,
    onSurface = OnDarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = OnDarkTextSecondary
)

private val OledBlackColorScheme = darkColorScheme(
    primary = PrimaryViolet,
    onPrimary = OnPrimaryWhite,
    primaryContainer = Color(0xFF1A1640),
    onPrimaryContainer = PrimaryContainerSoft,
    secondary = SecondaryCoral,
    onSecondary = OnSecondaryWhite,
    secondaryContainer = Color(0xFF331019),
    onSecondaryContainer = SecondaryContainerSoft,
    tertiary = VerificationMint,
    onTertiary = OnVerificationDark,
    tertiaryContainer = Color(0xFF06291F),
    onTertiaryContainer = VerificationContainer,
    background = Color(0xFF000000),
    onBackground = OnDarkTextPrimary,
    surface = Color(0xFF09090D),
    onSurface = OnDarkTextPrimary,
    surfaceVariant = Color(0xFF15151E),
    onSurfaceVariant = OnDarkTextSecondary,
    outline = Color(0xFF272736)
)

@Composable
fun BuildGateTheme(
    themeMode: BuildGateThemeMode = BuildGateThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        BuildGateThemeMode.SYSTEM -> if (isSystemInDarkTheme()) DarkColorScheme else LightColorScheme
        BuildGateThemeMode.LIGHT -> LightColorScheme
        BuildGateThemeMode.DARK -> DarkColorScheme
        BuildGateThemeMode.OLED -> OledBlackColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = BuildGateTypography,
        content = content
    )
}
