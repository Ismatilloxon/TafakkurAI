package com.example.tafakkurai.flashcards.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.example.tafakkurai.db.Flashcard
import com.example.tafakkurai.flashcards.FlashcardDeckStore
import com.example.tafakkurai.flashcards.FlashcardStore
import com.example.tafakkurai.flashcards.domain.CardMemory
import com.example.tafakkurai.flashcards.domain.DeckProfile
import com.example.tafakkurai.flashcards.domain.FlashcardMemory
import com.example.tafakkurai.flashcards.domain.FlashcardStudyStats
import com.example.tafakkurai.flashcards.domain.GradeDistribution
import com.example.tafakkurai.flashcards.importing.importKey
import com.example.tafakkurai.flashcards.epochMillis
import com.example.tafakkurai.prayer.deviceUtcOffsetHours

/** One deck row on the Flashcards home. */
data class DeckSummary(
    val id: String,
    val name: String,
    val colorIndex: Int,
    val total: Int,
    val toStudy: Int,
    val paused: Boolean,
    val distribution: GradeDistribution,
)

data class FlashcardLibraryState(
    val loading: Boolean = true,
    val errorKey: String? = null,
    val query: String = "",
    val decks: List<DeckSummary> = emptyList(),
    /** [decks] filtered by [query]; computed once per change, never in composition. */
    val visibleDecks: List<DeckSummary> = emptyList(),
    val dueToday: Int = 0,
    val reviewedToday: Int = 0,
    val streakDays: Int = 0,
    val accuracyPercent: Int? = null,
    val overall: GradeDistribution = GradeDistribution.EMPTY,
)

sealed interface FlashcardLibraryEvent {
    data object Refresh : FlashcardLibraryEvent
    data class Query(val text: String) : FlashcardLibraryEvent
}

class FlashcardLibraryViewModel(
    private val subjectId: String,
    private val store: FlashcardStore,
    private val decks: FlashcardDeckStore,
    private val now: () -> Long = ::epochMillis,
    private val utcOffsetMillis: () -> Long = ::deviceUtcOffsetMillis,
) : ViewModel() {

    var state by mutableStateOf(FlashcardLibraryState())
        private set

    fun onEvent(event: FlashcardLibraryEvent) {
        when (event) {
            FlashcardLibraryEvent.Refresh -> load()
            is FlashcardLibraryEvent.Query -> state = state.copy(
                query = event.text,
                visibleDecks = filter(state.decks, event.text),
            )
        }
    }

    private fun load() {
        val result = runCatching {
            val t = now()
            val profiles = decks.profiles(subjectId)
            val cards = store.cardsForSubject(subjectId).groupBy { it.deckId }
            val summaries = store.decks(subjectId).map { deck ->
                val profile = profiles[deck.id] ?: DeckProfile()
                val deckCards = cards[deck.id].orEmpty()
                DeckSummary(
                    id = deck.id,
                    name = deck.name,
                    colorIndex = profile.appearance.colorIndex,
                    total = deckCards.size,
                    toStudy = if (profile.paused) 0 else deckCards.count { it.ignored == 0L && it.due <= t },
                    paused = profile.paused,
                    distribution = FlashcardMemory.distribution(deckCards.map(Flashcard::memory), t),
                )
            }
            val since = FlashcardStudyStats.startOfDay(t, utcOffsetMillis()) - STATS_LOOKBACK_MS
            val stats = FlashcardStudyStats.compute(store.reviewsSince(subjectId, since), t, utcOffsetMillis())
            val activeCards = summaries.filterNot { it.paused }.flatMap { cards[it.id].orEmpty() }
            state.copy(
                loading = false,
                errorKey = null,
                decks = summaries,
                visibleDecks = filter(summaries, state.query),
                dueToday = summaries.sumOf { it.toStudy },
                reviewedToday = stats.reviewedToday,
                streakDays = stats.streakDays,
                accuracyPercent = stats.accuracyPercent,
                overall = FlashcardMemory.distribution(activeCards.map(Flashcard::memory), t),
            )
        }
        state = result.getOrElse { state.copy(loading = false, errorKey = "flashcards.error.load") }
    }

    private fun filter(all: List<DeckSummary>, query: String): List<DeckSummary> {
        val key = importKey(query)
        return if (key.isEmpty()) all else all.filter { importKey(it.name).contains(key) }
    }

    private companion object {
        /** Long enough that a year-long streak still counts correctly. */
        const val STATS_LOOKBACK_MS = 400L * 86_400_000L
    }
}

internal fun Flashcard.memory() = CardMemory(state.toInt(), stability, lastReview, due)

internal fun deviceUtcOffsetMillis(): Long = (deviceUtcOffsetHours() * 3_600_000).toLong()
