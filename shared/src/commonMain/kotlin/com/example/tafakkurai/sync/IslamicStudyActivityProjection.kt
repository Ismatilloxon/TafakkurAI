package com.example.tafakkurai.sync

import com.example.tafakkurai.learning.domain.IslamicStudyCatalog
import com.example.tafakkurai.learning.domain.StudyKind
import kotlinx.serialization.json.jsonPrimitive

/** A day's study keeps its real start time while review events advance the same plan row. */
internal fun projectIslamicStudyActivities(
    events: List<RecordedActivity>,
    localDate: String,
): List<ActivityPlanProjection> = events.asSequence()
    .filter { it.localDate == localDate && it.isValidIslamicStudyActivity() }
    .distinctBy { it.id }
    .groupBy { "study:${it.studyProperty("kind")}:${it.studyProperty("category_id")}" }
    .map { (route, activities) ->
        val ordered = activities.sortedWith(compareBy<RecordedActivity> { it.occurredAt }.thenBy { it.id })
        val started = ordered.firstOrNull { it.type == "study_started" } ?: ordered.first()
        // Devices can learn disjoint parts of one scope while offline. No device then
        // observes a final card locally, but the merged immutable facts still finish it.
        val learnedItems = activities.asSequence()
            .filter { it.type != "study_started" && it.studyProperty("learned") == "true" }
            .mapNotNull { it.studyProperty("item_id") }
            .toSet()
        val allItemsLearned = learnedItems.size == started.studyProperty("item_count")!!.toInt()
        ActivityPlanProjection(
            id = started.id,
            planKey = route,
            titleKey = started.studyProperty("title_key")!!,
            aspect = if (started.studyProperty("kind") == "arabic") "educational" else "spiritual",
            completed = allItemsLearned || activities.any { it.type == "study_completed" },
            occurredAt = started.occurredAt,
            route = route,
        )
    }

/** Resolve remote identifiers through the bundled catalog before displaying or scoring them. */
internal fun RecordedActivity.isValidIslamicStudyActivity(): Boolean {
    if (feature != "islamic_study" || type !in STUDY_ACTIVITY_TYPES) return false
    val kind = StudyKind.entries.firstOrNull { it.id == studyProperty("kind") } ?: return false
    val category = IslamicStudyCatalog.category(kind, studyProperty("category_id") ?: return false)
        ?: return false
    if (studyProperty("title_key") != category.titleKey) return false
    val total = studyProperty("item_count")?.toIntOrNull() ?: return false
    val completed = studyProperty("completed_count")?.toIntOrNull() ?: return false
    if (total != category.items.size || completed !in 0..total) return false
    if (type == "study_started") return true
    if (category.items.none { it.id == studyProperty("item_id") }) return false
    if (studyProperty("learned") !in setOf("true", "false")) return false
    return type != "study_completed" || (completed == total && studyProperty("learned") == "true")
}

internal fun RecordedActivity.studyProperty(name: String): String? =
    runCatching { properties[name]?.jsonPrimitive?.content }.getOrNull()?.takeIf { it.isNotBlank() }

private val STUDY_ACTIVITY_TYPES = setOf("study_started", "item_reviewed", "study_completed")
