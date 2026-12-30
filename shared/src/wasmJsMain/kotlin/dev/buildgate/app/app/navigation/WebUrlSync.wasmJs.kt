@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package dev.buildgate.app.app.navigation

@JsFun("() => window.location.hash || ''")
private external fun wasmGetLocationHash(): String

@JsFun("() => window.location.search || ''")
private external fun wasmGetLocationSearch(): String

actual fun getInitialBrowserRouteHash(): String? =
    wasmGetLocationHash().takeIf { it.isNotBlank() }

internal actual fun browserQuery(): String = wasmGetLocationSearch()
