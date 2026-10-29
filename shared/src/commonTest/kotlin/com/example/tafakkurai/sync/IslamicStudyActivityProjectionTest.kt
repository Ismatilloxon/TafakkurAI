package com.example.tafakkurai.sync

import com.example.tafakkurai.balance.contributesToEducationalBalance
import com.example.tafakkurai.integration.connectedHabitSpec
import com.example.tafakkurai.learning.domain.IslamicStudyCatalog
import com.example.tafakkurai.learning.domain.StudyCategory
import com.example.tafakkurai.learning.domain.StudyKind
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class IslamicStudyActivityProjectionTest {
    @Test
    fun everyCategoryStartsOnePendingHabitAndPlanAtItsActualTime() {
        for (category in IslamicStudyCatalog.categories) {
            val started = activity(category, "study_started", 10)
            val plan = projectTodayActivities(listOf(started, started), DAY).single()
            val habit = assertNotNull(connectedHabitSpec(plan))
            assertEquals("study:${category.kind.id}:${category.id}", plan.route)
            assertEquals(plan.route, habit.key)
            assertEquals(category.titleKey, habit.titleKey)
            assertEquals(10L, plan.occurredAt)
            assertFalse(plan.completed)
            assertTrue(started.contributesToEducationalBalance())
        }
    }

    @Test
    fun reviewsPreserveStartTimeAndCompletionSurvivesLaterAgainReviews() {
        val category = IslamicStudyCatalog.category(StudyKind.ARABIC, "names")!!
        val start = activity(category, "study_started", 10)
        val again = activity(category, "item_reviewed", 20, learned = false)
        val learned = activity(category, "item_reviewed", 30, count = 1)
        val completed = activity(category, "study_completed", 40, count = category.items.size)
        val laterAgain = activity(category, "item_reviewed", 50, learned = false, count = category.items.size)

        val pending = projectTodayActivities(listOf(again, learned, start), DAY).single()
        assertFalse(pending.completed)
        assertEquals(10L, pending.occurredAt)
        assertTrue(again.contributesToEducationalBalance())

        val done = projectTodayActivities(listOf(laterAgain, completed, start, completed), DAY).single()
        assertTrue(done.completed)
        assertEquals(10L, done.occurredAt)
        assertEquals("educational", done.aspect)
    }

    @Test
    fun matchingCategoryIdsInDifferentKindsHaveSeparateHabitIdentities() {
        val categories = listOf(StudyKind.QURAN_MEANING, StudyKind.HADITH).map {
            IslamicStudyCatalog.category(it, "manners")!!
        }
        val plans = projectTodayActivities(categories.mapIndexed { i, c -> activity(c, "study_started", i + 1L) }, DAY)
        assertEquals(2, plans.map { it.planKey }.toSet().size)
        assertEquals(2, plans.map { connectedHabitSpec(it)!!.key }.toSet().size)
        assertTrue(plans.all { it.aspect == "spiritual" })
    }

    @Test
    fun disjointOfflineDeviceReviewsCompleteTheMergedScopeWithoutACompletionEvent() {
        val category = IslamicStudyCatalog.category(StudyKind.ARABIC, "names")!!
        val deviceOneStart = activity(category, "study_started", 10)
        val deviceTwoStart = activity(category, "study_started", 15)
        val deviceOne = listOf(deviceOneStart, activity(category, "item_reviewed", 20,
            count = 1, itemId = category.items[0].id))
        val deviceTwo = listOf(deviceTwoStart,
            activity(category, "item_reviewed", 25, count = 1, itemId = category.items[1].id),
            activity(category, "item_reviewed", 30, count = 2, itemId = category.items[2].id))
        assertFalse(projectTodayActivities(deviceOne, DAY).single().completed)
        assertFalse(projectTodayActivities(deviceTwo, DAY).single().completed)

        val merged = projectTodayActivities(deviceTwo + deviceOne + deviceOne, DAY).single()

        assertTrue(merged.completed)
        assertEquals(10L, merged.occurredAt)
        assertEquals("study:arabic:names", assertNotNull(connectedHabitSpec(merged)).key)
    }

    @Test
    fun repeatedItemsAndOtherDaysDoNotCompleteAMergedScope() {
        val category = IslamicStudyCatalog.category(StudyKind.ARABIC, "names")!!
        val start = activity(category, "study_started", 10)
        val duplicateItemDeliveries = (20L..23L).map { at ->
            activity(category, "item_reviewed", at, count = category.items.size, itemId = category.items[0].id)
        }
        val previousDayRemainder = category.items.drop(1).mapIndexed { index, item ->
            activity(category, "item_reviewed", 30L + index, count = 1, itemId = item.id)
                .copy(localDate = "2026-09-04")
        }
        val plan = projectTodayActivities(listOf(start) + duplicateItemDeliveries + previousDayRemainder, DAY).single()
        assertFalse(plan.completed)
    }

    @Test
    fun otherDaysAndUnknownRemoteTitlesNeverProjectIntoToday() {
        val category = IslamicStudyCatalog.categories.first()
        val started = activity(category, "study_started", 10)
        val unknown = started.copy(properties = buildJsonObject {
            started.properties.forEach { (key, value) -> put(key, value) }
            put("title_key", "untrusted.remote.key")
        })
        assertTrue(projectTodayActivities(listOf(started.copy(localDate = "2026-09-04"), unknown), DAY).isEmpty())
        assertFalse(unknown.contributesToEducationalBalance())
    }

    private fun activity(
        category: StudyCategory,
        type: String,
        at: Long,
        learned: Boolean = true,
        count: Int = 0,
        itemId: String = category.items.first().id,
    ) = RecordedActivity(
        id = "00000000-0000-4000-8000-${at.toString().padStart(12, '0')}",
        userId = "test-user", feature = "islamic_study", type = type,
        entityId = if (type == "item_reviewed") itemId else category.id,
        occurredAt = at, localDate = DAY, timezone = "Asia/Tashkent", source = "user", schemaVersion = 1,
        properties = buildJsonObject {
            put("kind", category.kind.id); put("category_id", category.id); put("title_key", category.titleKey)
            put("item_count", category.items.size); put("completed_count", count)
            if (type != "study_started") { put("item_id", itemId); put("learned", learned) }
        },
    )

    private companion object { const val DAY = "2026-09-05" }
}
