package com.example.tafakkurai.flashcards.domain

import com.example.tafakkurai.flashcards.ReviewDirection
import com.example.tafakkurai.flashcards.ReviewFilter

/** Card text size during review. */
enum class CardFontScale(val multiplier: Float) { SMALL(0.85f), MEDIUM(1f), LARGE(1.2f) }

/** How a deck studies. Defaults match a row that has never been customised. */
data class DeckStudySettings(
    val cardsPerSession: Int = DEFAULT_SESSION_SIZE,
    val mode: ReviewFilter = ReviewFilter.DUE,
    val direction: ReviewDirection = ReviewDirection.FRONT_BACK,
    val fontScale: CardFontScale = CardFontScale.MEDIUM,
    /** 0 = flip only on tap. */
    val autoFlipSeconds: Int = 0,
    val shuffle: Boolean = false,
) {
    fun sanitized(): DeckStudySettings = copy(
        cardsPerSession = cardsPerSession.coerceIn(MIN_SESSION_SIZE, MAX_SESSION_SIZE),
        autoFlipSeconds = autoFlipSeconds.takeIf { it in AUTO_FLIP_CHOICES } ?: 0,
    )

    companion object {
        const val DEFAULT_SESSION_SIZE = 20
        const val MIN_SESSION_SIZE = 5
        const val MAX_SESSION_SIZE = 200
        const val SESSION_SIZE_STEP = 5
        val AUTO_FLIP_CHOICES = listOf(0, 5, 10, 15, 30)
    }
}

/** What a deck looks like in lists. [colorIndex] picks one of [DECK_COLOR_COUNT] swatches. */
data class DeckAppearance(
    val description: String = "",
    val colorIndex: Int = 0,
) {
    fun sanitized(): DeckAppearance = copy(
        description = description.trim().take(MAX_DESCRIPTION),
        colorIndex = colorIndex.coerceIn(0, DECK_COLOR_COUNT - 1),
    )

    companion object {
        const val MAX_DESCRIPTION = 280
    }
}

data class DeckProfile(
    val appearance: DeckAppearance = DeckAppearance(),
    val settings: DeckStudySettings = DeckStudySettings(),
    /** Paused decks keep their cards but drop out of "due today". */
    val paused: Boolean = false,
)

const val DECK_COLOR_COUNT = 7
const val MAX_DECK_NAME = 160

/** Parse a persisted enum name, falling back instead of crashing on an unknown value. */
inline fun <reified T : Enum<T>> enumOr(name: String, fallback: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: fallback
