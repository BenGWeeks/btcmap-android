package org.btcmap.platform

import kotlin.concurrent.Volatile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import platform.Foundation.*

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.Default
actual val runsOnSingleThread: Boolean = false

@Volatile
actual var languageOverride: String? = null

actual fun currentLocale(): String =
    languageOverride ?: NSLocale.preferredLanguages.firstOrNull() as? String ?: "en"

actual fun currentLanguage(): String = currentLocale().substringBefore('-')

actual fun formatInteger(value: Long): String = NSNumberFormatter().run {
    locale = NSLocale(localeIdentifier = currentLocale())
    numberStyle = NSNumberFormatterDecimalStyle
    stringFromNumber(NSNumber(longLong = value)) ?: value.toString()
}

actual fun weekdayName(isoDayNumber: Int, language: String): String =
    NSDateFormatter().run {
        locale = NSLocale(localeIdentifier = language)
        // Apple's weekday symbols start on Sunday.
        weekdaySymbols[isoDayNumber % 7] as String
    }

actual class PlatformLock actual constructor() {
    private val mutex = NSRecursiveLock()
    private var depth = 0

    actual fun lock() {
        mutex.lock()
        depth++
    }

    actual fun unlock() {
        depth--
        mutex.unlock()
    }

    actual fun isHeldByCurrentThread(): Boolean {
        // Only the owner can re-enter a held recursive lock.
        if (!mutex.tryLock()) return false
        return try { depth > 0 } finally { mutex.unlock() }
    }
}
