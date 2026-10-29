package com.example.tafakkurai.surfaces

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.example.tafakkurai.adhkar.AdhkarStore
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.db.createTafakkurDb
import com.example.tafakkurai.dhikr.DhikrStore
import com.example.tafakkurai.finance.data.FinanceStore
import com.example.tafakkurai.finance.domain.FinanceEntryKind
import com.example.tafakkurai.finance.domain.FinanceRepository
import com.example.tafakkurai.flashcards.FlashcardStore
import com.example.tafakkurai.flashcards.Rating
import com.example.tafakkurai.gratitude.GratitudeStore
import com.example.tafakkurai.habits.HabitStore
import com.example.tafakkurai.i18n.Language
import com.example.tafakkurai.i18n.LanguageStore
import com.example.tafakkurai.i18n.Strings
import com.example.tafakkurai.learning.data.IslamicStudyStore
import com.example.tafakkurai.learning.data.QuranQuizStore
import com.example.tafakkurai.learning.domain.IslamicStudyRepository
import com.example.tafakkurai.learning.domain.QuranQuizRepository
import com.example.tafakkurai.location.PrayerLocationManager
import com.example.tafakkurai.prayer.LocationPrayerScheduleRepository
import com.example.tafakkurai.prayer.PrayerMarkStore
import com.example.tafakkurai.prayer.deviceDateKey
import com.example.tafakkurai.quran.QuranProgressStore
import com.example.tafakkurai.flashcards.epochMillis
import com.example.tafakkurai.quran.hifz.HifzStore
import com.example.tafakkurai.spiritual.*
import com.example.tafakkurai.surfaces.data.SurfaceSnapshotFactory
import com.example.tafakkurai.surfaces.session.SurfaceSessionRepository
import com.example.tafakkurai.sync.ActivityLog
import com.example.tafakkurai.tasks.data.TaskStore
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.*

/** Native projections are read from the real SQLite feature stores, never gallery fixtures. */
class NativeSurfaceSnapshotPersistenceTest {
    @Test fun freshHifzDoesNotBecomeAnOverdueReviewAndRealGradesChangeTheWidget() = fixture { f ->
        assertEquals(3, f.hifz.addRange(1, 1, 3))
        val deck = f.flashcards.createDeck("language", "Actual vocabulary")
        f.flashcards.addCard(deck, "Question", "Private answer")
        val ignored = f.flashcards.addCard(deck, "Ignored", "Private answer")
        f.flashcards.setIgnored(ignored, true)
        val strings = Strings.of(Language.ENGLISH)
        var reviews = f.factory.build(OWNER, f.now).cards.single { it.kind == "reviews" }
        assertEquals(strings.format("surfaces.due", 1), reviews.subtitle)
        assertEquals(strings.format("surfaces.due", 0), reviews.items.single { it.id == "hifz" }.subtitle)
        assertFalse(reviews.toString().contains("Private answer"))
        f.hifz.grade(assertNotNull(f.hifz.cardOf(1, 1)), Rating.AGAIN)
        f.now += 20 * 60_000
        reviews = f.factory.build(OWNER, f.now).cards.single { it.kind == "reviews" }
        assertEquals(strings.format("surfaces.due", 2), reviews.subtitle)
        assertEquals(strings.format("surfaces.due", 1), reviews.items.single { it.id == "hifz" }.subtitle)
    }

    @Test fun tenWidgetsReadSavedSourcesAndFinanceConsentDoesNotExposeJournalContent() = fixture { f ->
        f.quran.setLastRead(2, 4)
        val goal = assertNotNull(f.finance.createGoal("Actual savings", "1000"))
        assertNotNull(f.finance.contributeToGoal(goal.id, "250"))
        assertNotNull(f.finance.record(FinanceEntryKind.EXPENSE, "50", "food"))
        assertNotNull(f.gratitude.add("Private spiritual journal content"))
        val snapshot = f.factory.build(OWNER, f.now)
        assertEquals(setOf("today", "prayer", "quran", "habits", "dhikr", "reviews", "learning", "journal", "finance", "balance"),
            snapshot.cards.map { it.kind }.toSet())
        assertEquals("surah:2", snapshot.cards.single { it.kind == "quran" }.route)
        assertTrue(snapshot.cards.single { it.kind == "quran" }.subtitle.contains("4"))
        assertTrue(snapshot.cards.single { it.kind == "finance" }.items.isEmpty())
        assertFalse(snapshot.toString().contains("Private spiritual journal content"))
        assertEquals(6, snapshot.cards.single { it.kind == "balance" }.items.size)
        f.factory.setPrivateDetails(OWNER, true)
        val visible = f.factory.build(OWNER, f.now).cards.single { it.kind == "finance" }
        assertEquals("Actual savings", visible.items.single { it.id == goal.id }.title)
        assertFalse(f.factory.showPrivateDetails("another-account"))
        val cleared = f.factory.build("", f.now)
        assertFalse(cleared.signedIn)
        assertTrue(cleared.cards.isEmpty())
        assertTrue(cleared.sessions.isEmpty())
    }

    private fun fixture(block: (Fixture) -> Unit) {
        val driver = NativeSqliteDriver(TafakkurDb.Schema, "surface-source-qa", onConfiguration = { it.copy(inMemory = true) })
        val f = Fixture(driver)
        try { block(f) } finally { f.koin.close(); driver.close() }
    }

    private class Fixture(driver: NativeSqliteDriver) {
        var now = epochMillis()
        val db = createTafakkurDb(driver)
        init { db.syncEventQueries.seedSession(); db.syncEventQueries.setSession(OWNER, "Asia/Tashkent") }
        val activity = ActivityLog(db, now = { now }, localDate = ::deviceDateKey)
        val prefs = SqlPrefPersistence(db)
        val languages = LanguageStore(prefs).apply { choose(Language.ENGLISH) }
        val tasks = TaskStore(db, activity)
        val habits = HabitStore(db, activity = activity)
        val prayer = PrayerMarkStore(db, activity = activity)
        val quran = QuranProgressStore(SqlQuranPersistence(db), prefs)
        val dhikr = DhikrStore(SqlDhikrPersistence(db), prefs)
        val adhkar = AdhkarStore(SqlAdhkarPersistence(db))
        val gratitude = GratitudeStore(db, prefs, activity = activity)
        val hifz = HifzStore(db, now = { now }, activity = activity)
        val flashcards = FlashcardStore(db, now = { now }, activity = activity)
        val finance = FinanceStore(db, activity)
        val study = IslamicStudyStore(db, activity)
        val quizzes = QuranQuizStore(db, activity)
        val sessions = SurfaceSessionRepository(db, activity)
        val schedule = LocationPrayerScheduleRepository(PrayerLocationManager())
        val koin = koinApplication { modules(module {
            single { db }; single { activity }; single { languages }; single { tasks }; single { habits }
            single { prayer }; single { quran }; single { dhikr }; single { adhkar }; single { gratitude }
            single { hifz }; single<FinanceRepository> { finance }; single<IslamicStudyRepository> { study }
            single<QuranQuizRepository> { quizzes }; single { sessions }; single { schedule }
        }) }
        val factory = SurfaceSnapshotFactory(koin.koin)
    }

    companion object { private const val OWNER = "native-source-account" }
}
