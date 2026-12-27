package com.example.tafakkurai.prayer

import com.example.tafakkurai.prayer.qaza.PrayerDayRecord
import com.example.tafakkurai.prayer.qaza.QazaCalendar
import com.example.tafakkurai.prayer.qaza.QazaDayStatus
import com.example.tafakkurai.prayer.qaza.YearMonth
import com.example.tafakkurai.spiritual.dateKeyOf
import com.example.tafakkurai.spiritual.dayNumberOf
import com.example.tafakkurai.spiritual.daysInMonth
import com.example.tafakkurai.spiritual.shiftDateKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QazaCalendarTest {

    private val today = "2026-12-23"

    private fun day(date: String, vararg marks: Pair<String, PrayerMark>) = PrayerDayRecord(date, marks.toMap())

    private fun allFive(date: String, mark: PrayerMark = PrayerMark.ONTIME) =
        PrayerDayRecord(date, PRAYER_KEYS.associateWith { mark })

    @Test
    fun an_elapsed_day_with_unrecorded_prayers_is_qazo() {
        val record = day("2026-12-20", "fajr" to PrayerMark.ONTIME, "dhuhr" to PrayerMark.JAMAAT)

        assertEquals(QazaDayStatus.MISSED, QazaCalendar.status("2026-12-20", today, "2026-12-01", record))
        assertEquals(listOf("asr", "maghrib", "isha"), record.missed)
        assertEquals(2, record.prayedInTime)
    }

    @Test
    fun days_before_tracking_started_are_untracked_not_qazo() {
        val empty = PrayerDayRecord.empty("2026-11-30")

        assertEquals(QazaDayStatus.UNTRACKED, QazaCalendar.status("2026-11-30", today, "2026-12-01", empty))
        assertEquals(QazaDayStatus.UNTRACKED, QazaCalendar.status("2026-11-30", today, null, empty))
    }

    @Test
    fun today_and_future_days_are_never_qazo() {
        assertEquals(QazaDayStatus.TODAY, QazaCalendar.status(today, today, "2026-12-01", PrayerDayRecord.empty(today)))
        assertEquals(
            QazaDayStatus.FUTURE,
            QazaCalendar.status("2026-12-24", today, "2026-12-01", PrayerDayRecord.empty("2026-12-24")),
        )
    }

    @Test
    fun making_up_every_missed_prayer_clears_the_day() {
        val record = day(
            "2026-12-20",
            "fajr" to PrayerMark.QADA,
            "dhuhr" to PrayerMark.ONTIME,
            "asr" to PrayerMark.ONTIME,
            "maghrib" to PrayerMark.JAMAAT,
            "isha" to PrayerMark.ONTIME,
        )

        assertEquals(QazaDayStatus.MADE_UP, QazaCalendar.status("2026-12-20", today, "2026-12-01", record))
        assertEquals(listOf("fajr"), record.madeUp)
        assertTrue(record.missed.isEmpty())
        assertEquals(
            QazaDayStatus.COMPLETE,
            QazaCalendar.status("2026-12-19", today, "2026-12-01", allFive("2026-12-19")),
        )
    }

    @Test
    fun month_is_laid_out_monday_first_with_correct_length() {
        val december = QazaCalendar.month(YearMonth(2026, 12), today, null, emptyMap())
        assertEquals(1, december.leadingBlanks, "1 December 2026 is a Tuesday")
        assertEquals(31, december.days.size)

        assertEquals(6, QazaCalendar.month(YearMonth(2026, 2), today, null, emptyMap()).leadingBlanks, "Sunday")
        assertEquals(0, QazaCalendar.month(YearMonth(2026, 6), today, null, emptyMap()).leadingBlanks, "Monday")
        assertEquals(28, QazaCalendar.month(YearMonth(2026, 2), today, null, emptyMap()).days.size)
        assertEquals(29, daysInMonth(2024, 2))
        assertEquals(28, daysInMonth(2100, 2))
    }

    @Test
    fun month_totals_count_only_outstanding_qazo_of_tracked_days() {
        val records = listOf(
            allFive("2026-12-01"),
            day("2026-12-02", "fajr" to PrayerMark.ONTIME),
            day("2026-12-03", "fajr" to PrayerMark.QADA, "dhuhr" to PrayerMark.ONTIME, "asr" to PrayerMark.ONTIME),
        ).associateBy { it.date }
        val month = QazaCalendar.month(YearMonth(2026, 12), "2026-12-05", "2026-12-01", records)

        // 2 Dec: four unrecorded. 3 Dec: two unrecorded. 4 Dec: nothing recorded at all, five.
        assertEquals(4 + 2 + 5, month.missedTotal)
        assertEquals(1, month.madeUpTotal)
        assertEquals(listOf("2026-12-02", "2026-12-03", "2026-12-04"), month.qazaDays.map { it.date })
        assertEquals(QazaDayStatus.TODAY, month.days[4].status)
        assertTrue(month.days.drop(5).all { it.status == QazaDayStatus.FUTURE })
        assertTrue(month.days[5].missed.isEmpty(), "a future day must not list qazo")
        assertTrue(month.hasTrackedDays)
    }

    @Test
    fun a_month_before_any_tracking_has_no_tracked_days() {
        val october = QazaCalendar.month(YearMonth(2026, 10), today, "2026-12-01", emptyMap())

        assertFalse(october.hasTrackedDays)
        assertEquals(0, october.missedTotal)
    }

    @Test
    fun summary_covers_only_elapsed_tracked_days() {
        val records = listOf(allFive("2026-12-20"), day("2026-12-21", "fajr" to PrayerMark.QADA)).associateBy { it.date }
        val summary = QazaCalendar.summary("2026-12-18", today, today, "2026-12-20", records)

        // 18–19 untracked, today excluded: 20, 21, 22 count.
        assertEquals(3, summary.trackedDays)
        assertEquals(4 + 5, summary.missed)
        assertEquals(1, summary.madeUp)
        assertEquals(5, summary.prayedInTime)
    }

    @Test
    fun days_to_summarise_are_elapsed_unsummarised_and_inside_the_window() {
        assertEquals(
            listOf("2026-12-20", "2026-12-22"),
            QazaCalendar.daysToSummarise(today, "2026-12-20", setOf("2026-12-21")),
        )
        assertTrue(QazaCalendar.daysToSummarise(today, today, emptySet()).isEmpty(), "today is still open")
        assertTrue(QazaCalendar.daysToSummarise(today, null, emptySet()).isEmpty(), "no tracking, no facts")

        val window = QazaCalendar.daysToSummarise(today, "2025-01-01", emptySet())
        assertEquals(QazaCalendar.SUMMARY_WINDOW_DAYS, window.size)
        assertEquals("2026-12-22", window.last())
        assertEquals("2026-11-22", window.first())
    }

    @Test
    fun history_can_always_be_browsed_a_month_back_but_never_past_a_year() {
        assertEquals("2026-11-22", QazaCalendar.earliestBrowsableDate(today, null))
        assertEquals("2026-11-22", QazaCalendar.earliestBrowsableDate(today, "2026-12-20"))
        assertEquals("2026-09-01", QazaCalendar.earliestBrowsableDate(today, "2026-09-01"))
        assertEquals("2025-12-23", QazaCalendar.earliestBrowsableDate(today, "2020-01-01"))
    }

    @Test
    fun year_month_steps_across_year_boundaries() {
        assertEquals(YearMonth(2027, 1), YearMonth(2026, 12).plus(1))
        assertEquals(YearMonth(2025, 12), YearMonth(2026, 1).plus(-1))
        assertEquals(YearMonth(2024, 11), YearMonth(2026, 1).plus(-14))
        assertEquals(YearMonth(2026, 12), YearMonth.of(today))
        assertNull(YearMonth.of("not-a-date"))
        assertTrue(YearMonth(2026, 11) < YearMonth(2026, 12))
    }

    @Test
    fun civil_day_numbers_round_trip_across_leap_years() {
        for (key in listOf("1970-01-01", "2000-02-29", "2024-02-29", "2026-12-31", "2100-03-01")) {
            assertEquals(key, dateKeyOf(dayNumberOf(key)!!))
        }
        assertEquals("2027-01-01", shiftDateKey("2026-12-31", 1))
        assertEquals("2024-02-29", shiftDateKey("2024-03-01", -1))
        assertEquals("0999-01-01", dateKeyOf(999, 1, 1))
    }
}
