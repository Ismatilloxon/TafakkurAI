package com.example.tafakkurai.onboarding

import com.example.tafakkurai.AppPrefs
import com.example.tafakkurai.onboarding.data.LocalAuthenticatedAccountPreparer
import com.example.tafakkurai.onboarding.domain.AccountReplacementRequiresConfirmation
import com.example.tafakkurai.sync.SyncSqliteFixture
import com.example.tafakkurai.sync.exec
import kotlinx.coroutines.test.runTest
import uz.tafakkur.network.InMemoryTokenProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuthenticatedAccountPersistenceTest {
    @Test
    fun firstLoginWithOnlyDevicePreferencesNeedsNoReplacementConsent() = runTest {
        val fixture = SyncSqliteFixture(backgroundScope)
        try {
            fixture.db.appPrefQueries.put(AppPrefs.LANGUAGE, "uz-Cyrl")
            fixture.db.appPrefQueries.put(AppPrefs.INSTALL_MARKER, "1")
            val tokens = InMemoryTokenProvider().apply { update("access", "refresh") }
            val preparer = LocalAuthenticatedAccountPreparer(fixture.db, fixture.engine, fixture.scheduler, tokens) {}
            preparer.prepareAuthenticatedAccount("new-owner", "New owner")
            assertTrue(tokens.isLoggedIn())
            assertEquals("new-owner", fixture.db.appPrefQueries.selectOne(AppPrefs.USER_ID).executeAsOneOrNull())
            assertEquals("uz-Cyrl", fixture.db.appPrefQueries.selectOne(AppPrefs.LANGUAGE).executeAsOneOrNull())
        } finally { fixture.close() }
    }

    @Test
    fun sameAccountReauthenticationPreservesOfflineSourceRowsCursorAndUuid() = runTest {
        val fixture = SyncSqliteFixture(backgroundScope)
        try {
            fixture.db.appPrefQueries.put(AppPrefs.USER_ID, "owner")
            fixture.db.appPrefQueries.put("private.note", "Recorded private data")
            fixture.engine.attach("owner", "Asia/Tashkent")
            assertTrue(fixture.record())
            fixture.outbox.saveCursor("owner", 99, fixture.time)
            fixture.engine.detach(clearAccountQueue = false) // terminal refresh-token rejection
            val tokens = InMemoryTokenProvider().apply { update("new-access", "new-refresh") }
            var resets = 0
            val preparer = LocalAuthenticatedAccountPreparer(fixture.db, fixture.engine, fixture.scheduler, tokens) { resets++ }
            preparer.prepareAuthenticatedAccount("owner", "Owner")
            fixture.engine.attach("owner", "Asia/Tashkent")
            assertEquals("Recorded private data", fixture.db.appPrefQueries.selectOne("private.note").executeAsOneOrNull())
            assertEquals(listOf(SyncSqliteFixture.EVENT_ID), fixture.queuedIds())
            assertEquals(99L, fixture.outbox.cursor("owner"))
            assertEquals(0, resets)
            assertTrue(tokens.isLoggedIn())
        } finally { fixture.close() }
    }

    @Test
    fun differentAccountAndLegacyLocalProfileNeverUploadOldPrivateRows() = runTest {
        for (previousOwner in listOf("old-server-owner", "legacy-local-only-uuid", "")) {
            val fixture = SyncSqliteFixture(backgroundScope)
            try {
                if (previousOwner.isNotEmpty()) fixture.db.appPrefQueries.put(AppPrefs.USER_ID, previousOwner)
                fixture.db.appPrefQueries.put(AppPrefs.LANGUAGE, "uz-Cyrl")
                fixture.db.appPrefQueries.put(AppPrefs.ONBOARDING_SEEN, "1")
                fixture.db.appPrefQueries.put("private.note", "Old private data")
                fixture.db.appPrefQueries.put(AppPrefs.AI_CLOUD_CONVERSATION_ENABLED, "true")
                fixture.db.profilePhotoQueries.savePhoto(byteArrayOf(1, 2, 3), fixture.time, 1, 0, null)
                if (previousOwner.isNotEmpty()) fixture.engine.attach(previousOwner, "Asia/Tashkent")
                assertTrue(fixture.record())
                fixture.outbox.saveCursor(previousOwner, 99, fixture.time)
                val tokens = InMemoryTokenProvider().apply { update("new-access", "new-refresh") }
                var resets = 0
                val preparer = LocalAuthenticatedAccountPreparer(fixture.db, fixture.engine, fixture.scheduler, tokens) { resets++ }
                assertFailsWith<AccountReplacementRequiresConfirmation> {
                    preparer.prepareAuthenticatedAccount("new-server-owner", "New owner")
                }
                assertFalse(tokens.isLoggedIn())
                assertEquals("Old private data", fixture.db.appPrefQueries.selectOne("private.note").executeAsOneOrNull())
                assertEquals(previousOwner.takeIf { it.isNotEmpty() }, fixture.db.appPrefQueries.selectOne(AppPrefs.USER_ID).executeAsOneOrNull())
                assertEquals(listOf(SyncSqliteFixture.EVENT_ID), fixture.queuedIds())
                assertEquals(99L, fixture.outbox.cursor(previousOwner))
                assertEquals(0, resets)
                tokens.update("confirmed-access", "confirmed-refresh")
                preparer.prepareAuthenticatedAccount("new-server-owner", "New owner", replaceLocalData = true)
                fixture.engine.attach("new-server-owner", "Asia/Tashkent")
                assertEquals("new-server-owner", fixture.db.appPrefQueries.selectOne(AppPrefs.USER_ID).executeAsOneOrNull())
                assertEquals("uz-Cyrl", fixture.db.appPrefQueries.selectOne(AppPrefs.LANGUAGE).executeAsOneOrNull())
                assertEquals("1", fixture.db.appPrefQueries.selectOne(AppPrefs.ONBOARDING_SEEN).executeAsOneOrNull())
                assertNull(fixture.db.appPrefQueries.selectOne("private.note").executeAsOneOrNull())
                assertNull(fixture.db.appPrefQueries.selectOne(AppPrefs.AI_CLOUD_CONVERSATION_ENABLED).executeAsOneOrNull())
                assertNull(fixture.db.profilePhotoQueries.selectPhotoState().executeAsOneOrNull())
                assertTrue(fixture.db.activityEventQueries.selectRecent(100).executeAsList().isEmpty())
                assertTrue(fixture.queuedIds().isEmpty())
                assertEquals(0L, fixture.outbox.cursor(previousOwner))
                assertEquals(1, resets)
            } finally { fixture.close() }
        }
    }

    @Test
    fun wipeFailureRollsBackPrivateRowsIdentityAndQueueAndRejectsNewSession() = runTest {
        val fixture = SyncSqliteFixture(backgroundScope)
        try {
            fixture.db.appPrefQueries.put(AppPrefs.USER_ID, "old-owner")
            fixture.db.appPrefQueries.put("private.note", "Keep on failed wipe")
            fixture.engine.attach("old-owner", "Asia/Tashkent")
            assertTrue(fixture.record())
            fixture.driver.exec("CREATE TRIGGER fail_account_wipe BEFORE DELETE ON activityEvent BEGIN SELECT RAISE(ABORT, 'wipe failed'); END")
            val tokens = InMemoryTokenProvider().apply { update("new-access", "new-refresh") }
            var resets = 0
            val preparer = LocalAuthenticatedAccountPreparer(fixture.db, fixture.engine, fixture.scheduler, tokens) { resets++ }
            assertFails { preparer.prepareAuthenticatedAccount("new-owner", "New owner", replaceLocalData = true) }
            assertEquals("old-owner", fixture.db.appPrefQueries.selectOne(AppPrefs.USER_ID).executeAsOneOrNull())
            assertEquals("Keep on failed wipe", fixture.db.appPrefQueries.selectOne("private.note").executeAsOneOrNull())
            assertEquals(listOf(SyncSqliteFixture.EVENT_ID), fixture.queuedIds())
            assertEquals(1, fixture.db.activityEventQueries.selectRecent(10).executeAsList().size)
            assertEquals("0", fixture.capture())
            assertEquals(0, resets)
            assertFalse(tokens.isLoggedIn())
        } finally { fixture.close() }
    }

    @Test
    fun interruptedMemoryInvalidationIsRetriedBeforeNextAuthenticatedShell() = runTest {
        val fixture = SyncSqliteFixture(backgroundScope)
        try {
            fixture.db.appPrefQueries.put(AppPrefs.USER_ID, "old-owner")
            val tokens = InMemoryTokenProvider().apply { update("new-access", "new-refresh") }
            var resets = 0
            val preparer = LocalAuthenticatedAccountPreparer(fixture.db, fixture.engine, fixture.scheduler, tokens) {
                if (++resets == 1) error("Memory invalidation interrupted")
            }
            assertFails { preparer.prepareAuthenticatedAccount("new-owner", "New owner") }
            assertFalse(tokens.isLoggedIn())
            tokens.update("retry-access", "retry-refresh")
            preparer.prepareAuthenticatedAccount("new-owner", "New owner")
            assertEquals(2, resets)
            assertTrue(tokens.isLoggedIn())
            assertEquals("0", fixture.capture(), "Only App's authenticated attach may re-arm sync")
        } finally { fixture.close() }
    }
}
