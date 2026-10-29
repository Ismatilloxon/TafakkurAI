package com.example.tafakkurai.learning.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.learning.domain.*
import com.example.tafakkurai.prayer.deviceDateKey
import com.example.tafakkurai.sync.ActivityLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Immutable starts and reviews are the source of truth; sync transports the same facts. */
class IslamicStudyStore(
    private val db: TafakkurDb,
    private val activity: ActivityLog,
    private val localDate: () -> String = ::deviceDateKey,
    remoteChanges: Flow<Set<String>> = emptyFlow(),
    scope: CoroutineScope? = null,
) : IslamicStudyRepository {
    private val q get() = db.islamicStudyQueries
    override var revision by mutableStateOf(0)
        private set
    override var progress: Map<String, StudyProgress> by mutableStateOf(emptyMap())
        private set
    override var loadFailed by mutableStateOf(false)
        private set

    init {
        refresh(localDate())
        scope?.launch(start = CoroutineStart.UNDISPATCHED) {
            remoteChanges.collect { tables ->
                if (tables.any { it in TABLES }) refresh(localDate())
            }
        }
    }

    override fun refresh(localDate: String) {
        val result = runCatching {
            val learned = q.selectLearned().executeAsList()
            q.selectStarts().executeAsList().groupBy { "${it.kind}:${it.categoryId}" }
                .mapNotNull { (key, starts) ->
                    val start = starts.minBy { it.startedAt }
                    val kind = StudyKind.entries.find { it.id == start.kind } ?: return@mapNotNull null
                    val category = IslamicStudyCatalog.category(kind, start.categoryId) ?: return@mapNotNull null
                    val scopeIds = category.items.mapTo(hashSetOf()) { it.id }
                    val reviews = learned.filter { it.kind == kind.id && it.categoryId == category.id && it.itemId in scopeIds }
                    key to StudyProgress(kind, category.id, start.startedAt,
                        reviews.mapTo(linkedSetOf()) { it.itemId },
                        reviews.filter { it.localDate == localDate }.mapTo(linkedSetOf()) { it.itemId })
                }.toMap()
        }
        result.onSuccess { progress = it }
        loadFailed = result.isFailure
        revision++
    }

    override fun start(category: StudyCategory, command: StudyCommand): Boolean {
        if (!valid(category, command)) return false
        return persist(command.localDate) {
            if (q.selectStart(category.kind.id, category.id, command.localDate).executeAsOneOrNull() != null) return@persist
            check(db.activityEventQueries.selectById(command.id).executeAsOneOrNull() == null)
            q.insertStart(category.kind.id, category.id, command.localDate, command.id, command.occurredAt, command.timezone)
            append(category, command, "study_started", completedCount = 0)
        }
    }

    override fun review(category: StudyCategory, itemId: String, learned: Boolean, command: StudyCommand): Boolean {
        if (!valid(category, command) || category.items.none { it.id == itemId }) return false
        return persist(command.localDate) {
            check(q.selectStart(category.kind.id, category.id, command.localDate).executeAsOneOrNull() != null)
            val existing = q.selectReview(command.id).executeAsOneOrNull()
            if (existing != null) {
                check(existing.kind == category.kind.id && existing.categoryId == category.id &&
                    existing.itemId == itemId && existing.learned == (if (learned) 1L else 0L) &&
                    existing.occurredAt == command.occurredAt && existing.localDate == command.localDate &&
                    existing.timezone == command.timezone)
                return@persist
            }
            val studied = q.selectDayLearned(category.kind.id, category.id, command.localDate).executeAsList().toSet()
            // Reopening a completed card on the same day must not create another award.
            if (learned && itemId in studied) return@persist
            check(db.activityEventQueries.selectById(command.id).executeAsOneOrNull() == null)
            q.insertReview(command.id, category.kind.id, category.id, itemId, if (learned) 1L else 0L,
                command.occurredAt, command.localDate, command.timezone)
            val count = (studied + if (learned) setOf(itemId) else emptySet()).size
            append(category, command,
                if (learned && count == category.items.size) "study_completed" else "item_reviewed",
                itemId, learned, count)
        }
    }

    private fun append(category: StudyCategory, command: StudyCommand, type: String,
        itemId: String? = null, learned: Boolean = false, completedCount: Int) {
        check(activity.record(
            feature = "islamic_study", type = type, entityId = if (type == "item_reviewed") itemId else category.id,
            eventId = command.id, occurredAtOverride = command.occurredAt,
            localDateOverride = command.localDate, timezoneOverride = command.timezone,
            properties = buildJsonObject {
                put("kind", category.kind.id)
                put("category_id", category.id)
                put("title_key", category.titleKey)
                put("item_count", category.items.size)
                put("completed_count", completedCount)
                if (itemId != null) { put("item_id", itemId); put("learned", learned) }
            },
        ))
    }

    private fun persist(date: String, write: () -> Unit): Boolean {
        val saved = runCatching { db.transaction {
            // A review session may atomically save its queue checkpoint around this write.
            // Publish only when the outermost source transaction has actually committed.
            afterCommit { refresh(date) }
            afterRollback { activity.refresh(); refresh(date) }
            write()
        } }.isSuccess
        if (!saved) { activity.refresh(); refresh(date) }
        return saved
    }

    private fun valid(category: StudyCategory, command: StudyCommand): Boolean =
        IslamicStudyCatalog.category(category.kind, category.id) == category && category.items.isNotEmpty() &&
            command.occurredAt > 0L && DATE.matches(command.localDate) && UUID.matches(command.id) &&
            command.timezone.isNotBlank() && command.timezone.length <= 64

    private companion object {
        val DATE = Regex("\\d{4}-\\d{2}-\\d{2}")
        val UUID = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
        val TABLES = setOf("islamicStudyStart", "islamicStudyReview")
    }
}
