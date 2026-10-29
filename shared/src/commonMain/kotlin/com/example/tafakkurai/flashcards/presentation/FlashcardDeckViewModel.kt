package com.example.tafakkurai.flashcards.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.example.tafakkurai.db.Flashcard
import com.example.tafakkurai.flashcards.FlashcardDeckStore
import com.example.tafakkurai.flashcards.FlashcardStore
import com.example.tafakkurai.flashcards.domain.CardStatus
import com.example.tafakkurai.flashcards.domain.DeckProfile
import com.example.tafakkurai.flashcards.domain.FlashcardMemory
import com.example.tafakkurai.flashcards.domain.GradeDistribution
import com.example.tafakkurai.flashcards.domain.MemoryGrade
import com.example.tafakkurai.flashcards.epochMillis
import uz.tafakkur.core.feedback.SnackbarController

data class CardRowUi(
    val id: String,
    val front: String,
    val back: String,
    val status: CardStatus,
    val grade: MemoryGrade,
    val starred: Boolean,
    val paused: Boolean,
)

data class FlashcardDeckState(
    val loading: Boolean = true,
    /** The deck no longer exists (deleted here or elsewhere). */
    val missing: Boolean = false,
    val errorKey: String? = null,
    val subjectId: String = "",
    val name: String = "",
    val profile: DeckProfile = DeckProfile(),
    val distribution: GradeDistribution = GradeDistribution.EMPTY,
    val total: Int = 0,
    val toStudy: Int = 0,
    val statusCounts: Map<CardStatus, Int> = emptyMap(),
    /** Null = All. */
    val filter: CardStatus? = null,
    val cards: List<CardRowUi> = emptyList(),
    val visibleCards: List<CardRowUi> = emptyList(),
    /** Set after Duplicate so the screen can open the copy. */
    val openDeckId: String? = null,
    /** Set after Delete so the screen can pop. */
    val deleted: Boolean = false,
)

sealed interface FlashcardDeckEvent {
    data object Refresh : FlashcardDeckEvent
    data class Filter(val status: CardStatus?) : FlashcardDeckEvent
    data class ToggleStar(val cardId: String) : FlashcardDeckEvent
    data class TogglePauseCard(val cardId: String) : FlashcardDeckEvent
    data class Duplicate(val copyName: String) : FlashcardDeckEvent
    data object TogglePauseDeck : FlashcardDeckEvent
    data object Delete : FlashcardDeckEvent
    data object NavigationHandled : FlashcardDeckEvent
}

class FlashcardDeckViewModel(
    private val deckId: String,
    private val store: FlashcardStore,
    private val decks: FlashcardDeckStore,
    private val feedback: SnackbarController? = null,
    private val now: () -> Long = ::epochMillis,
) : ViewModel() {

    var state by mutableStateOf(FlashcardDeckState())
        private set

    private var rawCards: Map<String, Flashcard> = emptyMap()

    fun onEvent(event: FlashcardDeckEvent) {
        when (event) {
            FlashcardDeckEvent.Refresh -> load()
            is FlashcardDeckEvent.Filter -> state = state.copy(
                filter = event.status,
                visibleCards = visible(state.cards, event.status),
            )
            is FlashcardDeckEvent.ToggleStar -> rawCards[event.cardId]?.let { card ->
                mutate { store.setStarred(card.id, card.starred == 0L) }
            }
            is FlashcardDeckEvent.TogglePauseCard -> rawCards[event.cardId]?.let { card ->
                mutate { store.setIgnored(card.id, card.ignored == 0L) }
            }
            is FlashcardDeckEvent.Duplicate -> {
                val copy = decks.duplicate(deckId, event.copyName)
                if (copy == null) feedback?.error("flashcards.error.save")
                else {
                    feedback?.success("flashcards.deck.duplicated")
                    state = state.copy(openDeckId = copy)
                }
            }
            FlashcardDeckEvent.TogglePauseDeck -> {
                val paused = !state.profile.paused
                if (decks.setPaused(deckId, paused)) {
                    feedback?.success(if (paused) "flashcards.deck.paused" else "flashcards.deck.resumed")
                    load()
                } else feedback?.error("flashcards.error.save")
            }
            FlashcardDeckEvent.Delete -> {
                if (decks.delete(deckId)) {
                    feedback?.success("flashcards.deck.deleted")
                    state = state.copy(deleted = true)
                } else feedback?.error("flashcards.error.save")
            }
            FlashcardDeckEvent.NavigationHandled -> state = state.copy(openDeckId = null)
        }
    }

    private fun mutate(write: () -> Unit) {
        if (runCatching(write).isSuccess) load() else feedback?.error("flashcards.error.save")
    }

    private fun load() {
        val result = runCatching {
            val deck = store.deckById(deckId) ?: return@runCatching state.copy(loading = false, missing = true)
            val t = now()
            val cards = store.cards(deckId)
            rawCards = cards.associateBy { it.id }
            val rows = cards.map { card ->
                val memory = card.memory()
                CardRowUi(
                    id = card.id,
                    front = card.front,
                    back = card.back,
                    status = FlashcardMemory.status(memory, t),
                    grade = FlashcardMemory.grade(memory, t),
                    starred = card.starred == 1L,
                    paused = card.ignored == 1L,
                )
            }
            val profile = decks.profile(deckId)
            state.copy(
                loading = false,
                missing = false,
                errorKey = null,
                subjectId = deck.subjectId,
                name = deck.name,
                profile = profile,
                distribution = FlashcardMemory.distribution(cards.map { it.memory() }, t),
                total = cards.size,
                toStudy = if (profile.paused) 0 else cards.count { it.ignored == 0L && it.due <= t },
                statusCounts = rows.groupingBy { it.status }.eachCount(),
                cards = rows,
                visibleCards = visible(rows, state.filter),
            )
        }
        state = result.getOrElse { state.copy(loading = false, errorKey = "flashcards.error.load") }
    }

    private fun visible(rows: List<CardRowUi>, filter: CardStatus?): List<CardRowUi> =
        if (filter == null) rows else rows.filter { it.status == filter }
}
