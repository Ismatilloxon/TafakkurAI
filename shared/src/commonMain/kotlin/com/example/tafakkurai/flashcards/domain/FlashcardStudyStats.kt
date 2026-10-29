package com.example.tafakkurai.flashcards.domain

import kotlin.math.roundToInt

/** One review, reduced to what statistics need. Rating follows FSRS: 1 again … 4 easy. */
data class ReviewRecord(val rating: Int, val reviewedAtMillis: Long, val deckId: String)

data class DailyReviews(
    /** 0 = today, -1 = yesterday … */
    val dayOffset: Int,
    val count: Int,
)

data class AnswerBreakdown(val again: Int, val hard: Int, val good: Int, val easy: Int) {
    val total: Int get() = again + hard + good + easy
}

data class StudyStats(
    val reviewedToday: Int,
    val streakDays: Int,
    /** Share of answers that were not "Again", over [ACCURACY_WINDOW_DAYS]. */
    val accuracyPercent: Int?,
    val daily: List<DailyReviews>,
    val answers: AnswerBreakdown,
) {
    companion object {
        val EMPTY = StudyStats(0, 0, null, emptyList(), AnswerBreakdown(0, 0, 0, 0))
    }
}

const val ACCURACY_WINDOW_DAYS = 30

object FlashcardStudyStats {
    private const val DAY_MS = 86_400_000L

    /** Local calendar-day index of [millis] for a device [utcOffsetMillis]. */
    fun dayIndex(millis: Long, utcOffsetMillis: Long): Long = (millis + utcOffsetMillis).floorDiv(DAY_MS)

    /** Epoch millis of local midnight that starts the day containing [millis]. */
    fun startOfDay(millis: Long, utcOffsetMillis: Long): Long =
        dayIndex(millis, utcOffsetMillis) * DAY_MS - utcOffsetMillis

    fun compute(
        records: List<ReviewRecord>,
        nowMillis: Long,
        utcOffsetMillis: Long,
        days: Int = 7,
    ): StudyStats {
        val today = dayIndex(nowMillis, utcOffsetMillis)
        val perDay = records.groupingBy { dayIndex(it.reviewedAtMillis, utcOffsetMillis) }.eachCount()
        val daily = (days - 1 downTo 0).map { back ->
            DailyReviews(dayOffset = -back, count = perDay[today - back] ?: 0)
        }
        // A streak survives until the end of a day with no review: today may still be empty.
        var cursor = if (perDay.containsKey(today)) today else today - 1
        var streak = 0
        while (perDay.containsKey(cursor)) {
            streak++
            cursor--
        }
        val windowStart = today - (ACCURACY_WINDOW_DAYS - 1)
        val recent = records.filter { dayIndex(it.reviewedAtMillis, utcOffsetMillis) >= windowStart }
        val answers = AnswerBreakdown(
            again = recent.count { it.rating == 1 },
            hard = recent.count { it.rating == 2 },
            good = recent.count { it.rating == 3 },
            easy = recent.count { it.rating == 4 },
        )
        val accuracy = if (answers.total == 0) null
        else ((answers.total - answers.again) * 100.0 / answers.total).roundToInt()
        return StudyStats(
            reviewedToday = perDay[today] ?: 0,
            streakDays = streak,
            accuracyPercent = accuracy,
            daily = daily,
            answers = answers,
        )
    }
}
