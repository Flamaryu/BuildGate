package dev.buildgate.app.shared.platform

actual fun prefersReducedMotion(): Boolean =
    js("window.matchMedia('(prefers-reduced-motion: reduce)').matches") as Boolean
