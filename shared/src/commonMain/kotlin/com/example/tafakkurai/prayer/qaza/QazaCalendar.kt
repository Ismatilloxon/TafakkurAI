package com.example.tafakkurai.prayer.qaza

import com.example.tafakkurai.prayer.PRAYER_KEYS
import com.example.tafakkurai.prayer.PrayerMark
import com.example.tafakkurai.spiritual.civilFromDays
import com.example.tafakkurai.spiritual.dateKeyOf
import com.example.tafakkurai.spiritual.dayNumberOf
import com.example.tafakkurai.spiritual.daysFromCivil
import com.example.tafakkurai.spiritual.daysInMonth

/**
 * Qazo (missed prayer) rules, as pure functions over recorded marks.
 *
 * A prayer of an elapsed day is qazo when nothing was recorded for it. Recording it later as
 * made up ([PrayerMark.QADA]) clears the debt; recording it as on time or in jamaat corrects a
 * forgotten log. Days before the first recorded prayer are *untracked*, never qazo: the app
 * cannot know about days it never saw, and inventing a debt for them would be fabricated data.
 * Today is never qazo — the day is still open.
 */

/** One local day's marks. A prayer absent from [marks] was not recorded. */
data class PrayerDayRecord(val date: String, val marks: Map<String, PrayerMark>) {
    fun markOf(prayer: String): PrayerMark = marks[prayer] ?: PrayerMark.NONE

    /** Prayers with nothing recorded — the outstanding qazo of an elapsed day. */
    val missed: List<String> get() = PRAYER_KEYS.filter { markOf(it) == PrayerMark.NONE }

    /** Missed prayers that were later made up. */
    val madeUp: List<String> get() = PRAYER_KEYS.filter { markOf(it) == PrayerMark.QADA }

    /** Prayers recorded on time or in jamaat. */
    val prayedInTime: Int get() = PRAYER_KEYS.count { markOf(it) == PrayerMark.ONTIME || markOf(it) == PrayerMark.JAMAAT }

    companion object {
        fun empty(date: String) = PrayerDayRecord(date, emptyMap())
    }
}

enum class QazaDayStatus {
    /** Before the first recorded prayer: the app has no knowledge of this day. */
    UNTRACKED,

    /** After today. */
    FUTURE,

    /** Today: still open, so nothing is qazo yet. */
    TODAY,

    /** Elapsed, all five recorded on time or in jamaat. */
    COMPLETE,

    /** Elapsed, nothing outstanding, at least one prayer made up later. */
    MADE_UP,

    /** Elapsed, at least one prayer still unrecorded. */
    MISSED,
}

data class QazaDay(
    val date: String,
    val dayOfMonth: Int,
    val status: QazaDayStatus,
    val missed: List<String>,
    val madeUp: List<String>,
)

/**
 * A month laid out for a Monday-first grid.
 *
 * @param leadingBlanks empty cells before the 1st (0 = the month starts on a Monday).
 */
data class QazaMonth(
    val year: Int,
    val month: Int,
    val leadingBlanks: Int,
    val days: List<QazaDay>,
) {
    val missedTotal: Int get() = days.sumOf { if (it.status == QazaDayStatus.MISSED) it.missed.size else 0 }
    val madeUpTotal: Int get() = days.sumOf { it.madeUp.size }
    val qazaDays: List<QazaDay> get() = days.filter { it.status == QazaDayStatus.MISSED }
    val hasTrackedDays: Boolean get() = days.any { it.status !in setOf(QazaDayStatus.UNTRACKED, QazaDayStatus.FUTURE) }
}

/** Totals over a run of elapsed, tracked days. [trackedDays] = 0 means no evidence at all. */
data class QazaSummary(
    val trackedDays: Int,
    val missed: Int,
    val madeUp: Int,
    val prayedInTime: Int,
)

/** A (year, month) pair that can step without a date library. */
data class YearMonth(val year: Int, val month: Int) : Comparable<YearMonth> {
    fun plus(months: Int): YearMonth {
        val index = year * 12 + (month - 1) + months
        return YearMonth(index.floorDiv(12), index.mod(12) + 1)
    }

    override fun compareTo(other: YearMonth): Int = compareValuesBy(this, other, { it.year }, { it.month })

    companion object {
        fun of(dateKey: String): YearMonth? = dayNumberOf(dateKey)?.let { day ->
            val (y, m, _) = civilFromDays(day)
            YearMonth(y, m)
        }
    }
}

object QazaCalendar {

    /** How many elapsed days are summarised for the backend. Older days stay visible locally. */
    const val SUMMARY_WINDOW_DAYS = 31

    /** The furthest back history can be browsed, so one stale mark cannot open years of grid. */
    const val HISTORY_LIMIT_DAYS = 365

    fun status(date: String, today: String, trackingStart: String?, record: PrayerDayRecord): QazaDayStatus = when {
        date > today -> QazaDayStatus.FUTURE
        date == today -> QazaDayStatus.TODAY
        trackingStart == null || date < trackingStart -> QazaDayStatus.UNTRACKED
        record.missed.isNotEmpty() -> QazaDayStatus.MISSED
        record.madeUp.isNotEmpty() -> QazaDayStatus.MADE_UP
        else -> QazaDayStatus.COMPLETE
    }

    fun month(
        month: YearMonth,
        today: String,
        trackingStart: String?,
        records: Map<String, PrayerDayRecord>,
    ): QazaMonth {
        val first = daysFromCivil(month.year, month.month, 1)
        val days = (1..daysInMonth(month.year, month.month)).map { day ->
            val date = dateKeyOf(month.year, month.month, day)
            val record = records[date] ?: PrayerDayRecord.empty(date)
            val status = status(date, today, trackingStart, record)
            QazaDay(
                date = date,
                dayOfMonth = day,
                status = status,
                missed = if (status == QazaDayStatus.MISSED) record.missed else emptyList(),
                madeUp = if (status in ELAPSED_TRACKED) record.madeUp else emptyList(),
            )
        }
        return QazaMonth(month.year, month.month, mondayFirstWeekday(first), days)
    }

    /** Totals for elapsed tracked days in `[from, to]` (inclusive, both "yyyy-MM-dd"). */
    fun summary(
        from: String,
        to: String,
        today: String,
        trackingStart: String?,
        records: Map<String, PrayerDayRecord>,
    ): QazaSummary {
        val start = dayNumberOf(from) ?: return QazaSummary(0, 0, 0, 0)
        val end = dayNumberOf(to) ?: return QazaSummary(0, 0, 0, 0)
        var tracked = 0
        var missed = 0
        var madeUp = 0
        var inTime = 0
        for (day in start..end) {
            val date = dateKeyOf(day)
            val record = records[date] ?: PrayerDayRecord.empty(date)
            if (status(date, today, trackingStart, record) !in ELAPSED_TRACKED) continue
            tracked++
            missed += record.missed.size
            madeUp += record.madeUp.size
            inTime += record.prayedInTime
        }
        return QazaSummary(tracked, missed, madeUp, inTime)
    }

    /**
     * Elapsed tracked days within the summary window that have no day summary yet, oldest first.
     */
    fun daysToSummarise(today: String, trackingStart: String?, alreadySummarised: Set<String>): List<String> {
        val start = trackingStart?.let(::dayNumberOf) ?: return emptyList()
        val end = dayNumberOf(today)?.minus(1) ?: return emptyList()
        val from = maxOf(start, end - SUMMARY_WINDOW_DAYS + 1)
        if (from > end) return emptyList()
        return (from..end).map(::dateKeyOf).filterNot(alreadySummarised::contains)
    }

    /** Elapsed days that can always be browsed, so a forgotten log of last month can be added. */
    const val MIN_BROWSE_DAYS = 31

    /**
     * The earliest date history may be browsed to: at least [MIN_BROWSE_DAYS] back, further when
     * tracking started earlier, never past [HISTORY_LIMIT_DAYS].
     */
    fun earliestBrowsableDate(today: String, trackingStart: String?): String {
        val todayNumber = dayNumberOf(today) ?: return today
        val limit = dateKeyOf(todayNumber - HISTORY_LIMIT_DAYS)
        val minimum = dateKeyOf(todayNumber - MIN_BROWSE_DAYS)
        val start = trackingStart?.takeIf { it < minimum } ?: minimum
        return maxOf(start, limit)
    }

    /** 0 = Monday … 6 = Sunday. 1970-01-01 was a Thursday. */
    private fun mondayFirstWeekday(dayNumber: Long): Int = (dayNumber + 3).mod(7L).toInt()

    private val ELAPSED_TRACKED = setOf(QazaDayStatus.COMPLETE, QazaDayStatus.MADE_UP, QazaDayStatus.MISSED)
}
