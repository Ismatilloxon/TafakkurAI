package com.example.tafakkurai.progression

import com.example.tafakkurai.learning.domain.IslamicStudyCatalog
import com.example.tafakkurai.learning.domain.StudyKind
import com.example.tafakkurai.progression.domain.LocalProgressionAccumulator
import com.example.tafakkurai.progression.domain.ProgressionActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LocalProgressionTest {
    @Test
    fun repeatedEventsAndSameCompletedEntityAwardXpOnlyOnce() {
        val state = LocalProgressionAccumulator()
        val first = event("one", "learn", "lesson_completed", "lesson")
        state.add(first)
        state.add(first)
        state.add(first.copy(id = "retry"))
        assertEquals(20L, state.snapshot(TODAY).totalXp)
        assertEquals(1, state.snapshot(TODAY).gamification.streak)
    }

    @Test
    fun levelThresholdsMatchBackendAndXpIsCurrentLevelRemainder() {
        val state = LocalProgressionAccumulator()
        repeat(13) { state.add(event("lesson-$it", "learn", "lesson_completed", "lesson-$it")) }
        val snapshot = state.snapshot(TODAY)
        assertEquals(260L, snapshot.totalXp)
        assertEquals(3, snapshot.gamification.level)
        assertEquals(10, snapshot.gamification.xp)
        assertEquals(200, snapshot.gamification.xpNext)
    }

    @Test
    fun civilDateStreakIsArrivalOrderIndependentAndExpiresAfterMissedDay() {
        val state = LocalProgressionAccumulator()
        listOf("2026-09-07", "2026-09-05", "2026-09-06").forEach { date ->
            state.add(event(date, "gratitude", "entry_created", date).copy(localDate = date))
        }
        val today = state.snapshot(TODAY)
        assertEquals(3, today.gamification.streak)
        assertTrue(today.streakAtRisk)
        assertFalse(today.activeToday)
        assertEquals(0, state.snapshot("2026-09-09").gamification.streak)
        state.add(event("today", "tasks", "task_completed", "task"))
        assertEquals(4, state.snapshot(TODAY).gamification.streak)
        assertFalse(state.snapshot(TODAY).streakAtRisk)
    }

    @Test
    fun unknownNavigationChatAndImpossibleDatesNeverEarnXp() {
        val state = LocalProgressionAccumulator()
        state.add(event("chat", "ai", "message_sent", "chat"))
        state.add(event("view", "sleep", "statistics_viewed", "view"))
        state.add(event("edit", "gratitude", "entry_updated", "entry"))
        state.add(event("bad-date", "learn", "lesson_completed", "bad").copy(localDate = "2026-02-30"))
        assertEquals(0L, state.snapshot(TODAY).totalXp)
        assertEquals(0, state.snapshot(TODAY).gamification.streak)
        assertFalse(state.snapshot(TODAY).streakAtRisk)
    }

    @Test
    fun studyAwardsDeduplicateSameSourceAcrossDevicesAndMergeCompletion() {
        val state = LocalProgressionAccumulator()
        val category = IslamicStudyCatalog.category(StudyKind.ARABIC, "names")!!
        val properties = mapOf("kind" to "arabic", "category_id" to category.id,
            "title_key" to category.titleKey, "item_count" to "3", "completed_count" to "0")
        state.add(event("start", "islamic_study", "study_started", category.id).copy(properties = properties))
        state.add(event("duplicate-start", "islamic_study", "study_started", category.id).copy(properties = properties))
        category.items.reversed().forEachIndexed { index, item ->
            val review = event("review-$index", "islamic_study", "item_reviewed", item.id).copy(
                properties = properties + mapOf("item_id" to item.id, "learned" to "true", "completed_count" to "1"))
            state.add(review)
            state.add(review.copy(id = "second-device-$index"))
        }
        // 3 for start + 3 x 5 for real learned items + one 15 completion bonus.
        assertEquals(33L, state.snapshot(TODAY).totalXp)
    }

    @Test
    fun thoughtCommentAndRepostAwardOncePerThoughtMatchingBackend() {
        val state = LocalProgressionAccumulator()
        val onA = mapOf("post_id" to "post-a")
        state.add(event("c1", "social", "thought_commented", "comment-1").copy(properties = onA))
        state.add(event("c2", "social", "thought_commented", "comment-2").copy(properties = onA))
        state.add(event("r1", "social", "thought_reposted", "post-a").copy(properties = onA))
        state.add(event("undo", "social", "thought_unreposted", "post-a").copy(properties = onA))
        state.add(event("r2", "social", "thought_reposted", "post-a").copy(properties = onA))
        state.add(event("delete", "social", "thought_comment_deleted", "comment-1").copy(properties = onA))
        assertEquals(4L, state.snapshot(TODAY).totalXp)

        state.add(event("c3", "social", "thought_commented", "comment-3").copy(properties = mapOf("post_id" to "post-b")))
        assertEquals(6L, state.snapshot(TODAY).totalXp)
        assertTrue(state.snapshot(TODAY).activeToday)
    }

    @Test
    fun prayerOnTimeBonusIsNotDuplicatedByChangingToCongregation() {
        val state = LocalProgressionAccumulator()
        val event = event("prayer", "prayer", "prayer_mark_changed", "fajr").copy(
            properties = mapOf("prayer" to "fajr", "state" to "ontime"))
        state.add(event)
        state.add(event.copy(id = "jamaat", properties = event.properties + ("state" to "jamaat")))
        assertEquals(15L, state.snapshot(TODAY).totalXp)
    }

    @Test
    fun aPastPrayerIsAwardedOnceOnItsOwnDayAndMakingUpEarnsNoOnTimeBonus() {
        val state = LocalProgressionAccumulator()
        val yesterday = mapOf("date" to "2026-09-07", "prayer" to "fajr", "state" to "qada")
        state.add(event("y1", "prayer", "prayer_mark_changed", "prayer:2026-09-07:fajr").copy(properties = yesterday))
        assertEquals(10L, state.snapshot(TODAY).totalXp)

        // Re-marking the same past prayer adds only the on-time bonus it lacked, never the base again.
        state.add(event("y2", "prayer", "prayer_mark_changed", "prayer:2026-09-07:fajr")
            .copy(properties = yesterday + ("state" to "ontime")))
        assertEquals(15L, state.snapshot(TODAY).totalXp)

        // Today's Fajr is a different prayer and is awarded on its own.
        state.add(event("t1", "prayer", "prayer_mark_changed", "prayer:$TODAY:fajr")
            .copy(properties = mapOf("date" to TODAY, "prayer" to "fajr", "state" to "ontime")))
        assertEquals(30L, state.snapshot(TODAY).totalXp)
    }

    @Test
    fun aClosedPrayerDaySummaryEarnsNothing() {
        val state = LocalProgressionAccumulator()
        // Even on the current day, a system summary is not the user being active.
        state.add(event("closed", "prayer", "prayer_day_closed", "prayer-day:$TODAY")
            .copy(properties = mapOf("date" to TODAY, "missed_count" to "5")))
        assertEquals(0L, state.snapshot(TODAY).totalXp)
        assertFalse(state.snapshot(TODAY).activeToday)
    }

    @Test
    fun actualTaskJournalFinanceSportAndWorshipEmitterNamesQualify() {
        val state = LocalProgressionAccumulator()
        state.add(event("task", "tasks", "task_completion_changed", "task").copy(properties = mapOf("completed" to "true")))
        state.add(event("task-undo", "tasks", "task_completion_changed", "task").copy(properties = mapOf("completed" to "false")))
        state.add(event("reflection", "journal", "reflection_created", "reflection"))
        state.add(event("expense", "finance", "expense_recorded", "expense"))
        state.add(event("sport", "sport", "sport_activity_logged", "sport"))
        state.add(event("dhikr", "dhikr", "dhikr_counted", "dhikr").copy(properties = mapOf("total" to "33", "target" to "33")))
        state.add(event("adhkar", "adhkar", "adhkar_item_toggled", "adhkar").copy(properties = mapOf("completed" to "true")))
        assertEquals(30L, state.snapshot(TODAY).totalXp)
    }

    private fun event(id: String, feature: String, type: String, entity: String) =
        ProgressionActivity(id, feature, type, entity, TODAY)

    private companion object { const val TODAY = "2026-09-08" }
}
