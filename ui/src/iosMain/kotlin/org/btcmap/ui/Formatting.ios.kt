package org.btcmap.ui

import org.btcmap.platform.currentLocale
import platform.Foundation.*

internal fun formatNumber(value: Double, digits: Int): String = NSNumberFormatter().run {
    locale = NSLocale(localeIdentifier = currentLocale())
    numberStyle = NSNumberFormatterDecimalStyle
    maximumFractionDigits = digits.toULong()
    stringFromNumber(NSNumber(double = value)) ?: value.toString()
}

private fun formatInstant(ms: Long, zone: String, language: String, date: Boolean, time: Boolean) =
    NSDateFormatter().run {
        locale = NSLocale(localeIdentifier = language)
        timeZone = NSTimeZone.timeZoneWithName(zone) ?: NSTimeZone.localTimeZone
        dateStyle = if (date) NSDateFormatterMediumStyle else NSDateFormatterNoStyle
        timeStyle = if (time) NSDateFormatterShortStyle else NSDateFormatterNoStyle
        stringFromDate(NSDate.dateWithTimeIntervalSince1970(ms / 1000.0))
    }

internal actual fun localizedDate(epochMillis: Long, timeZoneId: String, locale: String) =
    formatInstant(epochMillis, timeZoneId, locale, date = true, time = false)

internal actual fun localizedTime(epochMillis: Long, timeZoneId: String, locale: String) =
    formatInstant(epochMillis, timeZoneId, locale, date = false, time = true)

internal actual fun localizedDateTime(epochMillis: Long, timeZoneId: String, locale: String) =
    formatInstant(epochMillis, timeZoneId, locale, date = true, time = true)
