package dev.buildgate.app.shared.i18n

import android.content.Context
import dev.buildgate.app.shared.platform.getAndroidAppContext
import java.util.Locale

private const val PREFS_NAME = "buildgate_ui_prefs"
private const val KEY_LANGUAGE_CODE = "app_language_code"
private val originalSystemLocale: Locale = Locale.getDefault()

internal actual fun loadPersistedLanguageCode(): String? = runCatching {
    val ctx = getAndroidAppContext() ?: return null
    ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_LANGUAGE_CODE, null)
}.getOrNull()

internal actual fun savePersistedLanguageCode(code: String) {
    runCatching {
        val ctx = getAndroidAppContext() ?: return
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE_CODE, code)
            .apply()
    }
}

internal actual fun getSystemLanguageCode(): String =
    originalSystemLocale.language.ifBlank { "en" }

internal actual fun applyPlatformLanguage(language: BuildGateLanguage) {
    runCatching {
        val targetLocale = if (language == BuildGateLanguage.SYSTEM) {
            originalSystemLocale
        } else {
            Locale.forLanguageTag(language.code)
        }
        Locale.setDefault(targetLocale)
    }
}
