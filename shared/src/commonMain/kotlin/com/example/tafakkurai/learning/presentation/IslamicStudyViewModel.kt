package com.example.tafakkurai.learning.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tafakkurai.flashcards.epochMillis
import com.example.tafakkurai.i18n.LanguageStore
import com.example.tafakkurai.i18n.Strings
import com.example.tafakkurai.learning.domain.*
import com.example.tafakkurai.prayer.deviceTimeZoneId
import com.example.tafakkurai.sleep.SleepTime
import com.example.tafakkurai.sync.activityUuidV4
import com.example.tafakkurai.surfaces.session.SurfaceSessionRepository
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class StudySession(
    val category: StudyCategory,
    val queue: List<StudyItem>,
    val index: Int = 0,
    val revealed: Boolean = false,
    val completed: Boolean = false,
    val learnedCount: Int = 0,
    val total: Int = category.items.size,
    val localDate: String = "",
) {
    val currentItem: StudyItem? get() = queue.getOrNull(index)
}

data class IslamicStudyUiState(
    val query: String,
    val categories: List<StudyCategory>,
    val progress: Map<String, StudyProgress>,
    val category: StudyCategory?,
    val session: StudySession?,
    val loadFailed: Boolean,
    val feedbackKey: String?,
)

sealed interface IslamicStudyEvent {
    data class OpenLibrary(val kind: StudyKind) : IslamicStudyEvent
    data class Search(val query: String) : IslamicStudyEvent
    data class OpenCategory(val kind: StudyKind, val categoryId: String) : IslamicStudyEvent
    data object Start : IslamicStudyEvent
    data object Reveal : IslamicStudyEvent
    data class Rate(val learned: Boolean) : IslamicStudyEvent
    data object RetryPending : IslamicStudyEvent
    data object Refresh : IslamicStudyEvent
    data object RestartReview : IslamicStudyEvent
}

/** Screen navigation previews a scope; only explicit Start records a learning intention. */
class IslamicStudyViewModel(
    private val repository: IslamicStudyRepository,
    private val languages: LanguageStore,
    private val now: () -> Long = ::epochMillis,
    private val dateAt: (Long) -> String = { SleepTime.dateKeyOf(it) },
    private val timezone: () -> String = ::deviceTimeZoneId,
    private val newId: () -> String = ::activityUuidV4,
    private val surfaces: SurfaceSessionRepository? = null,
) : ViewModel() {
    private var kind by mutableStateOf(StudyKind.QURAN_MEANING)
    private var query by mutableStateOf("")
    private var category by mutableStateOf<StudyCategory?>(null)
    private var session by mutableStateOf<StudySession?>(null)
    private var feedbackKey by mutableStateOf<String?>(null)
    private var pendingStart: StudyCommand? = null
    private var pendingReview: Pair<Boolean, StudyCommand>? = null
    private var surfaceSessionId: String? = null

    init {
        surfaces?.let { source ->
            viewModelScope.launch {
                source.sessions.collect { active ->
                    val id = surfaceSessionId
                    if (id != null && active.none { it.id == id } && session?.completed != true) {
                        session = null
                        surfaceSessionId = null
                        pendingReview = null
                    }
                }
            }
        }
    }

    val state: IslamicStudyUiState get() {
        repository.revision
        val strings = Strings.of(languages.current)
        val needle = query.trim().lowercase()
        val categories = IslamicStudyCatalog.categories.filter { candidate ->
            candidate.kind == kind && (needle.isBlank() ||
                needle in strings[candidate.titleKey].lowercase() ||
                candidate.items.any { needle in it.arabic || needle in strings[it.meaningKey].lowercase() })
        }
        return IslamicStudyUiState(query, categories, repository.progress, category, session,
            repository.loadFailed, feedbackKey)
    }

    fun progress(category: StudyCategory): StudyProgress? = repository.progress["${category.kind.id}:${category.id}"]

    fun onEvent(event: IslamicStudyEvent) {
        when (event) {
            is IslamicStudyEvent.OpenLibrary -> {
                kind = event.kind
                query = ""
                category = null
                session = null
                surfaceSessionId = null
                pendingStart = null
                pendingReview = null
                feedbackKey = null
                repository.refresh(dateAt(now()))
            }
            is IslamicStudyEvent.Search -> query = event.query.take(120)
            is IslamicStudyEvent.OpenCategory -> {
                kind = event.kind
                val next = IslamicStudyCatalog.category(event.kind, event.categoryId)
                if (category != next) {
                    session = null
                    pendingStart = null
                    pendingReview = null
                }
                category = next
                if (session == null) surfaceSessionId = null
                feedbackKey = when {
                    next == null -> "study.not_found"
                    pendingReview != null || pendingStart != null -> "study.save_failed"
                    else -> null
                }
                repository.refresh(dateAt(now()))
                if (next != null && session == null) restore(next)
            }
            IslamicStudyEvent.Start -> start(false)
            IslamicStudyEvent.RestartReview -> start(true)
            IslamicStudyEvent.Reveal -> session = session?.copy(revealed = true)
            is IslamicStudyEvent.Rate -> rate(event.learned)
            IslamicStudyEvent.RetryPending -> pendingReview?.let { rate(it.first) }
            IslamicStudyEvent.Refresh -> {
                repository.refresh(dateAt(now()))
                feedbackKey = if (repository.loadFailed) "study.load_failed" else null
            }
        }
    }

    private fun command(): StudyCommand {
        val stamp = now()
        return StudyCommand(newId(), stamp, dateAt(stamp), timezone())
    }

    private fun start(reviewAll: Boolean) {
        val selected = category ?: return
        val command = pendingStart ?: command().also { pendingStart = it }
        if (!repository.start(selected, command)) {
            feedbackKey = "study.save_failed"
            return
        }
        pendingStart = null
        pendingReview = null
        val studied = progress(selected)?.reviewedToday.orEmpty()
        val remaining = selected.items.filter { it.id !in studied }
        val queue = if (reviewAll || remaining.isEmpty()) selected.items else remaining
        val next = StudySession(selected, queue, learnedCount = if (reviewAll || remaining.isEmpty()) 0 else studied.size,
            localDate = command.localDate)
        if (surfaces != null) {
            surfaceSessionId = surfaces.startProgress("review", selected.titleKey,
                "study:${selected.kind.id}:${selected.id}", next.learnedCount, next.total,
                checkpoint = encode(next))?.id
            if (surfaceSessionId == null) {
                feedbackKey = "study.save_failed"
                return
            }
        }
        session = next
        feedbackKey = null
    }

    private fun rate(learned: Boolean) {
        val active = session?.takeIf { it.revealed && !it.completed } ?: return
        val item = active.currentItem ?: return
        val pending = pendingReview ?: (learned to command()).also { pendingReview = it }
        // A failed grade retains its original identity and payload until a successful retry.
        val grade = pending.first
        val command = pending.second
        val next = if (active.localDate != command.localDate) {
            repository.refresh(command.localDate)
            val studied = progress(active.category)?.reviewedToday.orEmpty() + if (grade) setOf(item.id) else emptySet()
            val remaining = active.category.items.filter { it.id !in studied }
            StudySession(active.category, remaining, learnedCount = studied.size,
                completed = remaining.isEmpty(), localDate = command.localDate)
        } else if (grade) {
            val nextIndex = active.index + 1
            active.copy(index = nextIndex, revealed = false,
                learnedCount = (active.learnedCount + 1).coerceAtMost(active.total),
                completed = nextIndex >= active.queue.size)
        } else {
            val remaining = active.queue.drop(active.index + 1) + item
            active.copy(queue = remaining, index = 0, revealed = false)
        }
        val sourceWrite = {
            check(repository.start(active.category, command.copy(id = newId())))
            check(repository.review(active.category, item.id, grade, command))
        }
        val id = surfaceSessionId
        val committed = if (surfaces != null && id != null) {
            surfaces.commitProgress(id, next.learnedCount, next.total, encode(next), sourceWrite)
        } else if (surfaces != null) false else runCatching(sourceWrite).isSuccess
        if (!committed) {
            feedbackKey = "study.save_failed"
            return
        }
        pendingReview = null
        session = next
        feedbackKey = null
    }

    private fun encode(session: StudySession): String = Json.encodeToString(StudySurfaceCheckpoint.serializer(),
        StudySurfaceCheckpoint(session.queue.map { it.id }, session.index, session.learnedCount, session.localDate))

    private fun restore(category: StudyCategory) {
        val saved = surfaces?.find("review", "study:${category.kind.id}:${category.id}") ?: return
        val checkpoint = runCatching { Json.decodeFromString<StudySurfaceCheckpoint>(saved.checkpoint) }.getOrNull()
        val items = category.items.associateBy { it.id }
        if (checkpoint == null || checkpoint.queueIds.any { it !in items } ||
            checkpoint.index !in checkpoint.queueIds.indices || checkpoint.learnedCount !in 0 until category.items.size) {
            surfaces.end(saved.id)
            return
        }
        session = StudySession(category, checkpoint.queueIds.map { items.getValue(it) }, checkpoint.index,
            learnedCount = checkpoint.learnedCount, localDate = checkpoint.localDate)
        surfaceSessionId = saved.id
    }
}

@Serializable
private data class StudySurfaceCheckpoint(
    val queueIds: List<String>, val index: Int, val learnedCount: Int, val localDate: String,
)
