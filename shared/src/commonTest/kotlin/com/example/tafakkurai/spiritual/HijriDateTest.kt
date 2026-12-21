package com.example.tafakkurai.spiritual

import com.example.tafakkurai.i18n.Language
import com.example.tafakkurai.i18n.Strings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The calendar is checked against dates with published readings rather than against itself.
 *
 * A date on a Lock Screen is read as fact, so "it compiles" is not evidence. Each case below is
 * a day whose tabular reading can be looked up independently.
 */
class HijriDateTest {

    private fun on(year: Int, month: Int, day: Int, adjust: Int = 0) =
        hijriFromDayNumber(daysFromCivil(year, month, day), adjust)

    @Test
    fun knownDaysMatchTheirPublishedReading() {
        assertEquals(HijriDate(1448, 7, 11), on(2026, 12, 21), "11 Rajab 1448")
        assertEquals(HijriDate(1445, 9, 1), on(2024, 3, 11), "first of Ramadan 1445")
        assertEquals(HijriDate(1444, 9, 1), on(2023, 3, 23), "first of Ramadan 1444")
        assertEquals(HijriDate(1420, 9, 24), on(2000, 1, 1), "24 Ramadan 1420")
    }

    @Test
    fun theReadingAdvancesOneDayPerCivilDay() {
        val base = daysFromCivil(2026, 12, 21)
        assertEquals(10, hijriFromDayNumber(base - 1).day)
        assertEquals(11, hijriFromDayNumber(base).day)
        assertEquals(12, hijriFromDayNumber(base + 1).day)
    }

    @Test
    fun theAdjustmentShiftsTheReadingAndNothingElse() {
        assertEquals(HijriDate(1448, 7, 12), on(2026, 12, 21, adjust = 1))
        assertEquals(HijriDate(1448, 7, 10), on(2026, 12, 21, adjust = -1))
        // A correction the reader cannot make is a correction that cannot move them into
        // another month by accident: the setting offers ±2 and the function enforces it.
        assertEquals(on(2026, 12, 21, adjust = 2), on(2026, 12, 21, adjust = 9))
        assertEquals(on(2026, 12, 21, adjust = -2), on(2026, 12, 21, adjust = -9))
    }

    @Test
    fun everyDayOfAWholeYearLandsInsideTheCalendar() {
        var previous = hijriFromDayNumber(daysFromCivil(2026, 1, 1))
        for (offset in 1..400) {
            val date = hijriFromDayNumber(daysFromCivil(2026, 1, 1) + offset)
            assertTrue(date.month in 1..12, "month ${date.month} on day $offset")
            assertTrue(date.day in 1..30, "day ${date.day} on day $offset")
            assertTrue(date.year >= previous.year, "year went backwards on day $offset")
            previous = date
        }
    }

    @Test
    fun aDateKeyThatDoesNotParseReportsNothingRatherThanToday() {
        assertNull(hijriFromDateKey(""))
        assertNull(hijriFromDateKey("2026-13-40"))
        assertEquals(HijriDate(1448, 7, 11), hijriFromDateKey("2026-12-21"))
    }

    @Test
    fun everyLanguageNamesEveryMonthAndFormatsTheDate() {
        for (language in Language.entries) {
            val strings = Strings.of(language)
            for (month in 1..12) {
                val name = strings["hijri.month.$month"]
                assertTrue(name.isNotBlank() && name != "hijri.month.$month",
                    "$language has no name for month $month")
            }
            val rendered = strings.formatHijri(HijriDate(1448, 7, 11))
            assertTrue(rendered.contains("11") && rendered.contains("1448"), "$language -> $rendered")
            assertTrue("{0}" !in rendered && "{1}" !in rendered && "{2}" !in rendered,
                "$language left a placeholder unfilled: $rendered")
        }
    }
}
