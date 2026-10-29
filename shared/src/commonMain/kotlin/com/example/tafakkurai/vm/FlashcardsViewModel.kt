package com.example.tafakkurai.vm

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tafakkurai.db.Deck
import com.example.tafakkurai.db.Flashcard
import com.example.tafakkurai.flashcards.DeckStats
import com.example.tafakkurai.flashcards.FlashcardStore
import com.example.tafakkurai.flashcards.Rating
import com.example.tafakkurai.flashcards.ReviewDirection
import com.example.tafakkurai.flashcards.ReviewFilter
import com.example.tafakkurai.surfaces.session.SurfaceSessionRepository
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.random.Random

/** One graded card in the session, for the end-of-session summary. */
data class SessionEntry(val card: Flashcard, val rating: Rating)

/** Drives deck list, card editing, and an Anki-style FSRS review session. */
class FlashcardsViewModel(
    private val store: FlashcardStore,
    private val surfaces: SurfaceSessionRepository? = null,
) : ViewModel() {

    var decks by mutableStateOf<List<Pair<Deck, DeckStats>>>(emptyList())
        private set
    var cards by mutableStateOf<List<Flashcard>>(emptyList())
        private set

    // review session
    var queue by mutableStateOf<List<Flashcard>>(emptyList())
        private set
    var index by mutableStateOf(0)
        private set
    var revealed by mutableStateOf(false)
    var flippedCard by mutableStateOf(false) // back shown as question (BACK_FRONT / MIXED)
        private set
    var history by mutableStateOf<List<SessionEntry>>(emptyList())
        private set
    private var direction = ReviewDirection.FRONT_BACK
    private var surfaceSessionId: String? = null
    private var sessionDeckId = ""
    var errorKey by mutableStateOf<String?>(null)
        private set

    init {
        surfaces?.let { repository ->
            viewModelScope.launch {
                repository.sessions.collect { sessions ->
                    val id = surfaceSessionId
                    if (id != null && sessions.none { it.id == id } && !finished) {
                        surfaceSessionId = null
                        queue = emptyList()
                    }
                }
            }
        }
    }

    val current: Flashcard? get() = queue.getOrNull(index)
    val finished: Boolean get() = queue.isNotEmpty() && index >= queue.size

    fun loadDecks(subjectId: String) {
        decks = store.decks(subjectId).map { it to store.stats(it.id) }
    }

    fun createDeck(subjectId: String, name: String) {
        if (name.isBlank()) return
        store.createDeck(subjectId, name.trim())
        loadDecks(subjectId)
    }

    fun deleteDeck(subjectId: String, deckId: String) {
        store.deleteDeck(deckId)
        loadDecks(subjectId)
    }

    fun loadCards(deckId: String) { cards = store.cards(deckId) }

    fun addCard(deckId: String, front: String, back: String, tags: String) {
        if (front.isBlank() || back.isBlank()) return
        store.addCard(deckId, front.trim(), back.trim(), tags.trim())
        loadCards(deckId)
    }

    fun updateCard(deckId: String, id: String, front: String, back: String, tags: String) {
        store.updateCard(id, front.trim(), back.trim(), tags.trim())
        loadCards(deckId)
    }

    fun toggleStar(deckId: String, card: Flashcard) {
        store.setStarred(card.id, card.starred == 0L)
        loadCards(deckId)
    }

    fun toggleIgnore(deckId: String, card: Flashcard) {
        store.setIgnored(card.id, card.ignored == 0L)
        loadCards(deckId)
    }

    fun deleteCard(deckId: String, id: String) {
        store.deleteCard(id)
        loadCards(deckId)
    }

    // session ------------------------------------------------------------
    fun startSession(
        deckId: String,
        filter: ReviewFilter,
        direction: ReviewDirection = ReviewDirection.FRONT_BACK,
        shuffle: Boolean = false,
    ) {
        sessionDeckId = deckId
        this.direction = direction
        val route = "review:$deckId:${filter.name}:${direction.name}"
        val active = surfaces?.find("review", route)
        if (active != null) {
            val saved = runCatching { Json.decodeFromString<FlashcardSessionCheckpoint>(active.checkpoint) }.getOrNull()
            val available = store.cards(deckId).associateBy { it.id }
            if (saved != null && saved.queueIds.all { available[it]?.ignored == 0L }) {
                queue = saved.queueIds.map { available.getValue(it) }
                index = saved.index.coerceIn(0, queue.size)
                history = saved.history.mapNotNull { entry ->
                    available[entry.cardId]?.let { card ->
                        Rating.entries.firstOrNull { it.value == entry.rating }?.let { SessionEntry(card, it) }
                    }
                }
                flippedCard = saved.flipped
                revealed = false
                surfaceSessionId = active.id
                errorKey = null
                return
            }
            surfaces?.end(active.id)
        }
        queue = store.queue(deckId, filter, shuffle)
        index = 0
        revealed = false
        history = emptyList()
        rollFlip()
        if (queue.isNotEmpty() && surfaces != null) {
            surfaceSessionId = surfaces.startProgress("review", "flashcards.review.title", route, 0, queue.size,
                checkpoint = checkpoint(queue, 0, emptyList(), flippedCard))?.id
            if (surfaceSessionId == null) {
                queue = emptyList()
                errorKey = "surfaces.session.save_failed"
                return
            }
        }
        errorKey = null
    }

    private fun rollFlip() {
        flippedCard = when (direction) {
            ReviewDirection.FRONT_BACK -> false
            ReviewDirection.BACK_FRONT -> true
            ReviewDirection.MIXED -> Random.nextBoolean()
        }
    }

    fun previewLabel(rating: Rating): String = current?.let { store.previewLabel(it, rating) } ?: ""

    fun grade(rating: Rating) {
        val card = current ?: return
        if (!revealed) return
        val nextHistory = history + SessionEntry(card, rating)
        // Again puts the card back at the end of this session, like Anki learning steps.
        val nextQueue = if (rating == Rating.AGAIN) queue + card else queue
        val nextIndex = index + 1
        val nextFlip = when (direction) {
            ReviewDirection.FRONT_BACK -> false
            ReviewDirection.BACK_FRONT -> true
            ReviewDirection.MIXED -> Random.nextBoolean()
        }
        val id = surfaceSessionId
        val committed = if (surfaces != null && id != null) {
            surfaces.commitProgress(id, nextIndex, nextQueue.size,
                checkpoint(nextQueue, nextIndex, nextHistory, nextFlip)) { store.grade(card, rating) }
        } else if (surfaces != null) false else runCatching { store.grade(card, rating) }.isSuccess
        if (!committed) {
            errorKey = "surfaces.session.save_failed"
            return
        }
        val currentCards = store.cards(sessionDeckId).associateBy { it.id }
        queue = nextQueue.map { currentCards[it.id] ?: it }
        history = nextHistory
        index = nextIndex
        revealed = false
        flippedCard = nextFlip
        errorKey = null
    }

    fun sessionCounts(): Map<Rating, Int> = history.groupingBy { it.rating }.eachCount()

    private fun checkpoint(queue: List<Flashcard>, index: Int, history: List<SessionEntry>, flipped: Boolean): String =
        Json.encodeToString(FlashcardSessionCheckpoint.serializer(), FlashcardSessionCheckpoint(
            queue.map { it.id }, index, history.map { FlashcardSessionGrade(it.card.id, it.rating.value) }, flipped,
        ))
}

@Serializable
private data class FlashcardSessionCheckpoint(
    val queueIds: List<String>,
    val index: Int,
    val history: List<FlashcardSessionGrade>,
    val flipped: Boolean,
)

@Serializable
private data class FlashcardSessionGrade(val cardId: String, val rating: Int)
