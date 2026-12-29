package dev.buildgate.app.shared.theme

internal expect fun loadPersistedThemeModeName(): String?
internal expect fun savePersistedThemeModeName(modeName: String)

/** Small look-and-feel choices kept on this device only. */
internal expect fun loadUiPreference(key: String): String?
internal expect fun saveUiPreference(key: String, value: String)
