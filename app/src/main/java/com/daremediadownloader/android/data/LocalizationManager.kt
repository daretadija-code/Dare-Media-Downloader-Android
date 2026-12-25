// Dare Media Downloader 4.2 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android.data

import android.content.Context
import com.daremediadownloader.android.model.SupportedFormatOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/**
 * Loads all 10 localization JSON files shared with Windows Dare Media Downloader 4.2.
 * Automatically strips Windows keyboard mnemonic underscores ('_') for clean Android display & TalkBack.
 */
class LocalizationManager(private val context: Context) {

    private val cache = mutableMapOf<String, Map<String, String>>()
    private val englishFallback: Map<String, String> = loadDictionary("en")

    private val _currentLanguage = MutableStateFlow(DEFAULT_LANGUAGE)
    val currentLanguage: StateFlow<String> = _currentLanguage.asStateFlow()

    private val _strings = MutableStateFlow(englishFallback)
    val strings: StateFlow<Map<String, String>> = _strings.asStateFlow()

    fun setLanguage(code: String) {
        val normalized = normalizeLanguageCode(code)
        _currentLanguage.value = normalized
        val loaded = loadDictionary(normalized)
        _strings.value = loaded.ifEmpty { englishFallback }
    }

    fun get(key: String, fallback: String? = null): String {
        val raw = _strings.value[key]?.takeIf { it.isNotBlank() }
            ?: englishFallback[key]?.takeIf { it.isNotBlank() }
            ?: fallback
            ?: key
        return cleanMnemonic(raw)
    }

    private fun loadDictionary(code: String): Map<String, String> {
        cache[code]?.let { return it }
        return try {
            val text = context.assets.open("localization/$code.json")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            val json = JSONObject(text)
            val map = buildMap {
                val keys = json.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, json.optString(k, ""))
                }
            }
            cache[code] = map
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    companion object {
        const val DEFAULT_LANGUAGE = "en"

        fun normalizeLanguageCode(code: String?): String {
            if (code.isNullOrBlank()) return DEFAULT_LANGUAGE
            val c = code.trim()
            if (c.equals("sr", ignoreCase = true) || c.equals("sr-latn", ignoreCase = true)) {
                return "sr-Latn"
            }
            if (c.equals("sr-cyrl", ignoreCase = true)) {
                return "sr-Cyrl"
            }
            return SupportedFormatOptions.supportedLanguages
                .firstOrNull { it.code.equals(c, ignoreCase = true) }
                ?.code ?: "en"
        }

        /** Removes WPF mnemonic underscores such as "_Pusti" -> "Pusti", "P_reuzmi" -> "Preuzmi". */
        fun cleanMnemonic(value: String): String =
            value.replace(Regex("_(?=[\\p{L}\\p{N}])"), "")
    }
}
