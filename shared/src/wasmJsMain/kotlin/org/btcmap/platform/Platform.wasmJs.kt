package org.btcmap.platform

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.isoDayNumber
import kotlin.js.ExperimentalWasmJsInterop

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.Default

actual val runsOnSingleThread: Boolean = true

/** The single-threaded browser host keeps a plain override; null follows the browser. */
actual var languageOverride: String? = null

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    """() => {
        const languages = navigator.languages;
        if (languages && languages.length) {
            for (const language of languages) {
                if (language) return language;
            }
        }
        return navigator.language || "en";
    }"""
)
private external fun browserLocale(): String

actual fun currentLocale(): String = languageOverride ?: browserLocale()

actual fun currentLanguage(): String = currentLocale().substringBefore('-')

/**
 * Simple thousands grouping. The browser's `Intl.NumberFormat` is the proper
 * source; wiring it needs JS interop, so the web target starts with a neutral
 * fallback.
 */
actual fun formatInteger(value: Long): String {
    val digits = value.toString()
    val negative = digits.startsWith('-')
    val body = if (negative) digits.substring(1) else digits
    val grouped = body.reversed().chunked(3).joinToString(",").reversed()
    return if (negative) "-$grouped" else grouped
}

/**
 * The English weekday name. A localized name needs the browser's
 * `Intl.DateTimeFormat`; this is the neutral fallback until then.
 */
actual fun weekdayName(isoDayNumber: Int, language: String): String =
    DayOfWeek(isoDayNumber).name.lowercase().replaceFirstChar { it.titlecase() }
