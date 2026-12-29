@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package dev.buildgate.app.shared.appicon

@JsFun("(svg) => { const link = document.querySelector(\"link[rel='icon']\"); if (link) link.href = 'data:image/svg+xml,' + encodeURIComponent(svg); }")
private external fun setBrowserIcon(svg: String)

internal actual fun applyBrowserIcon(icon: AppIcon) = setBrowserIcon(icon.toSvg())

internal actual val hasLauncherIcon: Boolean = false
