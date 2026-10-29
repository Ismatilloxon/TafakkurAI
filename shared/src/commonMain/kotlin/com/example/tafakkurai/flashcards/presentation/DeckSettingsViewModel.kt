package com.example.tafakkurai.flashcards.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.example.tafakkurai.flashcards.FlashcardDeckStore
import com.example.tafakkurai.flashcards.FlashcardStore
import com.example.tafakkurai.flashcards.ReviewDirection
import com.example.tafakkurai.flashcards.ReviewFilter
import com.example.tafakkurai.flashcards.domain.CardFontScale
import com.example.tafakkurai.flashcards.domain.DeckStudySettings
import uz.tafakkur.core.feedback.SnackbarController

data class DeckSettingsState(
    val loading: Boolean = true,
    val deckName: String = "",
    val settings: DeckStudySettings = DeckStudySettings(),
)

sealed interface DeckSettingsEvent {
    data class SessionSize(val value: Int) : DeckSettingsEvent
    data class Mode(val value: ReviewFilter) : DeckSettingsEvent
    data class Direction(val value: ReviewDirection) : DeckSettingsEvent
    data class FontScale(val value: CardFontScale) : DeckSettingsEvent
    data class AutoFlip(val seconds: Int) : DeckSettingsEvent
    data class Shuffle(val on: Boolean) : DeckSettingsEvent
    data object ResetProgress : DeckSettingsEvent
}

/** Settings apply as they change, like iOS Settings; there is no Save button to forget. */
class DeckSettingsViewModel(
    private val deckId: String,
    private val store: FlashcardStore,
    private val decks: FlashcardDeckStore,
    private val feedback: SnackbarController? = null,
) : ViewModel() {

    var state by mutableStateOf(DeckSettingsState())
        private set

    init {
        state = DeckSettingsState(
            loading = false,
            deckName = store.deckById(deckId)?.name.orEmpty(),
            settings = decks.profile(deckId).settings,
        )
    }

    fun onEvent(event: DeckSettingsEvent) {
        val s = state.settings
        when (event) {
            is DeckSettingsEvent.SessionSize -> apply(s.copy(cardsPerSession = event.value))
            is DeckSettingsEvent.Mode -> apply(s.copy(mode = event.value))
            is DeckSettingsEvent.Direction -> apply(s.copy(direction = event.value))
            is DeckSettingsEvent.FontScale -> apply(s.copy(fontScale = event.value))
            is DeckSettingsEvent.AutoFlip -> apply(s.copy(autoFlipSeconds = event.seconds))
            is DeckSettingsEvent.Shuffle -> apply(s.copy(shuffle = event.on))
            DeckSettingsEvent.ResetProgress ->
                if (decks.resetProgress(deckId)) feedback?.success("flashcards.settings.reset_done")
                else feedback?.error("flashcards.error.save")
        }
    }

    private fun apply(next: DeckStudySettings) {
        val clean = next.sanitized()
        if (clean == state.settings) return
        if (decks.saveSettings(deckId, clean)) state = state.copy(settings = clean)
        else feedback?.error("flashcards.error.save")
    }
}
