package com.example.tafakkurai.flashcards.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.example.tafakkurai.flashcards.FlashcardStore
import com.example.tafakkurai.flashcards.domain.FlashcardMemory
import com.example.tafakkurai.flashcards.domain.FlashcardStudyStats
import com.example.tafakkurai.flashcards.domain.GradeDistribution
import com.example.tafakkurai.flashcards.domain.StudyStats
import com.example.tafakkurai.flashcards.epochMillis

data class FlashcardStatsState(
    val loading: Boolean = true,
    val errorKey: String? = null,
    val stats: StudyStats = StudyStats.EMPTY,
    val grades: GradeDistribution = GradeDistribution.EMPTY,
    val deckCount: Int = 0,
)

class FlashcardStatsViewModel(
    private val subjectId: String,
    private val store: FlashcardStore,
    private val now: () -> Long = ::epochMillis,
    private val utcOffsetMillis: () -> Long = ::deviceUtcOffsetMillis,
) : ViewModel() {

    var state by mutableStateOf(FlashcardStatsState())
        private set

    fun refresh() {
        state = runCatching {
            val t = now()
            val offset = utcOffsetMillis()
            val since = FlashcardStudyStats.startOfDay(t, offset) - 400L * 86_400_000L
            FlashcardStatsState(
                loading = false,
                stats = FlashcardStudyStats.compute(store.reviewsSince(subjectId, since), t, offset),
                grades = FlashcardMemory.distribution(store.cardsForSubject(subjectId).map { it.memory() }, t),
                deckCount = store.decks(subjectId).size,
            )
        }.getOrElse { state.copy(loading = false, errorKey = "flashcards.error.load") }
    }
}
