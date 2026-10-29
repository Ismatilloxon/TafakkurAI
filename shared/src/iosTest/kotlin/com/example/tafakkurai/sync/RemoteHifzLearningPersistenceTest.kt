package com.example.tafakkurai.sync

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.example.tafakkurai.ai.data.SqlLocalLearningRepository
import com.example.tafakkurai.ai.domain.LocalAiCipher
import com.example.tafakkurai.ai.domain.LocalTrainingStatus
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.db.createTafakkurDb
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RemoteHifzLearningPersistenceTest {
    @Test
    fun alreadySyncedApiGradesTrainOfflineWithoutCreatingCardsReviewsOrOutbox() = runTest {
        withDatabase { db, driver ->
            val applier = RemoteActivityEventApplier(db)
            // Reverse arrival order must not determine either training order or due date.
            (1..15).reversed().forEach { applier.apply(grade(it), OWNER) }
            val events = db.activityEventQueries.selectRecent(100).executeAsList()
            val repository = SqlLocalLearningRepository(db, { NOW }, { OWNER }, StandardTestDispatcher(testScheduler), TestCipher)
            assertEquals(LocalTrainingStatus.NOT_TRAINED, repository.snapshot().status)
            val trained = repository.retrain()
            assertEquals(LocalTrainingStatus.READY, trained.status)
            assertEquals(15, trained.sampleCount)
            assertNotNull(trained.predictions.single().recallProbability)
            assertEquals(listOf("2"), trained.predictions.single().scope.itemIds)
            assertEquals(16 * DAY, trained.predictions.single().nextReviewAt)
            (1..15).forEach { applier.apply(grade(it), OWNER) }
            assertEquals(trained, repository.snapshot())
            assertEquals(events, db.activityEventQueries.selectRecent(100).executeAsList())
            assertTrue(db.hifzCardQueries.selectAll().executeAsList().isEmpty())
            assertTrue(db.localLearningQueries.selectHifzOutcomes().executeAsList().isEmpty())
            assertEquals(0L, db.syncEventQueries.pendingCount(OWNER).executeAsOne())
            assertEquals("1", driver.rawQuery("SELECT CAST(capture AS TEXT) FROM syncSession", 1).single().single())
            val other = SqlLocalLearningRepository(db, { NOW }, { "other-owner" }, StandardTestDispatcher(testScheduler), TestCipher)
            assertEquals(0, other.snapshot().sampleCount)
        }
    }

    @Test
    fun nativeHistoryDeduplicatesApiFactsAndKeepsItsNewerSchedule() = runTest {
        withDatabase { db, _ ->
            db.syncEventQueries.setCapture(0)
            db.hifzCardQueries.insertCard(1, 2, DAY)
            db.hifzCardQueries.updateSchedule(state = 2, stability = 4.0, difficulty = 2.0,
                due = NOW + DAY, lastReview = NOW - DAY, lapseInc = 0, lastRating = 3, surah = 1, ayah = 2)
            val card = db.hifzCardQueries.selectOne(1, 2).executeAsOne()
            (1..15).forEach { index ->
                db.hifzCardQueries.insertReview("native-$index", 1, 2, rating(index), index * DAY, 1.0, "2026-10-13", "Asia/Tashkent")
                RemoteActivityEventApplier(db).apply(grade(index), OWNER)
            }
            db.syncEventQueries.setCapture(1)
            val repository = SqlLocalLearningRepository(db, { NOW }, { OWNER }, StandardTestDispatcher(testScheduler), TestCipher)
            val trained = repository.retrain()
            assertEquals(15, trained.sampleCount)
            assertEquals(NOW + DAY, trained.predictions.single().nextReviewAt)
            assertEquals(card, db.hifzCardQueries.selectOne(1, 2).executeAsOne())
            assertEquals(0L, db.syncEventQueries.pendingCount(OWNER).executeAsOne())
        }
    }

    @Test
    fun laterRemovalInvalidatesPreviouslyTrainedApiEvidenceAndReplayDoesNotRestoreIt() = runTest {
        withDatabase { db, _ ->
            (1..15).forEach { RemoteActivityEventApplier(db).apply(grade(it), OWNER) }
            val repository = SqlLocalLearningRepository(db, { NOW }, { OWNER }, StandardTestDispatcher(testScheduler), TestCipher)
            assertEquals(LocalTrainingStatus.READY, repository.retrain().status)
            ActivityLog(db, now = { 20 * DAY }).record("hifz", "ayah_removed",
                buildJsonObject { put("surah", 1); put("ayah", 2) }, eventId = id(20))
            val deleted = repository.snapshot()
            assertEquals(LocalTrainingStatus.INSUFFICIENT_DATA, deleted.status)
            assertEquals(0, deleted.sampleCount)
            assertTrue(deleted.predictions.isEmpty())
            RemoteActivityEventApplier(db).apply(grade(1), OWNER)
            assertEquals(deleted, repository.snapshot())
            // An actual later review is a new source scope, not resurrection of old labels.
            RemoteActivityEventApplier(db).apply(grade(21), OWNER)
            assertEquals(1, repository.snapshot().sampleCount)
        }
    }

    @Test
    fun removalWinsAnEqualTimestampAtTheBoundedHistoryWindow() = runTest {
        withDatabase { db, _ ->
            db.transaction {
                repeat(5000) { index ->
                    db.activityEventQueries.insertEvent(id(index + 1), OWNER, "hifz", "ayah_reviewed", "1:2",
                        DAY, "2026-10-13", "Asia/Tashkent", "api", 1,
                        buildJsonObject {
                            put("surah", 1); put("ayah", 2); put("rating", 3); put("reviewed_at", DAY)
                            put("state", 2); put("stability", 1.5); put("difficulty", 2.5); put("due", 2 * DAY)
                        }.toString())
                }
                // The removal's ID sorts below every grade. Timestamp ties must still
                // retain this privacy/lifecycle boundary when the history limit is hit.
                db.activityEventQueries.insertEvent(id(0), OWNER, "hifz", "ayah_removed", "1:2",
                    DAY, "2026-10-13", "Asia/Tashkent", "user", 1,
                    """{"surah":1,"ayah":2}""")
            }
            val selected = db.localLearningQueries.selectRemoteHifzEvidence(OWNER, NOW).executeAsList()
            assertEquals(5000, selected.size)
            assertEquals("ayah_removed", selected.first().type)
            val repository = SqlLocalLearningRepository(db, { NOW }, { OWNER }, StandardTestDispatcher(testScheduler), TestCipher)
            assertEquals(0, repository.snapshot().sampleCount)
            assertTrue(repository.snapshot().predictions.isEmpty())
        }
    }

    private suspend fun withDatabase(block: suspend (TafakkurDb, NativeSqliteDriver) -> Unit) {
        val driver = NativeSqliteDriver(TafakkurDb.Schema, "remote-hifz-learning-test", onConfiguration = { it.copy(inMemory = true) })
        try {
            val db = createTafakkurDb(driver)
            db.syncEventQueries.seedSession()
            db.syncEventQueries.setSession(OWNER, "Asia/Tashkent")
            db.syncEventQueries.setCapture(1)
            SyncSchema.installTriggers(driver, SyncSchema.discover(driver), { SyncSchema.Policy(it, true) })
            block(db, driver)
        } finally { driver.close() }
    }

    private fun grade(index: Int) = ChangeDto(feature = "hifz", entity = "activityEvent", entityId = id(index), payload = buildJsonObject {
        put("type", "ayah_reviewed"); put("at", index * DAY); put("entityId", "1:2")
        put("localDate", "2026-10-13"); put("timezone", "Asia/Tashkent"); put("source", "api"); put("schemaVersion", 1)
        put("surah", 1); put("ayah", 2); put("rating", rating(index)); put("reviewed_at", index * DAY)
        put("state", 2); put("stability", 1.5); put("difficulty", 2.5); put("due", (index + 1) * DAY)
    })

    private fun rating(index: Int) = if (index % 3 == 0) 1 else 3
    private fun id(index: Int) = "12345678-1234-4234-8234-${index.toString().padStart(12, '0')}"

    private companion object {
        const val OWNER = "owner"
        const val DAY = 86_400_000L
        const val NOW = 100 * DAY
    }

    private object TestCipher : LocalAiCipher {
        override fun seal(plaintext: String) = "sealed:" + plaintext.reversed()
        override fun open(ciphertext: String): String {
            require(ciphertext.startsWith("sealed:"))
            return ciphertext.removePrefix("sealed:").reversed()
        }
    }
}
