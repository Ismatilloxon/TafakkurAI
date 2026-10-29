package com.example.tafakkurai.flashcards.presentation

import com.example.tafakkurai.flashcards.FlashcardStore
import org.koin.mp.KoinPlatform.getKoin

/** The subject a deck belongs to, for routes that only carry the deck id. */
fun flashcardSubjectOf(deckId: String): String? =
    runCatching { getKoin().get<FlashcardStore>().deckById(deckId)?.subjectId }.getOrNull()
