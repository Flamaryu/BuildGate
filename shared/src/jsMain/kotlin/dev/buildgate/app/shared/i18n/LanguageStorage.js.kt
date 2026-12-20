package dev.buildgate.app.shared.i18n

import kotlinx.browser.document
import kotlinx.browser.window

private const val KEY_LANGUAGE_CODE = "buildgate_lang_code"

internal actual fun loadPersistedLanguageCode(): String? = runCatching {
    window.localStorage.getItem(KEY_LANGUAGE_CODE)?.takeIf { it.isNotBlank() }
}.getOrNull()

internal actual fun savePersistedLanguageCode(code: String) {
    runCatching {
        window.localStorage.setItem(KEY_LANGUAGE_CODE, code)
    }
}

internal actual fun getSystemLanguageCode(): String = runCatching {
    window.navigator.language.substringBefore('-').lowercase().ifBlank { "en" }
}.getOrDefault("en")

internal actual fun applyPlatformLanguage(language: BuildGateLanguage) {
    runCatching {
        val code = if (language == BuildGateLanguage.SYSTEM) getSystemLanguageCode() else language.code
        document.documentElement?.setAttribute("lang", code)
    }
}
