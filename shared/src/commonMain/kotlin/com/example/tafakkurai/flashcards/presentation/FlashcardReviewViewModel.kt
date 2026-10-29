package com.example.tafakkurai.flashcards.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tafakkurai.db.Flashcard
import com.example.tafakkurai.flashcards.FlashcardDeckStore
import com.example.tafakkurai.flashcards.FlashcardStore
import com.example.tafakkurai.flashcards.GradeReceipt
import com.example.tafakkurai.flashcards.Rating
import com.example.tafakkurai.flashcards.ReviewDirection
import com.example.tafakkurai.flashcards.ReviewFilter
import com.example.tafakkurai.flashcards.domain.CardFontScale
import com.example.tafakkurai.flashcards.domain.DeckStudySettings
import com.example.tafakkurai.flashcards.domain.FlashcardMemory
import com.example.tafakkurai.flashcards.domain.GradeDistribution
import com.example.tafakkurai.flashcards.epochMillis
import com.example.tafakkurai.surfaces.session.SurfaceSessionRepository
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt
import kotlin.random.Random

/** Which cards a review route studies. */
sealed interface ReviewScope {
    val routeKey: String

    data class Deck(val deckId: String, val ahead: Boolean) : ReviewScope {
        override val routeKey: String get() = if (ahead) "$deckId:AHEAD" else deckId
    }

    /** Every due card in every active deck of a subject (the home "Study N cards" button). */
    data class AllDue(val subjectId: String) : ReviewScope {
        override val routeKey: String get() = "$ALL_PREFIX$subjectId"
    }

    companion object {
        const val ALL_PREFIX = "all~"

        /** Parses the part after `review:`. Older routes carried filter/direction; they are ignored. */
        fun parse(value: String): ReviewScope {
            val parts = value.split(":")
            val head = parts.first()
            return if (head.startsWith(ALL_PREFIX)) AllDue(head.removePrefix(ALL_PREFIX))
            else Deck(head, ahead = parts.getOrNull(1) == "AHEAD")
        }
    }
}

enum class ReviewPhase { LOADING, EMPTY, STUDYING, COMPLETE }

data class ReviewCardUi(
    val id: String,
    val question: String,
    val answer: String,
    val note: String,
    val tags: List<String>,
)

data class SessionSummaryUi(
    val reviewed: Int,
    val again: Int,
    val hard: Int,
    val good: Int,
    val easy: Int,
    val accuracyPercent: Int?,
    val grade: GradeDistribution,
)

data class FlashcardReviewState(
    val phase: ReviewPhase = ReviewPhase.LOADING,
    val deckId: String? = null,
    val title: String = "",
    val current: ReviewCardUi? = null,
    val revealed: Boolean = false,
    val position: Int = 0,
    val total: Int = 0,
    /** Ratings given so far, in order, for the segmented progress bar. */
    val outcomes: List<Rating> = emptyList(),
    val intervals: Map<Rating, String> = emptyMap(),
    val canUndo: Boolean = false,
    val fontScale: CardFontScale = CardFontScale.MEDIUM,
    val autoFlipSeconds: Int = 0,
    val lastRating: Rating? = null,
    val errorKey: String? = null,
    val summary: SessionSummaryUi? = null,
)

sealed interface FlashcardReviewEvent {
    data object Start : FlashcardReviewEvent
    data object Reveal : FlashcardReviewEvent
    data class Rate(val rating: Rating) : FlashcardReviewEvent
    data object Undo : FlashcardReviewEvent
    data object StudyAgain : FlashcardReviewEvent
}

/** Runs one FSRS review session; every rating is saved before the next card shows. */
class FlashcardReviewViewModel(
    private val scope: ReviewScope,
    private val store: FlashcardStore,
    private val decks: FlashcardDeckStore,
    private val surfaces: SurfaceSessionRepository? = null,
    private val now: () -> Long = ::epochMillis,
    private val random: Random = Random.Default,
) : ViewModel() {

    var state by mutableStateOf(FlashcardReviewState())
        private set

    private val route = "review:${scope.routeKey}"
    private var settings = DeckStudySettings()
    private var queue: List<Flashcard> = emptyList()
    private var index = 0
    private var history: List<Pair<String, Rating>> = emptyList()
    private var flipped = false
    private var notes: Map<String, String> = emptyMap()
    private var undo: List<UndoFrame> = emptyList()
    private var surfaceSessionId: String? = null

    private class UndoFrame(
        val receipt: GradeReceipt,
        val queue: List<Flashcard>,
        val index: Int,
        val history: List<Pair<String, Rating>>,
        val flipped: Boolean,
    )

    init {
        surfaces?.let { repository ->
            viewModelScope.launch {
                repository.sessions.collect { sessions ->
                    val id = surfaceSessionId
                    // Ended from the Live Activity or widget: stop here too.
                    if (id != null && sessions.none { it.id == id } && state.phase == ReviewPhase.STUDYING) {
                        surfaceSessionId = null
                        complete()
                    }
                }
            }
        }
    }

    fun onEvent(event: FlashcardReviewEvent) {
        when (event) {
            FlashcardReviewEvent.Start -> if (state.phase == ReviewPhase.LOADING) start(resume = true)
            FlashcardReviewEvent.Reveal -> if (state.phase == ReviewPhase.STUDYING) state = state.copy(revealed = true)
            is FlashcardReviewEvent.Rate -> rate(event.rating)
            FlashcardReviewEvent.Undo -> undoLast()
            // Re-studies exactly the cards of the finished session, even though they are not due.
            FlashcardReviewEvent.StudyAgain -> start(resume = false, cardIds = history.map { it.first }.distinct())
        }
    }

    private fun start(resume: Boolean, cardIds: List<String> = emptyList()) {
        val title: String
        when (scope) {
            is ReviewScope.Deck -> {
                settings = decks.profile(scope.deckId).settings
                title = store.deckById(scope.deckId)?.name.orEmpty()
                notes = store.notes(scope.deckId)
            }
            is ReviewScope.AllDue -> {
                settings = DeckStudySettings(cardsPerSession = DeckStudySettings.MAX_SESSION_SIZE)
                title = ""
                notes = store.decks(scope.subjectId).flatMap { store.notes(it.id).entries }.associate { it.key to it.value }
            }
        }
        undo = emptyList()
        val active = surfaces?.find("review", route)
        if (resume && active != null && restore(active.checkpoint)) {
            surfaceSessionId = active.id
            publish(title)
            return
        }
        active?.let { surfaces?.end(it.id) }
        queue = if (cardIds.isEmpty()) buildQueue() else cardIds.mapNotNull { store.cardById(it) }.filter { it.ignored == 0L }
        index = 0
        history = emptyList()
        flipped = rollFlip()
        if (queue.isNotEmpty() && surfaces != null) {
            surfaceSessionId = surfaces.startProgress(
                "review", "flashcards.review.title", route, 0, queue.size,
                checkpoint = checkpoint(queue, 0, history, flipped),
            )?.id
            if (surfaceSessionId == null) {
                queue = emptyList()
                state = state.copy(phase = ReviewPhase.EMPTY, title = title, errorKey = "surfaces.session.save_failed")
                return
            }
        }
        publish(title)
    }

    private fun buildQueue(): List<Flashcard> = when (scope) {
        is ReviewScope.Deck -> {
            val mode = if (scope.ahead) ReviewFilter.ALL else settings.mode
            val picked = store.queue(scope.deckId, mode, settings.shuffle)
            val ordered = if (scope.ahead) picked.sortedBy { it.due } else picked
            ordered.take(settings.cardsPerSession)
        }
        is ReviewScope.AllDue -> {
            val profiles = decks.profiles(scope.subjectId)
            store.decks(scope.subjectId)
                .filterNot { profiles[it.id]?.paused == true }
                .flatMap { store.queue(it.id, ReviewFilter.DUE) }
                .sortedBy { it.due }
                .take(settings.cardsPerSession)
        }
    }

    private fun restore(raw: String): Boolean {
        val saved = runCatching { Json.decodeFromString<ReviewCheckpoint>(raw) }.getOrNull() ?: return false
        val cards = saved.queueIds.map { store.cardById(it) ?: return false }
        if (cards.any { it.ignored == 1L }) return false
        queue = cards
        index = saved.index.coerceIn(0, cards.size)
        history = saved.history.mapNotNull { grade ->
            Rating.entries.firstOrNull { it.value == grade.rating }?.let { grade.cardId to it }
        }
        flipped = saved.flipped
        return true
    }

    private fun rate(rating: Rating) {
        val s = state
        if (s.phase != ReviewPhase.STUDYING || !s.revealed) return
        val card = queue.getOrNull(index) ?: return
        val nextHistory = history + (card.id to rating)
        // Again returns the card to the end of this session, like Anki's learning steps.
        val nextQueue = if (rating == Rating.AGAIN) queue + card else queue
        val nextIndex = index + 1
        val nextFlip = rollFlip()
        var receipt: GradeReceipt? = null
        val committed = commit(nextQueue, nextIndex, nextHistory, nextFlip) { receipt = store.gradeWithReceipt(card, rating) }
        val saved = receipt
        if (!committed || saved == null) {
            state = s.copy(errorKey = "surfaces.session.save_failed")
            return
        }
        undo = (undo + UndoFrame(saved, queue, index, history, flipped)).takeLast(MAX_UNDO)
        queue = refreshed(nextQueue, card.id)
        index = nextIndex
        history = nextHistory
        flipped = nextFlip
        if (index >= queue.size) complete(lastRating = rating) else publish(s.title, lastRating = rating)
    }

    private fun undoLast() {
        if (state.phase != ReviewPhase.STUDYING) return
        val frame = undo.lastOrNull() ?: return
        val committed = commit(frame.queue, frame.index, frame.history, frame.flipped) { store.undoGrade(frame.receipt) }
        if (!committed) {
            state = state.copy(errorKey = "surfaces.session.save_failed")
            return
        }
        undo = undo.dropLast(1)
        queue = refreshed(frame.queue, frame.receipt.before.id)
        index = frame.index
        history = frame.history
        flipped = frame.flipped
        publish(state.title, revealed = true)
    }

    /** Source write and resumable checkpoint commit together, or neither does. */
    private fun commit(
        nextQueue: List<Flashcard>,
        nextIndex: Int,
        nextHistory: List<Pair<String, Rating>>,
        nextFlip: Boolean,
        write: () -> Unit,
    ): Boolean {
        val id = surfaceSessionId
        return when {
            surfaces != null && id != null -> surfaces.commitProgress(
                id, nextIndex, nextQueue.size, checkpoint(nextQueue, nextIndex, nextHistory, nextFlip), write,
            )
            surfaces != null -> false
            else -> runCatching(write).isSuccess
        }
    }

    private fun refreshed(cards: List<Flashcard>, changedId: String): List<Flashcard> {
        val fresh = store.cardById(changedId) ?: return cards
        return cards.map { if (it.id == changedId) fresh else it }
    }

    private fun publish(title: String, lastRating: Rating? = null, revealed: Boolean = false) {
        val card = queue.getOrNull(index)
        if (card == null) {
            state = state.copy(phase = ReviewPhase.EMPTY, title = title, current = null, errorKey = null)
            return
        }
        val question = if (flipped) card.back else card.front
        val answer = if (flipped) card.front else card.back
        state = FlashcardReviewState(
            phase = ReviewPhase.STUDYING,
            deckId = (scope as? ReviewScope.Deck)?.deckId,
            title = title,
            current = ReviewCardUi(
                id = card.id,
                question = question,
                answer = answer,
                note = notes[card.id].orEmpty(),
                tags = card.tags.split(',').map { it.trim() }.filter { it.isNotEmpty() && ':' !in it },
            ),
            revealed = revealed,
            position = index,
            total = queue.size,
            outcomes = history.map { it.second },
            intervals = Rating.entries.associateWith { store.previewLabel(card, it) },
            canUndo = undo.isNotEmpty(),
            fontScale = settings.fontScale,
            autoFlipSeconds = settings.autoFlipSeconds,
            lastRating = lastRating,
        )
    }

    private fun complete(lastRating: Rating? = null) {
        val counts = history.groupingBy { it.second }.eachCount()
        val reviewed = history.size
        val again = counts[Rating.AGAIN] ?: 0
        val t = now()
        val cards = when (scope) {
            is ReviewScope.Deck -> store.cards(scope.deckId)
            is ReviewScope.AllDue -> store.cardsForSubject(scope.subjectId)
        }
        state = state.copy(
            phase = ReviewPhase.COMPLETE,
            current = null,
            revealed = false,
            position = index,
            outcomes = history.map { it.second },
            canUndo = false,
            lastRating = lastRating,
            errorKey = null,
            summary = SessionSummaryUi(
                reviewed = reviewed,
                again = again,
                hard = counts[Rating.HARD] ?: 0,
                good = counts[Rating.GOOD] ?: 0,
                easy = counts[Rating.EASY] ?: 0,
                accuracyPercent = if (reviewed == 0) null else ((reviewed - again) * 100.0 / reviewed).roundToInt(),
                grade = FlashcardMemory.distribution(cards.map { it.memory() }, t),
            ),
        )
    }

    private fun rollFlip(): Boolean = when (settings.direction) {
        ReviewDirection.FRONT_BACK -> false
        ReviewDirection.BACK_FRONT -> true
        ReviewDirection.MIXED -> random.nextBoolean()
    }

    private fun checkpoint(queue: List<Flashcard>, index: Int, history: List<Pair<String, Rating>>, flipped: Boolean): String =
        Json.encodeToString(
            ReviewCheckpoint.serializer(),
            ReviewCheckpoint(queue.map { it.id }, index, history.map { ReviewGrade(it.first, it.second.value) }, flipped),
        )

    private companion object {
        const val MAX_UNDO = 20
    }
}

/** Same JSON shape the previous review screen saved, so in-progress sessions survive the update. */
@Serializable
private data class ReviewCheckpoint(
    val queueIds: List<String>,
    val index: Int,
    val history: List<ReviewGrade>,
    val flipped: Boolean,
)

@Serializable
private data class ReviewGrade(val cardId: String, val rating: Int)
