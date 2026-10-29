package com.example.tafakkurai.flashcards

import com.example.tafakkurai.db.DeckMeta
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.flashcards.domain.CardFontScale
import com.example.tafakkurai.flashcards.domain.DeckAppearance
import com.example.tafakkurai.flashcards.domain.DeckProfile
import com.example.tafakkurai.flashcards.domain.DeckStudySettings
import com.example.tafakkurai.flashcards.domain.MAX_DECK_NAME
import com.example.tafakkurai.flashcards.domain.enumOr
import com.example.tafakkurai.sync.ActivityLog
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.random.Random

/**
 * Deck-level source of truth: identity, appearance, study settings, pausing, duplication and
 * progress reset. Card content and grading stay in [FlashcardStore].
 */
class FlashcardDeckStore(
    private val db: TafakkurDb,
    private val now: () -> Long = ::epochMillis,
    private val activity: ActivityLog? = null,
) {
    private val q get() = db.flashcardsQueries
    private val extras get() = db.flashcardExtrasQueries

    fun profile(deckId: String): DeckProfile =
        extras.selectDeckMeta(deckId).executeAsOneOrNull()?.toProfile() ?: DeckProfile()

    fun profiles(subjectId: String): Map<String, DeckProfile> =
        extras.selectDeckMetaBySubject(subjectId).executeAsList().associate { it.deckId to it.toProfile() }

    /** Creates a deck with its appearance in one transaction; returns the new id. */
    fun create(subjectId: String, name: String, appearance: DeckAppearance): String? {
        val safeName = name.trim().take(MAX_DECK_NAME)
        if (safeName.isBlank()) return null
        val id = newId()
        val look = appearance.sanitized()
        val stamp = now()
        val ok = runCatching {
            db.transaction {
                q.insertDeck(id, subjectId, safeName, stamp)
                extras.ensureDeckMeta(id, stamp)
                extras.updateDeckAppearance(look.description, look.colorIndex.toLong(), stamp, id)
                record("deck_created", id) {
                    put("deck_id", id)
                    put("subject_id", subjectId)
                }
            }
        }.isSuccess
        return id.takeIf { ok }
    }

    fun update(deckId: String, name: String, appearance: DeckAppearance): Boolean {
        val safeName = name.trim().take(MAX_DECK_NAME)
        if (safeName.isBlank()) return false
        val look = appearance.sanitized()
        val stamp = now()
        return runCatching {
            db.transaction {
                q.renameDeck(safeName, deckId)
                extras.ensureDeckMeta(deckId, stamp)
                extras.updateDeckAppearance(look.description, look.colorIndex.toLong(), stamp, deckId)
                record("deck_updated", deckId) { put("deck_id", deckId) }
            }
        }.isSuccess
    }

    fun saveSettings(deckId: String, settings: DeckStudySettings): Boolean {
        val s = settings.sanitized()
        val stamp = now()
        return runCatching {
            db.transaction {
                extras.ensureDeckMeta(deckId, stamp)
                extras.updateDeckSettings(
                    s.cardsPerSession.toLong(), s.mode.name, s.direction.name, s.fontScale.name,
                    s.autoFlipSeconds.toLong(), if (s.shuffle) 1L else 0L, stamp, deckId,
                )
                record("deck_settings_changed", deckId) { put("deck_id", deckId) }
            }
        }.isSuccess
    }

    fun setPaused(deckId: String, paused: Boolean): Boolean {
        val stamp = now()
        return runCatching {
            db.transaction {
                extras.ensureDeckMeta(deckId, stamp)
                extras.updateDeckPaused(if (paused) 1L else 0L, stamp, deckId)
                record("deck_paused_changed", deckId) {
                    put("deck_id", deckId)
                    put("paused", paused)
                }
            }
        }.isSuccess
    }

    /** Copies cards, notes and settings into a new deck with fresh progress. */
    fun duplicate(deckId: String, newName: String): String? {
        val source = q.cardsByDeck(deckId).executeAsList()
        val subjectId = subjectOf(deckId) ?: return null
        val notes = extras.notesByDeck(deckId).executeAsList().associate { it.cardId to it.note }
        val id = newId()
        val stamp = now()
        val ok = runCatching {
            db.transaction {
                q.insertDeck(id, subjectId, newName.trim().take(MAX_DECK_NAME), stamp)
                val profile = profile(deckId)
                extras.ensureDeckMeta(id, stamp)
                extras.updateDeckAppearance(profile.appearance.description, profile.appearance.colorIndex.toLong(), stamp, id)
                profile.settings.let { s ->
                    extras.updateDeckSettings(
                        s.cardsPerSession.toLong(), s.mode.name, s.direction.name, s.fontScale.name,
                        s.autoFlipSeconds.toLong(), if (s.shuffle) 1L else 0L, stamp, id,
                    )
                }
                source.forEach { card ->
                    val cardId = newId()
                    q.insertCard(cardId, id, card.front, card.back, card.tags, stamp)
                    notes[card.id]?.let { extras.setCardNote(cardId, it) }
                }
                record("deck_duplicated", id) {
                    put("deck_id", id)
                    put("source_deck_id", deckId)
                    put("count", source.size)
                }
            }
        }.isSuccess
        return id.takeIf { ok }
    }

    /** Forgets scheduling for every card in the deck. Review history stays for statistics. */
    fun resetProgress(deckId: String): Boolean = runCatching {
        db.transaction {
            extras.resetDeckProgress(now = now(), deckId = deckId)
            record("deck_progress_reset", deckId) { put("deck_id", deckId) }
        }
    }.isSuccess

    fun delete(deckId: String): Boolean = runCatching {
        db.transaction {
            extras.deleteNotesForDeck(deckId)
            extras.deleteDeckMeta(deckId)
            q.deleteDeck(deckId)
            record("deck_deleted", deckId) { put("deck_id", deckId) }
        }
    }.isSuccess

    private fun subjectOf(deckId: String): String? =
        extras.deckSubject(deckId).executeAsOneOrNull()

    private fun DeckMeta.toProfile() = DeckProfile(
        appearance = DeckAppearance(description, colorIndex.toInt()).sanitized(),
        settings = DeckStudySettings(
            cardsPerSession = cardsPerSession.toInt(),
            mode = enumOr(reviewMode, ReviewFilter.DUE),
            direction = enumOr(direction, ReviewDirection.FRONT_BACK),
            fontScale = enumOr(fontScale, CardFontScale.MEDIUM),
            autoFlipSeconds = autoFlipSeconds.toInt(),
            shuffle = shuffle == 1L,
        ).sanitized(),
        paused = paused == 1L,
    )

    private fun record(type: String, entityId: String, properties: JsonObjectBuilder.() -> Unit) {
        check(
            activity?.record(
                feature = "flashcards",
                type = type,
                entityId = entityId,
                properties = buildJsonObject(properties),
            ) ?: true,
        ) { "Could not append flashcard ActivityEvent" }
    }

    private fun newId() = buildString {
        val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
        append("fc-")
        repeat(16) { append(chars[Random.nextInt(chars.length)]) }
    }
}
