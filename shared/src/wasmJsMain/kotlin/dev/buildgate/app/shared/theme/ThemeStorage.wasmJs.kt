@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package dev.buildgate.app.shared.theme

@JsFun("() => { try { return window.localStorage.getItem('buildgate_theme_mode') || ''; } catch (e) { return ''; } }")
private external fun wasmLoadThemeMode(): String

@JsFun("(mode) => { try { window.localStorage.setItem('buildgate_theme_mode', mode); } catch (e) {} }")
private external fun wasmSaveThemeMode(mode: String)

internal actual fun loadPersistedThemeModeName(): String? =
    wasmLoadThemeMode().takeIf { it.isNotBlank() }

internal actual fun savePersistedThemeModeName(modeName: String) {
    wasmSaveThemeMode(modeName)
}

@JsFun("(key) => { try { return window.localStorage.getItem('buildgate_' + key); } catch (e) { return null; } }")
private external fun wasmLoadUiPreference(key: String): String?

@JsFun("(key, value) => { try { window.localStorage.setItem('buildgate_' + key, value); } catch (e) {} }")
private external fun wasmSaveUiPreference(key: String, value: String)

internal actual fun loadUiPreference(key: String): String? = wasmLoadUiPreference(key)

internal actual fun saveUiPreference(key: String, value: String) = wasmSaveUiPreference(key, value)
