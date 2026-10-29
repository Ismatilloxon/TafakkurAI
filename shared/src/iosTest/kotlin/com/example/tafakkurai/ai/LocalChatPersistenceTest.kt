package com.example.tafakkurai.ai

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.example.tafakkurai.ai.data.SqlLocalChatRepository
import com.example.tafakkurai.ai.data.SqlLocalActivityContext
import com.example.tafakkurai.ai.domain.LocalAiCipher
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.db.createTafakkurDb
import com.example.tafakkurai.sync.ActivityLog
import com.example.tafakkurai.sync.SyncSchema
import kotlin.test.*

class LocalChatPersistenceTest {
    // A reversible test-only cipher: production binds platform authenticated encryption.
    private val cipher = object : LocalAiCipher {
        override fun seal(plaintext: String) = "sealed:" + plaintext.reversed()
        override fun open(ciphertext: String) = ciphertext.removePrefix("sealed:").reversed()
    }

    @Test fun encryptedPilotHistoryUpgradesWithoutLosingTextAndBoundEnvelopesRejectTransplants() = database { db, _ ->
        db.localAiQueries.insertMessage("pilot", "alice", "me", cipher.seal("pilot message"), 1L)
        val store = SqlLocalChatRepository(db, cipher, { "alice" })
        assertEquals("pilot message", store.history().single().text)
        val payload = db.localAiQueries.messages("alice").executeAsOne().payload
        assertTrue(cipher.open(payload).startsWith("TafakkurAI.Chat.v1\n"))
        db.localAiQueries.insertMessage("copied", "bob", "me", payload, 1L)
        assertFails { SqlLocalChatRepository(db, cipher, { "bob" }).history() }
    }

    @Test fun ciphertextPersistsAcrossRepositoryRecreationAndIsNeverSyncable() = database { db, driver ->
        val store = SqlLocalChatRepository(db, cipher, { "alice" }, { 1L })
        store.append("me", "my private question")
        assertFalse(db.localAiQueries.messages("alice").executeAsOne().payload.contains("private"))
        val recreated = SqlLocalChatRepository(db, cipher, { "alice" })
        assertEquals("my private question", recreated.history().single().text)
        assertTrue(SyncSchema.discover(driver).none { it.name.startsWith("localAi") })
        assertTrue(SyncSchema.localAccountTableNames(driver).contains("localAiMessage"))
    }

    @Test fun accountsAndPrivacyPreferencesAreIsolatedAndClearIsPersistent() = database { db, _ ->
        var owner = "alice"
        val store = SqlLocalChatRepository(db, cipher, { owner })
        store.append("me", "private")
        store.setPersonalization(true)
        owner = "bob"
        assertTrue(store.history().isEmpty())
        assertFalse(store.preferences().personalization)
        store.append("me", "bob message")
        store.clear()
        assertEquals(0, store.history().size)
        owner = "alice"
        assertEquals("private", store.history().single().text)
        assertTrue(store.preferences().personalization)
    }

    @Test fun encryptionFailureNeverWritesAPlaintextRow() = database { db, _ ->
        val unavailable = object : LocalAiCipher {
            override fun seal(plaintext: String): String = error("unavailable")
            override fun open(ciphertext: String): String = error("unavailable")
        }
        val store = SqlLocalChatRepository(db, unavailable, { "owner" })
        assertFails { store.append("me", "sensitive") }
        assertTrue(db.localAiQueries.messages("owner").executeAsList().isEmpty())
    }

    @Test fun historyIsBoundedAndLocalActivitiesDoNotQueueUploads() = database { db, _ ->
        var time = 0L
        val store = SqlLocalChatRepository(db, cipher, { "owner" }, { ++time })
        repeat(120) { store.append("me", "message $it") }
        assertEquals(100, store.history().size)
        assertEquals("message 20", store.history().first().text)
        assertEquals("message 119", store.history().last().text)
        val activity = ActivityLog(db, enqueueForSync = false)
        assertTrue(activity.record("learn", "study_started"))
        assertEquals(1, db.activityEventQueries.selectRecent(100).executeAsList().size)
        assertEquals(0L, db.syncEventQueries.pendingCount("").executeAsOne())
    }

    @Test fun activityContextOnlyCountsTheSelectedLocalOwner() = database { db, _ ->
        for (owner in listOf("alice", "bob")) {
            db.activityEventQueries.insertEvent(owner, owner, "sleep", "sleep_ended", owner,
                1_000L, "2026-09-08", "Asia/Tashkent", "user", 1, "{}")
        }
        val context = SqlLocalActivityContext(db, { "alice" }, { "2026-09-08" })
        assertEquals(1L, context.counts().single().count)
    }

    private fun database(block: (TafakkurDb, NativeSqliteDriver) -> Unit) {
        val driver = NativeSqliteDriver(TafakkurDb.Schema, "local-chat-test", onConfiguration = { it.copy(inMemory = true) })
        try { block(createTafakkurDb(driver), driver) } finally { driver.close() }
    }
}
