package dev.buildgate.app.shared.appicon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import dev.buildgate.app.shared.session.QaSessionPhase
import dev.buildgate.app.shared.theme.Palette
import dev.buildgate.app.shared.theme.loadUiPreference
import dev.buildgate.app.shared.theme.saveUiPreference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The gate in the colors people can choose from.
 * Android needs matching drawables and a launcher entry in the manifest: see `tools/icons` and `LauncherIconSwitcher`.
 */
enum class AppIcon(val label: String, val tile: Color, val arch: Color, val threshold: Color) {
    GATE("Gate", Palette.Ink, Palette.White, Palette.Confirmed),
    SUNNY("Sunny", Palette.Confirmed, Palette.Ink, Palette.White),
    SKY("Sky", Palette.Fixed, Palette.Ink, Palette.White),
    PAPER("Paper", Palette.White, Palette.Ink, Palette.Found),
    MINT("Mint", Palette.Retested, Palette.Ink, Palette.White),
    BLACKOUT("Blackout", Palette.Black, Color(0xFF8A8A92), Color(0xFF8A8A92));

    companion object {
        fun fromName(raw: String?): AppIcon = entries.find { it.name == raw } ?: GATE
    }
}

object AppIconPreferences {
    private const val KEY = "app_icon"

    private val _icon = MutableStateFlow(AppIcon.fromName(loadUiPreference(KEY)))
    val icon: StateFlow<AppIcon> = _icon.asStateFlow()

    fun reloadFromStorage() {
        _icon.value = AppIcon.fromName(loadUiPreference(KEY))
    }

    fun setIcon(icon: AppIcon) {
        _icon.value = icon
        saveUiPreference(KEY, icon.name)
    }
}

/**
 * Changing the home screen icon can close the app on some phones, so it waits until no test session is open.
 * That includes just after a check-in, when the overlay still holds the rest of the queue.
 */
fun canSwitchLauncherIcon(phase: QaSessionPhase): Boolean = phase == QaSessionPhase.IDLE

private fun Color.toHex(): String = "#" + (toArgb() and 0xFFFFFF).toString(16).padStart(6, '0')

/** The same drawing as `BuildGateLogo`, for the browser tab. */
fun AppIcon.toSvg(): String =
    """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 256 256"><rect width="256" height="256" rx="56" fill="${tile.toHex()}"/><path d="M78 182V112A50 50 0 0 1 178 112V182" fill="none" stroke="${arch.toHex()}" stroke-width="28"/><rect x="52" y="182" width="152" height="20" fill="${threshold.toHex()}"/></svg>"""

/** Puts [icon] in the browser tab. Does nothing on Android. */
internal expect fun applyBrowserIcon(icon: AppIcon)

/** Whether choosing an icon changes a home screen icon, which only happens after leaving the app. */
internal expect val hasLauncherIcon: Boolean
