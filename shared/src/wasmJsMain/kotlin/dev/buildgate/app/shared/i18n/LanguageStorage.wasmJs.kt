@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package dev.buildgate.app.shared.i18n

@JsFun("() => { try { return window.localStorage.getItem('buildgate_lang_code') || ''; } catch (e) { return ''; } }")
private external fun wasmLoadLanguageCode(): String

@JsFun("(code) => { try { window.localStorage.setItem('buildgate_lang_code', code); } catch (e) {} }")
private external fun wasmSaveLanguageCode(code: String)

@JsFun("() => { try { return (window.__bgOrigLang || navigator.language || 'en').split('-')[0].toLowerCase(); } catch (e) { return 'en'; } }")
private external fun wasmSystemLanguageCode(): String

@JsFun(
    """(code) => {
        try {
            if (!window.__bgOrigLang) {
                window.__bgOrigLang = navigator.language || 'en';
                window.__bgOrigLangs = Array.isArray(navigator.languages) ? Array.from(navigator.languages) : [window.__bgOrigLang];
            }
            const effective = (code === 'system' || !code) ? window.__bgOrigLang : code;
            const effectiveList = (code === 'system' || !code) ? window.__bgOrigLangs : [code, 'en'];
            document.documentElement.lang = effective;
            Object.defineProperty(navigator, 'language', { get: () => effective, configurable: true });
            Object.defineProperty(navigator, 'languages', { get: () => effectiveList, configurable: true });
        } catch (e) {}
    }"""
)
private external fun wasmApplyLanguage(code: String)

internal actual fun loadPersistedLanguageCode(): String? =
    wasmLoadLanguageCode().takeIf { it.isNotBlank() }

internal actual fun savePersistedLanguageCode(code: String) {
    wasmSaveLanguageCode(code)
}

internal actual fun getSystemLanguageCode(): String =
    wasmSystemLanguageCode().ifBlank { "en" }

internal actual fun applyPlatformLanguage(language: BuildGateLanguage) {
    wasmApplyLanguage(language.code)
}
