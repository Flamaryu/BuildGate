@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package dev.buildgate.app.shared.platform

private fun reducedMotionQuery(): Boolean =
    js("window.matchMedia('(prefers-reduced-motion: reduce)').matches")

actual fun prefersReducedMotion(): Boolean = reducedMotionQuery()
