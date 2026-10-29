package com.example.tafakkurai.flashcards.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.example.tafakkurai.flashcards.FlashcardDeckStore
import com.example.tafakkurai.flashcards.FlashcardStore
import com.example.tafakkurai.flashcards.domain.DeckAppearance
import com.example.tafakkurai.flashcards.domain.MAX_DECK_NAME
import com.example.tafakkurai.flashcards.importing.MAX_IMPORT_BACK
import com.example.tafakkurai.flashcards.importing.MAX_IMPORT_FRONT
import com.example.tafakkurai.flashcards.importing.MAX_IMPORT_NOTE
import uz.tafakkur.core.feedback.SnackbarController

// ── Card editor ──────────────────────────────────────────────────────────────

data class CardEditorState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val front: String = "",
    val back: String = "",
    val note: String = "",
    val tags: String = "",
    /** Validation shows only after the first Save attempt. */
    val showErrors: Boolean = false,
    /** Cards added in this editor visit; drives the "Card saved" confirmation. */
    val addedCount: Int = 0,
    /** Set when the screen should close (edit saved or card deleted). */
    val finished: Boolean = false,
) {
    val frontMissing: Boolean get() = front.isBlank()
    val backMissing: Boolean get() = back.isBlank()
    val canSave: Boolean get() = !frontMissing && !backMissing
}

sealed interface CardEditorEvent {
    data class Front(val text: String) : CardEditorEvent
    data class Back(val text: String) : CardEditorEvent
    data class Note(val text: String) : CardEditorEvent
    data class Tags(val text: String) : CardEditorEvent
    data object Save : CardEditorEvent
    data object Delete : CardEditorEvent
}

class CardEditorViewModel(
    private val deckId: String,
    private val cardId: String?,
    private val store: FlashcardStore,
    private val feedback: SnackbarController? = null,
) : ViewModel() {

    var state by mutableStateOf(CardEditorState())
        private set

    init {
        val card = cardId?.let(store::cardById)
        state = if (card == null) CardEditorState(loading = false, isNew = true)
        else CardEditorState(
            loading = false,
            isNew = false,
            front = card.front,
            back = card.back,
            note = store.notes(deckId)[card.id].orEmpty(),
            tags = card.tags.split(',').map { it.trim() }.filter { it.isNotEmpty() && ':' !in it }.joinToString(", "),
        )
    }

    fun onEvent(event: CardEditorEvent) {
        when (event) {
            is CardEditorEvent.Front -> state = state.copy(front = event.text.take(MAX_IMPORT_FRONT))
            is CardEditorEvent.Back -> state = state.copy(back = event.text.take(MAX_IMPORT_BACK))
            is CardEditorEvent.Note -> state = state.copy(note = event.text.take(MAX_IMPORT_NOTE))
            is CardEditorEvent.Tags -> state = state.copy(tags = event.text.take(200))
            CardEditorEvent.Save -> save()
            CardEditorEvent.Delete -> cardId?.let { id ->
                if (runCatching { store.deleteCard(id) }.isSuccess) {
                    feedback?.success("flashcards.card.deleted")
                    state = state.copy(finished = true)
                } else feedback?.error("flashcards.error.save")
            }
        }
    }

    private fun save() {
        val s = state
        if (!s.canSave) {
            state = s.copy(showErrors = true)
            return
        }
        val tags = mergedTags(s.tags)
        val ok = runCatching {
            if (cardId == null) store.addCard(deckId, s.front.trim(), s.back.trim(), tags, s.note.trim())
            else store.updateCard(cardId, s.front.trim(), s.back.trim(), tags, s.note.trim())
        }.isSuccess
        when {
            !ok -> feedback?.error("flashcards.error.save")
            cardId == null -> {
                feedback?.success("flashcards.card.saved")
                // Stay open for the next card; keep tags since a batch usually shares them.
                state = s.copy(front = "", back = "", note = "", showErrors = false, addedCount = s.addedCount + 1)
            }
            else -> {
                feedback?.success("flashcards.card.updated")
                state = s.copy(finished = true)
            }
        }
    }

    /** User tags from the field, plus any machine tags (source:, theme:) the card already had. */
    private fun mergedTags(input: String): String {
        val machine = cardId?.let(store::cardById)?.tags.orEmpty()
            .split(',').map { it.trim() }.filter { ':' in it }
        val user = input.split(',').map { it.trim().replace(":", " ") }.filter { it.isNotEmpty() }.distinct()
        return (user + machine).joinToString(",").take(400)
    }
}

// ── Deck editor ──────────────────────────────────────────────────────────────

data class DeckEditorState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val name: String = "",
    val description: String = "",
    val colorIndex: Int = 0,
    val showErrors: Boolean = false,
    /** Id to open after creating, or the edited deck id after saving. */
    val savedDeckId: String? = null,
) {
    val nameMissing: Boolean get() = name.isBlank()
}

sealed interface DeckEditorEvent {
    data class Name(val text: String) : DeckEditorEvent
    data class Description(val text: String) : DeckEditorEvent
    data class Color(val index: Int) : DeckEditorEvent
    data object Save : DeckEditorEvent
}

class DeckEditorViewModel(
    private val subjectId: String,
    private val deckId: String?,
    private val store: FlashcardStore,
    private val decks: FlashcardDeckStore,
    private val feedback: SnackbarController? = null,
) : ViewModel() {

    var state by mutableStateOf(DeckEditorState())
        private set

    init {
        val deck = deckId?.let(store::deckById)
        state = if (deck == null) DeckEditorState(loading = false, isNew = true)
        else decks.profile(deck.id).appearance.let { look ->
            DeckEditorState(loading = false, isNew = false, name = deck.name, description = look.description, colorIndex = look.colorIndex)
        }
    }

    fun onEvent(event: DeckEditorEvent) {
        when (event) {
            is DeckEditorEvent.Name -> state = state.copy(name = event.text.take(MAX_DECK_NAME))
            is DeckEditorEvent.Description -> state = state.copy(description = event.text.take(DeckAppearance.MAX_DESCRIPTION))
            is DeckEditorEvent.Color -> state = state.copy(colorIndex = event.index)
            DeckEditorEvent.Save -> save()
        }
    }

    private fun save() {
        val s = state
        if (s.nameMissing) {
            state = s.copy(showErrors = true)
            return
        }
        val look = DeckAppearance(s.description, s.colorIndex)
        val id = if (deckId == null) decks.create(subjectId, s.name, look)
        else deckId.takeIf { decks.update(it, s.name, look) }
        if (id == null) feedback?.error("flashcards.error.save")
        else {
            feedback?.success(if (deckId == null) "flashcards.deck.created" else "flashcards.deck.updated")
            state = s.copy(savedDeckId = id)
        }
    }
}
