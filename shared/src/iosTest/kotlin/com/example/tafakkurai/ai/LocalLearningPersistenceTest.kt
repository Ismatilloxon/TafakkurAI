package com.example.tafakkurai.ai

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.example.tafakkurai.ai.data.SqlLocalLearningRepository
import com.example.tafakkurai.ai.domain.LocalLearningKind
import com.example.tafakkurai.ai.domain.LocalAiCipher
import com.example.tafakkurai.ai.domain.LocalTrainingStatus
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.db.createTafakkurDb
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalLearningPersistenceTest {
    @Test
    fun emptyAndReadOnlyHistoryNeverFabricatesRecallOrACompletedActivity() = runTest {
        withDatabase { db ->
            db.quranReadQueries.markRead(1, 2, DAY)
            val repository = SqlLocalLearningRepository(db, { NOW }, dispatcher = StandardTestDispatcher(testScheduler), cipher = TestCipher)
            val snapshot = repository.retrain()
            assertEquals(LocalTrainingStatus.INSUFFICIENT_DATA, snapshot.status)
            assertEquals(0, snapshot.sampleCount)
            val reading = snapshot.predictions.single()
            assertEquals(LocalLearningKind.QURAN_READING, reading.scope.kind)
            assertEquals(listOf("2"), reading.scope.itemIds)
            assertNull(reading.recallProbability)
            assertNull(reading.observedSuccessRate)
            assertNull(db.localLearningQueries.selectModel("").executeAsOneOrNull())
            assertTrue(db.activityEventQueries.selectRecent(10).executeAsList().isEmpty())
        }
    }

    @Test
    fun trainingPersistsPerOwnerAndResetKeepsOriginalLearningFacts() = runTest {
        withDatabase { db ->
            seedHifz(db)
            var owner = "owner-a"
            fun repository() = SqlLocalLearningRepository(db, { NOW }, { owner }, StandardTestDispatcher(testScheduler), TestCipher)
            val store = repository()
            assertEquals(LocalTrainingStatus.NOT_TRAINED, store.snapshot().status)
            val trained = store.retrain()
            assertEquals(LocalTrainingStatus.READY, trained.status)
            assertEquals(24, trained.sampleCount)
            assertEquals(1, trained.modelVersion)
            assertNotNull(trained.metrics)
            assertNotNull(trained.predictions.single().recallProbability)
            assertEquals(listOf("2"), trained.predictions.single().scope.itemIds)
            assertEquals(trained, repository().snapshot())
            owner = "owner-b"
            assertEquals(LocalTrainingStatus.NOT_TRAINED, repository().snapshot().status)
            owner = "owner-a"
            store.reset()
            assertEquals(LocalTrainingStatus.NOT_TRAINED, store.snapshot().status)
            assertNull(db.localLearningQueries.selectModel(owner).executeAsOneOrNull())
            assertEquals(24, db.localLearningQueries.selectHifzOutcomes().executeAsList().size)
            assertTrue(db.activityEventQueries.selectRecent(10).executeAsList().isEmpty())
        }
    }

    @Test
    fun changedOrDeletedHistoryInvalidatesEstimatesUntilExplicitRetraining() = runTest {
        withDatabase { db ->
            seedHifz(db)
            val store = SqlLocalLearningRepository(db, { NOW }, dispatcher = StandardTestDispatcher(testScheduler), cipher = TestCipher)
            assertEquals(LocalTrainingStatus.READY, store.retrain().status)
            insertHifzReview(db, 25)
            val stale = store.snapshot()
            assertEquals(LocalTrainingStatus.STALE, stale.status)
            assertNull(stale.predictions.single().recallProbability)
            assertEquals(24, stale.trainedSampleCount)
            assertEquals(25, stale.sampleCount)
            assertEquals(2, store.retrain().modelVersion)
            db.hifzCardQueries.deleteCard(1, 2)
            val deleted = store.snapshot()
            assertEquals(LocalTrainingStatus.INSUFFICIENT_DATA, deleted.status)
            assertTrue(deleted.predictions.isEmpty())
            assertEquals(0, deleted.sampleCount)
        }
    }

    @Test
    fun ignoredOrDeletedFlashcardsDoNotLeakIntoPredictions() = runTest {
        withDatabase { db ->
            db.flashcardsQueries.insertDeck("deck", "subject", "Owned source", DAY)
            db.flashcardsQueries.insertCard("card", "deck", "private front", "private back", "theme:7", DAY)
            repeat(15) { index ->
                db.flashcardsQueries.insertLog("review-$index", "card", 3, (index + 1) * DAY, 1.0, 2.0)
            }
            val store = SqlLocalLearningRepository(db, { NOW }, dispatcher = StandardTestDispatcher(testScheduler), cipher = TestCipher)
            val snapshot = store.retrain()
            assertEquals(LocalTrainingStatus.READY, snapshot.status)
            val prediction = snapshot.predictions.single()
            assertEquals(listOf("card"), prediction.scope.itemIds)
            assertEquals("deck", prediction.scope.sourceId)
            assertEquals("Owned source", prediction.scope.sourceTitle)
            val model = assertNotNull(db.localLearningQueries.selectModel("").executeAsOneOrNull())
            assertFalse(model.contains("private"))
            assertFalse(model.contains("Owned source"))
            db.flashcardsQueries.setIgnored(1, "card")
            assertTrue(store.snapshot().predictions.isEmpty())
            assertEquals(0, store.snapshot().sampleCount)
        }
    }

    @Test
    fun scheduledDueSourcesArePrioritizedAndNextReviewComesFromActualSchedule() = runTest {
        withDatabase { db ->
            db.hifzCardQueries.insertCard(1, 2, DAY)
            db.hifzCardQueries.insertCard(112, 1, DAY)
            db.hifzCardQueries.updateSchedule(state = 2, stability = 1.0, difficulty = 2.0,
                due = NOW + DAY, lastReview = NOW - DAY, lapseInc = 0, lastRating = 3, surah = 1, ayah = 2)
            db.hifzCardQueries.updateSchedule(state = 2, stability = 1.0, difficulty = 2.0,
                due = NOW - DAY, lastReview = NOW - 2 * DAY, lapseInc = 0, lastRating = 3, surah = 112, ayah = 1)
            val store = SqlLocalLearningRepository(db, { NOW }, dispatcher = StandardTestDispatcher(testScheduler), cipher = TestCipher)
            val predictions = store.snapshot().predictions
            assertEquals(listOf(112, 1), predictions.map { it.scope.surahNumber })
            assertEquals(1, predictions.first().dueItemCount)
            assertEquals(NOW - DAY, predictions.first().nextReviewAt)
            assertEquals(NOW + DAY, predictions.last().nextReviewAt)
            assertTrue(predictions.all { it.recallProbability == null })
        }
    }

    @Test
    fun absentCipherFailsClosedWithoutWritingPlaintextModel() = runTest {
        withDatabase { db ->
            seedHifz(db)
            val store = SqlLocalLearningRepository(db, { NOW }, dispatcher = StandardTestDispatcher(testScheduler))
            assertEquals(LocalTrainingStatus.ERROR, store.retrain().status)
            assertNull(db.localLearningQueries.selectModel("").executeAsOneOrNull())
        }
    }

    @Test
    fun ciphertextCannotBeReassignedToAnotherOwner() = runTest {
        withDatabase { db ->
            seedHifz(db)
            val first = SqlLocalLearningRepository(db, { NOW }, { "owner-a" }, StandardTestDispatcher(testScheduler), TestCipher)
            assertEquals(LocalTrainingStatus.READY, first.retrain().status)
            db.localLearningQueries.putModel("owner-b", db.localLearningQueries.selectModel("owner-a").executeAsOne())
            val second = SqlLocalLearningRepository(db, { NOW }, { "owner-b" }, StandardTestDispatcher(testScheduler), TestCipher)
            assertEquals(LocalTrainingStatus.NOT_TRAINED, second.snapshot().status)
            assertTrue(second.snapshot().predictions.all { it.recallProbability == null })
        }
    }

    private suspend fun withDatabase(block: suspend (TafakkurDb) -> Unit) {
        val driver = NativeSqliteDriver(TafakkurDb.Schema, "local-learning-test", onConfiguration = { it.copy(inMemory = true) })
        try { block(createTafakkurDb(driver)) } finally { driver.close() }
    }

    private fun seedHifz(db: TafakkurDb) {
        db.hifzCardQueries.insertCard(1, 2, DAY)
        (1..24).forEach { insertHifzReview(db, it) }
    }

    private fun insertHifzReview(db: TafakkurDb, index: Int) {
        db.hifzCardQueries.insertReview("hifz-$index", 1, 2, if (index % 3 == 0) 1 else 3,
            index * DAY, 1.0, "2026-09-01", "Asia/Tashkent")
    }

    private companion object {
        const val DAY = 86_400_000L
        const val NOW = 100 * DAY
    }

    /** Test transport only; production must use the platform authenticated cipher. */
    private object TestCipher : LocalAiCipher {
        override fun seal(plaintext: String) = "sealed:" + plaintext.reversed()
        override fun open(ciphertext: String): String {
            require(ciphertext.startsWith("sealed:"))
            return ciphertext.removePrefix("sealed:").reversed()
        }
    }
}
