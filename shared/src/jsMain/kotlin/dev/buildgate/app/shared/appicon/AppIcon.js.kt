package dev.buildgate.app.shared.appicon

import kotlinx.browser.document

private external fun encodeURIComponent(value: String): String

internal actual fun applyBrowserIcon(icon: AppIcon) {
    document.querySelector("link[rel='icon']")
        ?.setAttribute("href", "data:image/svg+xml," + encodeURIComponent(icon.toSvg()))
}

internal actual val hasLauncherIcon: Boolean = false
