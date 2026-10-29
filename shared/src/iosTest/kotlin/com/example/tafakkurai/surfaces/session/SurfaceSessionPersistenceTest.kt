package com.example.tafakkurai.surfaces.session

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.db.createTafakkurDb
import com.example.tafakkurai.sync.ActivityLog
import com.example.tafakkurai.flashcards.FlashcardStore
import com.example.tafakkurai.flashcards.Rating
import com.example.tafakkurai.flashcards.ReviewFilter
import com.example.tafakkurai.flashcards.ReviewDirection
import com.example.tafakkurai.flashcards.FlashcardDeckStore
import com.example.tafakkurai.flashcards.domain.DeckStudySettings
import com.example.tafakkurai.flashcards.presentation.FlashcardReviewEvent
import com.example.tafakkurai.flashcards.presentation.FlashcardReviewViewModel
import com.example.tafakkurai.flashcards.presentation.ReviewPhase
import com.example.tafakkurai.flashcards.presentation.ReviewScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SurfaceSessionPersistenceTest {
    @Test fun relaunchSettlesFocusAtDeadlineOnceWithOriginalTimezone() = fixture { f ->
        val first = assertNotNull(f.repository.startFocus())
        f.stamp += 2_000_000
        val reloaded = f.createRepository()
        repeat(3) { reloaded.refresh() }
        val event = f.activity.events.value.single { it.type == "focus_completed" }
        assertEquals(first.id, event.id)
        assertEquals(first.endsAtMs, event.occurredAt)
        assertEquals("Asia/Tashkent", event.timezone)
        assertEquals(surfaceSessionLocalDate(first.endsAtMs!!, "Asia/Tashkent"), event.localDate)
        assertEquals(ActiveSurfaceSession.COMPLETED, reloaded.sessions.value.single().status)
    }

    @Test fun pausedTimerSurvivesRelaunchAndCancellationDoesNotComplete() = fixture { f ->
        val session = assertNotNull(f.repository.startFocus())
        f.stamp += 60_500
        assertTrue(f.repository.pause(session.id))
        f.stamp += 120_000
        val reloaded = f.createRepository()
        assertEquals(1_440, reloaded.sessions.value.single().remainingSecondsAt(f.stamp))
        assertTrue(reloaded.resume(session.id))
        val deadline = reloaded.sessions.value.single().endsAtMs
        assertTrue(reloaded.resume(session.id))
        assertEquals(deadline, reloaded.sessions.value.single().endsAtMs)
        assertTrue(reloaded.end(session.id))
        assertTrue(reloaded.end(session.id))
        assertFalse(f.activity.events.value.any { it.type == "focus_completed" })
    }

    @Test fun prayerDeadlineDoesNotCreatePrayerCompletion() = fixture { f ->
        val session = assertNotNull(f.repository.startPrayer("fajr", f.stamp + 60_000))
        f.stamp += 60_001
        f.repository.refresh()
        assertEquals(ActiveSurfaceSession.COMPLETED, f.repository.sessions.value.single().status)
        assertFalse(f.activity.events.value.any { it.type.contains("completed") })
        assertFalse(f.repository.pause(session.id))
    }

    @Test fun earlyFinishAndExpiredPausedTimerNeverAwardFocus() = fixture { f ->
        val session = assertNotNull(f.repository.startFocus())
        assertFalse(f.repository.finish(session.id))
        assertTrue(f.repository.pause(session.id))
        f.stamp = session.expiresAtMs + 1
        f.repository.refresh()
        assertTrue(f.repository.sessions.value.isEmpty())
        assertFalse(f.activity.events.value.any { it.type == "focus_completed" })
    }

    @Test fun accountSwitchCannotReadOrControlPreviousAccount() = fixture { f ->
        val session = assertNotNull(f.repository.startFocus())
        f.user("other")
        f.repository.refresh()
        assertTrue(f.repository.sessions.value.isEmpty())
        assertFalse(f.repository.pause(session.id))
        f.user("")
        assertNull(f.repository.startFocus())
        f.user("account")
        f.repository.refresh()
        assertEquals(session.id, f.repository.sessions.value.single().id)
    }

    @Test fun sourceCheckpointAndActivityAllRollBackOnFailure() = fixture { f ->
        val session = assertNotNull(f.repository.startProgress("review", "flashcards.review.title", "review:deck:DUE:FRONT_BACK", 0, 3, "initial"))
        val before = f.activity.events.value
        assertFalse(f.repository.commitProgress(session.id, 1, 3, "next") {
            f.db.nativeSurfaceQueries.put("test-source", "changed")
            check(f.activity.record("flashcards", "card_reviewed"))
            error("source failed")
        })
        assertNull(f.db.nativeSurfaceQueries.selectOne("test-source").executeAsOneOrNull())
        assertEquals("initial", f.repository.sessions.value.single().checkpoint)
        assertEquals(before, f.activity.events.value)
    }

    @Test fun failedCompletionAppendPreservesUncompletedSourceForRetry() = fixture { f ->
        val session = assertNotNull(f.repository.startFocus())
        f.driver.execute(null, "CREATE TRIGGER reject_focus BEFORE INSERT ON activityEvent WHEN NEW.type = 'focus_completed' BEGIN SELECT RAISE(ABORT, 'test'); END", 0).value
        f.stamp += 2_000_000
        f.repository.refresh()
        assertEquals(ActiveSurfaceSession.RUNNING, f.repository.sessions.value.single().status)
        assertNotNull(f.repository.errorKey.value)
        f.driver.execute(null, "DROP TRIGGER reject_focus", 0).value
        f.repository.refresh()
        assertEquals(1, f.activity.events.value.count { it.id == session.id && it.type == "focus_completed" })
    }

    @Test fun progressAndExactCheckpointSurviveRelaunchWithoutSecondCompletion() = fixture { f ->
        val session = assertNotNull(f.repository.startProgress("review", "flashcards.review.title", "review:deck:DUE:FRONT_BACK", 0, 2, "first"))
        assertTrue(f.repository.commitProgress(session.id, 1, 2, "second") {})
        val restored = f.createRepository()
        assertEquals("second", restored.sessions.value.single().checkpoint)
        assertEquals(1, restored.sessions.value.single().completed)
        assertTrue(restored.updateProgress(session.id, 2, 2))
        assertTrue(restored.finish(session.id))
        assertFalse(f.activity.events.value.any { it.type.contains("completed") })
    }

    @Test fun dateConversionUsesNamedZoneAndDstAtActualInstant() {
        assertEquals("2024-03-10", surfaceSessionLocalDate(1_710_064_800_000, "America/New_York"))
        assertEquals("2024-03-11", surfaceSessionLocalDate(1_710_124_200_000, "Asia/Tashkent"))
    }

    @Test fun flashcardRelaunchPreservesAgainQueueAndUsesLatestSchedule() = fixture { f ->
        val cards = FlashcardStore(f.db, now = { f.stamp }, activity = f.activity)
        val decks = FlashcardDeckStore(f.db, now = { f.stamp }, activity = f.activity)
        val deck = cards.createDeck("test", "test")
        val first = cards.addCard(deck, "first", "answer")
        f.stamp++
        val second = cards.addCard(deck, "second", "answer")
        assertTrue(decks.saveSettings(deck, DeckStudySettings(mode = ReviewFilter.ALL, direction = ReviewDirection.BACK_FRONT)))
        val scope = ReviewScope.Deck(deck, ahead = false)
        val vm = FlashcardReviewViewModel(scope, cards, decks, f.repository, now = { f.stamp })
        vm.onEvent(FlashcardReviewEvent.Start)
        assertEquals(first, vm.state.current?.id)
        vm.onEvent(FlashcardReviewEvent.Reveal)
        vm.onEvent(FlashcardReviewEvent.Rate(Rating.AGAIN))
        assertEquals(3, vm.state.total)
        assertEquals(second, vm.state.current?.id)

        val resumed = FlashcardReviewViewModel(scope, cards, decks, f.createRepository(), now = { f.stamp })
        resumed.onEvent(FlashcardReviewEvent.Start)
        assertEquals(3, resumed.state.total)
        assertEquals(1, resumed.state.position)
        assertEquals(listOf(Rating.AGAIN), resumed.state.outcomes)
        // Back-to-front: the question is the back side.
        assertEquals("answer", resumed.state.current?.question)
        assertEquals("second", resumed.state.current?.answer)
        assertFalse(resumed.state.revealed)
        resumed.onEvent(FlashcardReviewEvent.Reveal)
        resumed.onEvent(FlashcardReviewEvent.Rate(Rating.GOOD))
        assertEquals(first, resumed.state.current?.id)
        assertEquals(1L, cards.cardById(first)?.reps)
        resumed.onEvent(FlashcardReviewEvent.Reveal)
        resumed.onEvent(FlashcardReviewEvent.Rate(Rating.GOOD))
        assertEquals(ReviewPhase.COMPLETE, resumed.state.phase)
        assertEquals(3, f.activity.events.value.count { it.type == "card_reviewed" })
    }

    @Test fun flashcardUndoRestoresScheduleAndQueuePosition() = fixture { f ->
        val cards = FlashcardStore(f.db, now = { f.stamp }, activity = f.activity)
        val decks = FlashcardDeckStore(f.db, now = { f.stamp }, activity = f.activity)
        val deck = cards.createDeck("test", "test")
        val first = cards.addCard(deck, "first", "answer")
        val before = assertNotNull(cards.cardById(first))
        val vm = FlashcardReviewViewModel(ReviewScope.Deck(deck, ahead = false), cards, decks, f.repository, now = { f.stamp })
        vm.onEvent(FlashcardReviewEvent.Start)
        vm.onEvent(FlashcardReviewEvent.Reveal)
        vm.onEvent(FlashcardReviewEvent.Rate(Rating.AGAIN))
        assertTrue(vm.state.canUndo)
        vm.onEvent(FlashcardReviewEvent.Undo)
        assertEquals(0, vm.state.position)
        assertEquals(1, vm.state.total)
        assertTrue(vm.state.revealed)
        val restored = assertNotNull(cards.cardById(first))
        assertEquals(before.reps, restored.reps)
        assertEquals(before.due, restored.due)
        assertEquals(before.state, restored.state)
    }

    @Test fun failedFlashcardGradeDoesNotAdvanceQueueOrSchedule() = fixture { f ->
        val cards = FlashcardStore(f.db, now = { f.stamp }, activity = f.activity)
        val decks = FlashcardDeckStore(f.db, now = { f.stamp }, activity = f.activity)
        val deck = cards.createDeck("test", "test")
        cards.addCard(deck, "first", "answer")
        val vm = FlashcardReviewViewModel(ReviewScope.Deck(deck, ahead = false), cards, decks, f.repository, now = { f.stamp })
        vm.onEvent(FlashcardReviewEvent.Start)
        f.driver.execute(null, "CREATE TRIGGER reject_grade BEFORE INSERT ON activityEvent WHEN NEW.type = 'card_reviewed' BEGIN SELECT RAISE(ABORT, 'test'); END", 0).value
        vm.onEvent(FlashcardReviewEvent.Reveal)
        vm.onEvent(FlashcardReviewEvent.Rate(Rating.GOOD))
        assertEquals(0, vm.state.position)
        assertEquals(0L, cards.cards(deck).single().reps)
        assertEquals(0, f.repository.sessions.value.single().completed)
        assertTrue(vm.state.outcomes.isEmpty())
        assertNotNull(vm.state.errorKey)
    }

    private fun fixture(block: (Fixture) -> Unit) {
        val driver = NativeSqliteDriver(TafakkurDb.Schema, "surface-sessions", onConfiguration = { it.copy(inMemory = true) })
        try { block(Fixture(driver)) } finally { driver.close() }
    }

    private class Fixture(val driver: NativeSqliteDriver) {
        val db = createTafakkurDb(driver)
        var stamp = 1_791_882_000_000L
        val activity = ActivityLog(db, now = { stamp }, timezone = { "Asia/Tashkent" }, localDate = { "2026-10-13" })
        init { db.syncEventQueries.seedSession(); user("account") }
        val repository = createRepository()
        fun user(id: String) { driver.execute(null, "UPDATE syncSession SET userId = ? WHERE id = 0", 1) { bindString(0, id) }.value }
        fun createRepository() = SurfaceSessionRepository(db, activity, now = { stamp }, timezone = { "Asia/Tashkent" })
    }
}
