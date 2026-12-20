package dev.buildgate.app.shared.i18n

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class BuildGateLanguage(
    val code: String,
    val nativeLabel: String,
    val flag: String
) {
    SYSTEM("system", "System Default", "🌐"),
    EN("en", "English", "🇺🇸"),
    ES("es", "Español", "🇪🇸"),
    PT("pt", "Português", "🇧🇷"),
    FR("fr", "Français", "🇫🇷"),
    DE("de", "Deutsch", "🇩🇪"),
    HI("hi", "हिन्दी", "🇮🇳"),
    ID("id", "Bahasa Indonesia", "🇮🇩"),
    JA("ja", "日本語", "🇯🇵"),
    KO("ko", "한국어", "🇰🇷");

    companion object {
        fun fromCode(code: String?): BuildGateLanguage =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: SYSTEM
    }
}

internal expect fun loadPersistedLanguageCode(): String?
internal expect fun savePersistedLanguageCode(code: String)
internal expect fun getSystemLanguageCode(): String
internal expect fun applyPlatformLanguage(language: BuildGateLanguage)

object BuildGateLanguagePreferences {
    private val _selectedLanguage = MutableStateFlow(
        BuildGateLanguage.fromCode(loadPersistedLanguageCode())
    )
    val selectedLanguage: StateFlow<BuildGateLanguage> = _selectedLanguage.asStateFlow()

    init {
        applyPlatformLanguage(_selectedLanguage.value)
    }

    fun reloadFromStorage() {
        val loaded = BuildGateLanguage.fromCode(loadPersistedLanguageCode())
        _selectedLanguage.value = loaded
        applyPlatformLanguage(loaded)
    }

    fun setLanguage(language: BuildGateLanguage) {
        _selectedLanguage.value = language
        savePersistedLanguageCode(language.code)
        applyPlatformLanguage(language)
    }

    /**
     * Effective ISO-639-1 language tag (e.g. "en", "es", "ja") used both for UI
     * and as the target language for on-demand QA Hub translations.
     */
    fun effectiveLanguageCode(): String {
        val chosen = _selectedLanguage.value
        if (chosen != BuildGateLanguage.SYSTEM) return chosen.code
        return getSystemLanguageCode().lowercase().substringBefore('-').substringBefore('_').ifBlank { "en" }
    }
}
