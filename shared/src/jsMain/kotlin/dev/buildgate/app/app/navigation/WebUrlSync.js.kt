package dev.buildgate.app.app.navigation

actual fun getInitialBrowserRouteHash(): String? {
    val raw = js("window.location.hash || ''") as String
    return raw.takeIf { it.isNotBlank() }
}

internal actual fun browserQuery(): String = js("window.location.search || ''") as String
