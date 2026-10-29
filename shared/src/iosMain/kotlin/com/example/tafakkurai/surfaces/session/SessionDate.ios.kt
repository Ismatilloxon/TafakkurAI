package com.example.tafakkurai.surfaces.session

import platform.Foundation.NSDate
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSDateComponents
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeZoneWithName
import platform.Foundation.localTimeZone
import platform.Foundation.timeIntervalSince1970

actual fun surfaceSessionLocalDate(epochMs: Long, timezone: String): String = NSDateFormatter().run {
    locale = NSLocale("en_US_POSIX")
    timeZone = NSTimeZone.timeZoneWithName(timezone) ?: NSTimeZone.timeZoneWithName("UTC")!!
    dateFormat = "yyyy-MM-dd"
    stringFromDate(NSDate.dateWithTimeIntervalSince1970(epochMs / 1_000.0))
}

actual fun surfaceSessionDayTime(dayOffset: Int, minutes: Int): Long {
    require(minutes in 0..1439)
    val calendar = NSCalendar(NSCalendarIdentifierGregorian)
    calendar.timeZone = NSTimeZone.localTimeZone
    val day = calendar.dateByAddingComponents(NSDateComponents().apply { this.day = dayOffset.toLong() }, NSDate(), 0u)!!
    val parts = calendar.components(NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay, day)
    parts.hour = (minutes / 60).toLong()
    parts.minute = (minutes % 60).toLong()
    parts.second = 0
    return (calendar.dateFromComponents(parts)!!.timeIntervalSince1970 * 1_000).toLong()
}
