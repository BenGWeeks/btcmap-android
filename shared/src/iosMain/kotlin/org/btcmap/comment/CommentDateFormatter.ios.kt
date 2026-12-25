package org.btcmap.comment

import platform.Foundation.*

actual fun commentDateFormatter(timeZone: String, language: String): CommentDateFormatter {
    val formatter = NSDateFormatter().apply {
        locale = NSLocale(localeIdentifier = language)
        this.timeZone = NSTimeZone.timeZoneWithName(timeZone) ?: NSTimeZone.localTimeZone
        dateStyle = NSDateFormatterMediumStyle
    }
    return CommentDateFormatter {
        formatter.stringFromDate(NSDate.dateWithTimeIntervalSince1970(it.toEpochMilliseconds() / 1000.0))
    }
}
