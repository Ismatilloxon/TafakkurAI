package com.example.tafakkurai.settings

import com.example.tafakkurai.settings.data.RemoteAccountDeletionGateway
import com.example.tafakkurai.settings.data.SecureAccountDeletionStore
import com.example.tafakkurai.settings.domain.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import uz.tafakkur.domain.model.*
import uz.tafakkur.domain.repository.UserRepository
import uz.tafakkur.network.*
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class AccountDeletionGatewayTest {
    @Test fun offlineFailurePreservesLocalDataAndRetryUsesOriginalCredentialAndUuid() = runTest {
        val f = Fixture()
        f.remote.failure = IllegalStateException("offline")
        f.gateway.requestDeletion()
        assertTrue(f.gateway.state.value.pendingRequest)
        assertTrue(f.gateway.state.value.failed)
        assertEquals(0, f.wipes)
        assertEquals("original", f.tokens.accessToken())
        f.tokens.update("rotated", "refresh-2")
        f.remote.failure = null
        f.gateway.requestDeletion()
        assertEquals(listOf("original" to KEY, "original" to KEY), f.remote.deletions)
        assertEquals(1, f.keysGenerated)
        assertEquals(0, f.wipes)
        assertNotNull(f.gateway.state.value.receipt)
    }

    @Test fun coldLaunchRestoresReceiptAndRequiresExplicitAcknowledgementBeforeLocalWipe() = runTest {
        val f = Fixture()
        f.gateway.requestDeletion()
        assertEquals(0, f.wipes)
        val relaunched = f.newGateway()
        assertEquals(f.gateway.state.value.receipt, relaunched.state.value.receipt)
        assertTrue(relaunched.state.value.pendingRequest)
        relaunched.acknowledgeAndWipe()
        assertEquals(1, f.wipes)
        assertNull(f.tokens.accessToken())
        assertNull(f.store.get(ACCOUNT_DELETION_ATTEMPT_KEY))
        assertFalse(relaunched.state.value.pendingRequest)
        assertEquals(AccountDeletionStatus.PENDING_EXTERNAL_CLEANUP, relaunched.lastAcknowledgedReceipt()?.status)
        assertEquals(KEY, f.newGateway().lastAcknowledgedReceipt()?.requestId)
        assertEquals(1, f.remote.deletions.size)
    }

    @Test fun failedLocalCleanupKeepsReceiptAndCredentialsForRetryWithoutAnotherDelete() = runTest {
        val f = Fixture()
        f.gateway.requestDeletion()
        f.wipeFailure = IllegalStateException("local wipe failed")
        f.gateway.acknowledgeAndWipe()
        assertTrue(f.gateway.state.value.failed)
        assertTrue(f.gateway.state.value.pendingRequest)
        assertNotNull(f.newGateway().state.value.receipt)
        assertEquals("original", f.tokens.accessToken())
        f.wipeFailure = null
        f.gateway.acknowledgeAndWipe()
        assertFalse(f.gateway.state.value.pendingRequest)
        assertEquals(1, f.remote.deletions.size)
        assertEquals(2, f.wipes)
    }

    @Test fun concurrentConfirmationsSendOnlyOneDeletion() = runTest {
        val f = Fixture()
        val barrier = CompletableDeferred<Unit>()
        f.remote.barrier = barrier
        val first = launch { f.gateway.requestDeletion() }
        runCurrent()
        assertTrue(f.gateway.state.value.busy)
        val second = launch { f.gateway.requestDeletion() }
        barrier.complete(Unit)
        first.join(); second.join()
        assertEquals(1, f.remote.deletions.size)
        assertEquals(1, f.keysGenerated)
    }

    @Test fun pollUsesOriginalJwtAndKeyEvenAfterAuthRevocation() = runTest {
        val f = Fixture()
        f.gateway.requestDeletion()
        f.tokens.clear()
        f.remote.receipt = f.remote.receipt.copy(status = AccountDeletionStatus.DELETED)
        f.gateway.refreshReceipt()
        assertEquals(listOf("original" to KEY), f.remote.polls)
        assertEquals(AccountDeletionStatus.DELETED, f.gateway.state.value.receipt?.status)
    }

    @Test fun storageWriteFailureStopsBeforeServerMutationAndLocalWipe() = runTest {
        val f = Fixture()
        f.store.failWrites = true
        f.gateway.requestDeletion()
        assertTrue(f.gateway.state.value.failed)
        assertTrue(f.remote.deletions.isEmpty())
        assertEquals(0, f.wipes)
        assertEquals("original", f.tokens.accessToken())
    }

    @Test fun lostReceiptPersistenceStillRetriesWithSavedOriginalKeyAndNeverWipes() = runTest {
        val f = Fixture()
        f.remote.onDelete = { f.store.failWrites = true }
        f.gateway.requestDeletion()
        assertTrue(f.gateway.state.value.failed)
        assertNull(f.gateway.state.value.receipt)
        assertEquals(0, f.wipes)
        f.store.failWrites = false
        f.remote.onDelete = {}
        val relaunched = f.newGateway()
        relaunched.requestDeletion()
        assertEquals(listOf("original" to KEY, "original" to KEY), f.remote.deletions)
        assertEquals(1, f.keysGenerated)
    }

    @Test fun corruptRecoveryDataBlocksAccountActionsWithoutServerCalls() = runTest {
        val f = Fixture()
        f.store.put(ACCOUNT_DELETION_ATTEMPT_KEY, "not-json")
        val relaunched = f.newGateway()
        assertTrue(relaunched.state.value.pendingRequest)
        assertTrue(relaunched.state.value.storageUnavailable)
        relaunched.requestDeletion()
        relaunched.acknowledgeAndWipe()
        assertTrue(f.remote.deletions.isEmpty())
        assertEquals(0, f.wipes)
    }

    @Test fun wrongServerRequestIdCannotAuthorizeLocalWipe() = runTest {
        val f = Fixture()
        f.remote.receipt = f.remote.receipt.copy(requestId = "other")
        f.gateway.requestDeletion()
        f.gateway.acknowledgeAndWipe()
        assertTrue(f.gateway.state.value.failed)
        assertNull(f.gateway.state.value.receipt)
        assertEquals(0, f.wipes)
    }

    @Test fun expiredInitialSessionIsRefreshedBeforeDeletionCredentialsAreFrozen() = runTest {
        val f = Fixture()
        f.remote.onPreflight = { f.tokens.update("fresh", "refresh") }
        f.gateway.requestDeletion()
        assertEquals(listOf("fresh" to KEY), f.remote.deletions)
        assertEquals(1, f.remote.preflights)
    }

    @Test fun anAtomicCancellationFenceUnlocksWithoutWipingAndNextAttemptUsesNewKey() = runTest {
        val f = Fixture()
        f.remote.failure = AccountDeletionAuthorizationRejected()
        f.gateway.requestDeletion()
        assertTrue(f.gateway.state.value.cancelled)
        assertFalse(f.gateway.state.value.pendingRequest)
        assertNull(f.store.get(ACCOUNT_DELETION_ATTEMPT_KEY))
        assertEquals(0, f.wipes)
        assertEquals("original", f.tokens.accessToken())
        f.remote.failure = null
        f.remote.receipt = f.remote.receipt.copy(requestId = SECOND_KEY)
        f.gateway.requestDeletion()
        assertEquals(listOf("original" to KEY, "original" to SECOND_KEY), f.remote.deletions)
        assertEquals(2, f.remote.preflights)
    }

    @Test fun cancellationReturningAnAppliedReceiptStillRequiresAcknowledgementAndWipe() = runTest {
        val f = Fixture()
        f.remote.failure = AccountDeletionAuthorizationRejected()
        f.remote.cancellation = AccountDeletionCancellation.AlreadyDeleted(f.remote.receipt)
        f.gateway.requestDeletion()
        assertTrue(f.gateway.state.value.pendingRequest)
        assertNotNull(f.gateway.state.value.receipt)
        assertEquals(0, f.wipes)
    }

    @Test fun failedCancellationCannotUnlockOrDropUncertainDeletionCredentials() = runTest {
        val f = Fixture()
        f.remote.failure = AccountDeletionAuthorizationRejected()
        f.remote.cancellationFailure = IllegalStateException("offline")
        f.gateway.requestDeletion()
        assertTrue(f.gateway.state.value.pendingRequest)
        assertTrue(f.gateway.state.value.failed)
        assertNotNull(f.store.get(ACCOUNT_DELETION_ATTEMPT_KEY))
        assertEquals(0, f.wipes)
    }

    private class Fixture {
        val store = MemoryStore()
        val tokens = PersistentTokenProvider(store).apply { update("original", "refresh") }
        val remote = Remote()
        var wipes = 0
        var keysGenerated = 0
        var wipeFailure: Exception? = null
        val order = mutableListOf<String>()
        val gateway = newGateway()
        fun newGateway() = RemoteAccountDeletionGateway(
            remote, tokens, SecureAccountDeletionStore(store),
            object : DeletedAccountLocalDataGateway {
                override suspend fun clearDeletedAccount() { order += "wipe"; wipes++; wipeFailure?.let { throw it } }
            },
            pauseAccount = { order += "pause" }, newRequestKey = { keysGenerated++; if (keysGenerated == 1) KEY else SECOND_KEY },
        )
    }

    private class MemoryStore : KeyValueStore {
        private val values = mutableMapOf<String, String>()
        var failWrites = false
        override fun get(key: String) = values[key]
        override fun put(key: String, value: String?) {
            if (failWrites) throw SecureStorageException()
            if (value == null) values.remove(key) else values[key] = value
        }
    }

    private class Remote : UserRepository {
        val deletions = mutableListOf<Pair<String, String>>()
        val polls = mutableListOf<Pair<String, String>>()
        var receipt = AccountDeletionReceipt(AccountDeletionStatus.PENDING_EXTERNAL_CLEANUP, KEY, "2026-10-13T07:00:00Z", false)
        var failure: Exception? = null
        var barrier: CompletableDeferred<Unit>? = null
        var onDelete: () -> Unit = {}
        var onPreflight: () -> Unit = {}
        var preflights = 0
        var cancellation: AccountDeletionCancellation = AccountDeletionCancellation.Cancelled(KEY)
        var cancellationFailure: Exception? = null
        override suspend fun deleteAccount(accessToken: String, requestKey: String): AccountDeletionReceipt {
            deletions += accessToken to requestKey
            barrier?.await(); failure?.let { throw it }; onDelete()
            return receipt
        }
        override suspend fun accountDeletionReceipt(accessToken: String, requestKey: String): AccountDeletionReceipt {
            polls += accessToken to requestKey
            return receipt
        }
        override suspend fun cancelAccountDeletion(accessToken: String, requestKey: String): AccountDeletionCancellation {
            cancellationFailure?.let { throw it }
            return cancellation
        }
        override suspend fun getMe(): Me {
            preflights++; onPreflight()
            return Me(
            UserProfile("test-user", "", null, null, null, "google", "", null, null, null, null,
                "en", "hanafi", "mwl", emptyList(), true),
            Gamification(0, 1, 0, 100),
            )
        }
        override suspend fun updateProfile(displayName: String?, handle: String?, gender: String?, birthDate: String?, language: String?): UserProfile = error("unused")
        override suspend fun replaceInterests(interests: List<String>): UserProfile = error("unused")
        override suspend fun updatePrayerSettings(city: String?, country: String?, madhab: String, calcMethod: String): UserProfile = error("unused")
        override suspend fun completeOnboarding(): UserProfile = error("unused")
        override suspend fun uploadPhoto(bytes: ByteArray, filename: String, contentType: String): String = error("unused")
        override suspend fun setEmail(email: String): UserProfile = error("unused")
        override suspend fun startPhoneAttach(phone: String): String = error("unused")
        override suspend fun verifyPhoneAttach(verificationId: String, code: String): UserProfile = error("unused")
    }

    companion object {
        const val KEY = "6e9d6a5f-2222-4f31-8ad9-22ef03e2c843"
        const val SECOND_KEY = "36e699ea-c7ac-4842-9bdb-fa06606c0258"
    }
}
