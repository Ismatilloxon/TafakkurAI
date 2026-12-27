package com.example.tafakkurai.sync

import com.example.tafakkurai.progression.domain.LocalProgressionAccumulator
import com.example.tafakkurai.progression.domain.ProgressionActivity
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ActivityProjectionTest {

    @Test
    fun latestEventWinsSoUndoRemovesCompletedPlanItem() {
        val scope = buildJsonObject { put("surah", 1); put("ayah", 1) }
        val marked = event("quran", "ayah_marked_read", 10, scope)
        val unmarked = event("quran", "ayah_unmarked_read", 20, scope)

        assertTrue(projectTodayActivities(listOf(marked), DATE).single().completed)
        assertTrue(projectTodayActivities(listOf(marked, unmarked), DATE).isEmpty())
    }

    @Test
    fun startingSurahCreatesPendingConnectedPlanItem() {
        val event = event(
            feature = "hifz",
            type = "ayahs_enrolled",
            at = 10,
            properties = buildJsonObject { put("surah", 36) },
        )

        val item = projectTodayActivities(listOf(event), DATE).single()

        assertEquals("hifz:36", item.planKey)
        assertEquals("today.plan.hifz_surah", item.titleKey)
        assertEquals("36", item.titleArgument)
        assertEquals("hifz", item.route)
        assertFalse(item.completed)
    }

    @Test
    fun gratitudeAndSleepProjectIntoDifferentBalanceAspects() {
        val result = projectTodayActivities(
            listOf(
                event("gratitude", "entry_created", 10),
                event("sleep", "sleep_ended", 20),
            ),
            DATE,
        )

        assertEquals(listOf("spiritual", "physical"), result.map { it.aspect })
        assertTrue(result.all { it.completed })
    }

    @Test
    fun healthDetectedNapCompletesPhysicalSleepPlan() {
        val item = projectTodayActivities(
            listOf(event("sleep", "nap_detected", 30)),
            DATE,
        ).single()

        assertEquals("physical", item.aspect)
        assertEquals("sleep", item.route)
        assertTrue(item.completed)
    }

    @Test
    fun taskUsesItsRealTitleAndLatestCompletionState() {
        val created = event(
            "tasks", "task_created", 10,
            buildJsonObject { put("title", "Call family") },
        )
        val completed = event(
            "tasks", "task_completion_changed", 20,
            buildJsonObject { put("title", "Call family"); put("completed", true) },
        ).copy(entityId = created.entityId)

        val item = projectTodayActivities(listOf(created, completed), DATE).single()

        assertEquals("Call family", item.titleArgument)
        assertEquals("do", item.route)
        assertTrue(item.completed)
    }

    @Test
    fun completedPhysicalTaskFeedsPhysicalPlanAndNativeSportRoute() {
        val completed = event(
            "tasks", "task_completed", 30,
            buildJsonObject {
                put("title", "Morning run")
                put("category", "health")
            },
        )

        val item = projectTodayActivities(listOf(completed), DATE).single()

        assertEquals("physical", item.aspect)
        assertEquals("sport", item.route)
        assertTrue(item.completed)
    }

    @Test
    fun canonical_and_legacy_task_categories_retain_their_actual_balance_dimension() {
        val expectations = listOf(
            Triple("faith", "spiritual", "quran"), Triple("islam", "spiritual", "quran"),
            Triple("worship", "spiritual", "quran"), Triple("health", "physical", "sport"),
            Triple("workout", "physical", "sport"), Triple("sleep", "physical", "sport"),
            Triple("study", "educational", "learn"), Triple("reading", "educational", "learn"),
            Triple("english", "educational", "learn"), Triple("programming", "productivity", "do"),
            Triple("work", "productivity", "do"), Triple("finance", "financial", "finance"),
            Triple("family", "social", "social"),
        )
        expectations.forEachIndexed { index, (category, aspect, route) ->
            val completed = event("tasks", "task_completed", index.toLong() + 1,
                buildJsonObject { put("title", "Recorded $category activity"); put("category", category) })
            val row = projectTodayActivities(listOf(completed), DATE).single()
            assertEquals(aspect, row.aspect, category)
            assertEquals(route, row.route, category)
            assertTrue(row.completed, category)
            val pending = projectTodayActivities(listOf(completed.copy(type = "task_created")), DATE).single()
            assertEquals(aspect, pending.aspect, category)
            assertFalse(pending.completed, category)
        }
    }

    @Test
    fun habit_categories_and_synced_worship_alias_project_into_the_same_recorded_dimensions() {
        mapOf("islam" to "spiritual", "worship" to "spiritual", "workout" to "physical",
            "sleep" to "physical", "reading" to "educational", "english" to "educational",
            "programming" to "productivity", "family" to "social", "business" to "financial")
            .entries.forEachIndexed { index, (category, aspect) ->
                val completed = event("habits", "habit_completed", index.toLong() + 1,
                    buildJsonObject { put("title", "Real habit"); put("category", category) })
                val row = projectTodayActivities(listOf(completed), DATE).single()
                assertEquals(aspect, row.aspect, category)
                assertEquals("habits", row.route)
                assertTrue(row.completed)
            }
    }

    @Test
    fun worship_health_and_learning_events_replay_without_duplicate_plan_items_or_xp() {
        val completed = listOf("faith", "health", "study").mapIndexed { index, category ->
            event("tasks", "task_completed", index.toLong() + 10,
                buildJsonObject { put("title", "Real $category activity"); put("category", category) })
        }
        val created = completed.map { it.copy(id = "create:${it.id}", type = "task_created", occurredAt = it.occurredAt - 1) }
        val stream = created + completed
        val expected = projectTodayActivities(stream, DATE)
        assertEquals(listOf("spiritual", "physical", "educational"), expected.map { it.aspect })
        assertEquals(expected, projectTodayActivities((stream + stream).reversed(), DATE))
        val progression = LocalProgressionAccumulator()
        (stream + stream + completed.map { it.copy(id = "retry:${it.id}") }).forEach { recorded ->
            progression.add(ProgressionActivity(recorded.id, recorded.feature, recorded.type,
                recorded.entityId, recorded.localDate, mapOf("category" to recorded.properties.getValue("category").toString())))
        }
        assertEquals(15L, progression.snapshot(DATE).totalXp)
        assertEquals(1, progression.snapshot(DATE).gamification.streak)
        assertTrue(progression.snapshot(DATE).activeToday)
    }

    @Test
    fun completing_an_ai_task_later_projects_the_same_connected_route_as_logging_completion() {
        for (category in listOf("health", "faith", "study")) {
            val properties = buildJsonObject { put("title", "Real $category intention"); put("category", category) }
            val created = event("tasks", "task_created", 10, properties)
            val logged = created.copy(type = "task_completed")
            val toggled = created.copy(id = "toggle:$category", type = "task_completion_changed", occurredAt = 20,
                properties = buildJsonObject { put("title", "Real $category intention"); put("category", category); put("completed", true) })
            val expected = projectTodayActivities(listOf(logged), DATE).single()
                .copy(id = toggled.id, occurredAt = toggled.occurredAt)
            val actual = projectTodayActivities(listOf(created, toggled), DATE).single()
            assertEquals(expected, actual, category)
            assertEquals(listOf(actual), projectTodayActivities(listOf(toggled, created, toggled, created), DATE), category)
        }
    }

    @Test
    fun severalLessonsInOneDayAreOneContinueLearningRow() {
        // Two different lessons (entity ids 10 and 30), each started and then completed.
        val firstStarted = event("learn", "lesson_started", 10)
        val firstCompleted = event("learn", "lesson_completed", 20).copy(entityId = firstStarted.entityId)
        val secondStarted = event("learn", "lesson_started", 30)
        val secondCompleted = event("learn", "lesson_completed", 40).copy(entityId = secondStarted.entityId)
        val stream = listOf(firstStarted, firstCompleted, secondStarted, secondCompleted)

        val row = projectTodayActivities(stream, DATE).single()

        assertEquals("today.plan.learning", row.titleKey)
        assertEquals("learning:lessons:$DATE", row.planKey)
        assertEquals("educational", row.aspect)
        assertTrue(row.completed)
        // Replays and out-of-order delivery collapse to the same single row.
        assertEquals(listOf(row), projectTodayActivities((stream + stream).reversed(), DATE))
        // The day's latest fact decides the state: a newly started lesson reads as still to do.
        val thirdStarted = event("learn", "lesson_started", 50)
        assertFalse(projectTodayActivities(stream + thirdStarted, DATE).single().completed)
    }

    @Test
    fun genericQuizzesShareOneRowButSurahQuizzesKeepTheirOwn() {
        val generic = listOf(event("learn", "quiz_completed", 10), event("learn", "quiz_completed", 20))
        val surah = event("learn", "quiz_completed", 30, buildJsonObject { put("surah", 36) })

        val rows = projectTodayActivities(generic + surah, DATE)

        assertEquals(listOf("today.plan.quiz", "today.plan.quiz_surah"), rows.map { it.titleKey })
        assertEquals(listOf("learning:quiz:$DATE", "learning:quiz:36:$DATE"), rows.map { it.planKey })
    }

    @Test
    fun importedFlashcardsBecomePendingLearningPlan() {
        val imported = event(
            "flashcards", "cards_imported", 40,
            buildJsonObject { put("count", 128) },
        )

        val item = projectTodayActivities(listOf(imported), DATE).single()

        assertEquals("today.plan.flashcards_created", item.titleKey)
        assertEquals("128", item.titleArgument)
        assertEquals("educational", item.aspect)
        assertEquals("learn", item.route)
        assertFalse(item.completed)
    }

    @Test
    fun financeDeleteRemovesTheRecordedTransactionFromToday() {
        val recorded = event("finance", "expense_recorded", 10).copy(entityId = "transaction-1")
        val deleted = event("finance", "transaction_deleted", 20).copy(entityId = "transaction-1")

        assertEquals("financial", projectTodayActivities(listOf(recorded), DATE).single().aspect)
        assertTrue(projectTodayActivities(listOf(recorded, deleted), DATE).isEmpty())
    }

    @Test
    fun onlyMeaningfulSocialActionsReachTodayAndBalance() {
        val bookmark = event("social", "post_bookmark_changed", 10)
        val joined = event("social", "circle_joined", 20)
        val checkIn = event("social", "relationship_check_in", 30)

        val result = projectTodayActivities(listOf(bookmark, joined, checkIn), DATE)

        assertEquals(2, result.size)
        assertTrue(result.all { it.aspect == "social" && it.completed })
    }

    @Test
    fun socialUndoAndConnectionIntentReplayToOneStablePlanRow() {
        val added = event("social", "connection_added", 10).copy(entityId = "connection-1")
        val checkedIn = event(
            "social",
            "relationship_check_in",
            20,
            buildJsonObject { put("connection_id", "connection-1") },
        )
        val deleted = event("social", "connection_deleted", 30).copy(entityId = "connection-1")

        val pending = projectTodayActivities(listOf(added), DATE).single()
        assertFalse(pending.completed)
        assertEquals("today.plan.social_pending", pending.titleKey)

        val completed = projectTodayActivities(listOf(added, checkedIn), DATE).single()
        assertTrue(completed.completed)
        assertEquals("social:connection:connection-1", completed.planKey)

        assertTrue(projectTodayActivities(listOf(added, checkedIn, deleted), DATE).isEmpty())
    }

    @Test
    fun thoughtCommentsAndRepostsCoalesceIntoOneConversationRow() {
        val commentA = event("social", "thought_commented", 10, buildJsonObject { put("post_id", "post-a") })
        val commentB = event("social", "thought_commented", 20, buildJsonObject { put("post_id", "post-b") })
        val repostA = event("social", "thought_reposted", 30, buildJsonObject { put("post_id", "post-a") })

        val row = projectTodayActivities(listOf(commentA, commentB, repostA), DATE).single()

        assertTrue(row.completed)
        assertEquals("social", row.aspect)
        assertEquals("thoughts", row.route)
        assertEquals("today.plan.thought_conversation", row.titleKey)
        assertEquals("social:conversation:$DATE", row.planKey)
    }

    @Test
    fun undoingRepostKeepsCommentsOnOtherThoughts() {
        val comment = event("social", "thought_commented", 10, buildJsonObject { put("post_id", "post-a") })
        val repost = event("social", "thought_reposted", 20, buildJsonObject { put("post_id", "post-b") })
        val undo = event("social", "thought_unreposted", 30, buildJsonObject { put("post_id", "post-b") })

        assertTrue(projectTodayActivities(listOf(repost, undo), DATE).isEmpty())
        val remaining = projectTodayActivities(listOf(comment, repost, undo), DATE).single()
        assertTrue(remaining.completed)
        assertEquals("social:conversation:$DATE", remaining.planKey)
    }

    @Test
    fun leavingCircleRemovesItsSameDayCompletion() {
        val joined = event("social", "circle_joined", 10).copy(entityId = "learning")
        val left = event("social", "circle_left", 20).copy(entityId = "learning")

        assertTrue(projectTodayActivities(listOf(joined), DATE).single().completed)
        assertTrue(projectTodayActivities(listOf(joined, left), DATE).isEmpty())
    }

    @Test
    fun makingUpYesterdaysQazoIsTodaysWorshipButACorrectionIsNot() {
        fun mark(at: Long, date: String, state: String) = event(
            "prayer", "prayer_mark_changed", at,
            buildJsonObject { put("date", date); put("prayer", "fajr"); put("state", state) },
        )

        val madeUp = projectTodayActivities(listOf(mark(10, "2026-08-27", "qada")), DATE).single()
        assertEquals("prayer:fajr:2026-08-27", madeUp.planKey)
        assertEquals("today.plan.prayer_qada", madeUp.titleKey)
        assertEquals("fajr", madeUp.titleArgument)
        assertTrue(madeUp.completed)

        assertTrue(projectTodayActivities(listOf(mark(20, "2026-08-27", "ontime")), DATE).isEmpty())

        // Yesterday's Fajr and today's Fajr are separate plan rows.
        val both = projectTodayActivities(listOf(mark(30, "2026-08-27", "qada"), mark(40, DATE, "ontime")), DATE)
        assertEquals(setOf("prayer:fajr:2026-08-27", "prayer:fajr:$DATE"), both.map { it.planKey }.toSet())
    }

    @Test
    fun aClosedPrayerDaySummaryIsNotAPlanItem() {
        val summary = event(
            "prayer", "prayer_day_closed", 10,
            buildJsonObject { put("date", "2026-08-27"); put("missed_count", 2) },
        )
        assertTrue(projectTodayActivities(listOf(summary), DATE).isEmpty())
    }

    private fun event(
        feature: String,
        type: String,
        at: Long,
        properties: kotlinx.serialization.json.JsonObject = buildJsonObject {},
    ) = RecordedActivity(
        id = "00000000-0000-4000-8000-${at.toString().padStart(12, '0')}",
        userId = "user",
        feature = feature,
        type = type,
        entityId = at.toString(),
        occurredAt = at,
        localDate = DATE,
        timezone = "Asia/Tashkent",
        source = "user",
        schemaVersion = 1,
        properties = properties,
    )

    private companion object {
        const val DATE = "2026-08-28"
    }
}
