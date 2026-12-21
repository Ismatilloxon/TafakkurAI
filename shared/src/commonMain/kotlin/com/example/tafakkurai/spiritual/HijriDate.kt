package com.example.tafakkurai.spiritual

import com.example.tafakkurai.i18n.Strings

/**
 * A date on the tabular Islamic calendar.
 *
 * [month] is 1..12 and indexes the `hijri.month.N` catalog keys; it is not a name, because
 * the name differs by language and belongs in the string tables like every other label.
 */
data class HijriDate(val year: Int, val month: Int, val day: Int)

/**
 * The arithmetic ("tabular", civil-epoch) Islamic calendar, with a user offset in days.
 *
 * This is deliberately **not** Umm al-Qura and must not be labelled as such. Umm al-Qura is a
 * published table of observed month lengths; reproducing it from memory would be inventing
 * religious data. The tabular calendar is a published, verifiable rule — a 30-year cycle with
 * leap years 2, 5, 7, 10, 13, 16, 18, 21, 24, 26 and 29 — so it can be computed honestly and
 * tested. It can land a day either side of Umm al-Qura and of local sighting, which is exactly
 * why [adjustmentDays] exists and why the reading is presented as the calendar's, not as fact.
 *
 * Pure integer maths on a day number, matching the rest of [daysFromCivil] and friends: no
 * clock, no timezone database, no platform calendar. `Calendar(identifier:)` on iOS and
 * `IslamicChronology` on Android implement different conventions, so computing this per
 * platform would show the same user two different dates on their two devices.
 *
 * @param daysSinceEpoch local civil day number, as [daysFromCivil] returns.
 * @param adjustmentDays the user's correction, clamped to ±2 days.
 */
fun hijriFromDayNumber(daysSinceEpoch: Long, adjustmentDays: Int = 0): HijriDate {
    val jdn = daysSinceEpoch + adjustmentDays.coerceIn(-2, 2) + 2440588L
    var l = jdn - 1948440L + 10632L
    val n = (l - 1) / 10631
    l = l - 10631 * n + 354
    val j = ((10985 - l) / 5316) * ((50 * l) / 17719) + (l / 5670) * ((43 * l) / 15238)
    l = l - ((30 - j) / 15) * ((17719 * j) / 50) - (j / 16) * ((15238 * j) / 43) + 29
    val month = (24 * l) / 709
    val day = l - (709 * month) / 24
    return HijriDate((30 * n + j - 30).toInt(), month.toInt(), day.toInt())
}

/** The Hijri date for a "yyyy-MM-dd" key, or null when the key does not parse. */
fun hijriFromDateKey(key: String, adjustmentDays: Int = 0): HijriDate? =
    dayNumberOf(key)?.let { hijriFromDayNumber(it, adjustmentDays) }

/**
 * "11 Rajab 1448" in the reader's language.
 *
 * Day, month and year go through a positional format key because the order is not universal
 * and the month is a word in every one of the four catalogs.
 */
fun Strings.formatHijri(date: HijriDate): String =
    format("hijri.date", date.day, this["hijri.month.${date.month}"], date.year)
