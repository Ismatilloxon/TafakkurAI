package com.example.tafakkurai.settings.data

import com.example.tafakkurai.settings.domain.AccountDeletionReceipt
import com.example.tafakkurai.settings.domain.AccountDeletionState
import com.example.tafakkurai.settings.domain.AccountDeletionStatus
import com.example.tafakkurai.settings.domain.AccountDeletionAuthorizationRejected
import com.example.tafakkurai.settings.domain.AccountDeletionCancellation
import com.example.tafakkurai.settings.domain.DeletedAccountLocalDataGateway
import com.example.tafakkurai.settings.domain.SettingsDeletionGateway
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import uz.tafakkur.domain.repository.UserRepository
import uz.tafakkur.network.KeyValueStore
import uz.tafakkur.network.TokenProvider
import uz.tafakkur.network.ACCOUNT_DELETION_ATTEMPT_KEY

/** Separate from auth tokens: session revocation must not destroy deletion recovery credentials. */
class SecureAccountDeletionStore(private val store: KeyValueStore) {
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = false }

    internal fun read(): StoredDeletionAttempt? = store.get(ACCOUNT_DELETION_ATTEMPT_KEY)?.let {
        json.decodeFromString<StoredDeletionAttempt>(it).also { value -> value.validate() }
    }

    internal fun save(attempt: StoredDeletionAttempt) {
        attempt.validate()
        val value = json.encodeToString(StoredDeletionAttempt.serializer(), attempt)
        store.put(ACCOUNT_DELETION_ATTEMPT_KEY, value)
        check(store.get(ACCOUNT_DELETION_ATTEMPT_KEY) == value) // Fail closed before a destructive server request.
    }

    internal fun clear() {
        store.put(ACCOUNT_DELETION_ATTEMPT_KEY, null)
        check(store.get(ACCOUNT_DELETION_ATTEMPT_KEY) == null)
    }

    internal fun rememberReceipt(receipt: AccountDeletionReceipt) {
        val value = json.encodeToString(StoredDeletionReceipt.serializer(), receipt.stored())
        store.put(LAST_RECEIPT_KEY, value)
        check(store.get(LAST_RECEIPT_KEY) == value)
    }

    internal fun lastReceipt(): AccountDeletionReceipt? = store.get(LAST_RECEIPT_KEY)?.let {
        json.decodeFromString<StoredDeletionReceipt>(it).toDomain()
    }

    private companion object { const val LAST_RECEIPT_KEY = "account.lastDeletionReceipt.v1" }

}

@Serializable
internal data class StoredDeletionAttempt(
    val accessToken: String,
    val requestKey: String,
    val receipt: StoredDeletionReceipt? = null,
) {
    fun validate() {
        require(accessToken.isNotBlank())
        require(requestKey.matches(Regex("[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}")))
        receipt?.toDomain()
    }
}

@Serializable
internal data class StoredDeletionReceipt(
    val pending: Boolean,
    val requestId: String,
    val deletedAt: String,
    val appleRevocationRequired: Boolean,
) {
    fun toDomain() = AccountDeletionReceipt(
        if (pending) AccountDeletionStatus.PENDING_EXTERNAL_CLEANUP else AccountDeletionStatus.DELETED,
        requestId, deletedAt, appleRevocationRequired,
    )
}

private fun AccountDeletionReceipt.stored() = StoredDeletionReceipt(
    status == AccountDeletionStatus.PENDING_EXTERNAL_CLEANUP, requestId, deletedAt, appleRevocationRequired,
)

/** Owns persistence and remote/local sequencing, independent of screen lifetimes. */
class RemoteAccountDeletionGateway(
    private val users: UserRepository,
    private val tokens: TokenProvider,
    private val attempts: SecureAccountDeletionStore,
    private val local: DeletedAccountLocalDataGateway,
    private val pauseAccount: suspend () -> Unit,
    private val newRequestKey: () -> String,
) : SettingsDeletionGateway {
    private val gate = Mutex()
    private var attempt: StoredDeletionAttempt? = null
    private val mutableState = MutableStateFlow(AccountDeletionState())
    override val state = mutableState.asStateFlow()
    override fun lastAcknowledgedReceipt(): AccountDeletionReceipt? = try { attempts.lastReceipt() } catch (_: Exception) { null }

    init {
        try {
            attempt = attempts.read()
            mutableState.value = AccountDeletionState(
                pendingRequest = attempt != null,
                receipt = attempt?.receipt?.toDomain(),
            )
        } catch (_: Exception) {
            // Corrupt/unavailable recovery storage must never open another account's UI.
            mutableState.value = AccountDeletionState(pendingRequest = true, failed = true, storageUnavailable = true)
        }
    }

    override suspend fun requestDeletion() = gate.withLock {
        if (mutableState.value.storageUnavailable || attempt?.receipt != null) return@withLock
        mutableState.value = mutableState.value.copy(busy = true, failed = false)
        try {
            val current = attempt ?: run {
                // Allow the ordinary client to refresh an expired session before the durable
                // quarantine. The original refreshed JWT is then frozen for this request.
                users.getMe()
                StoredDeletionAttempt(accessToken = requireNotNull(tokens.accessToken()), requestKey = newRequestKey())
                    .also { attempts.save(it); attempt = it }
            }
            mutableState.value = AccountDeletionState(pendingRequest = true, busy = true)
            pauseAccount()
            persistReceipt(users.deleteAccount(current.accessToken, current.requestKey))
        } catch (cancelled: CancellationException) {
            mutableState.value = mutableState.value.copy(busy = false)
            throw cancelled
        } catch (_: AccountDeletionAuthorizationRejected) {
            reconcileRejectedAuthorization()
        } catch (_: Exception) {
            mutableState.value = mutableState.value.copy(pendingRequest = attempt != null, busy = false, failed = true)
        }
    }

    override suspend fun refreshReceipt() = gate.withLock {
        val current = attempt ?: return@withLock
        mutableState.value = mutableState.value.copy(busy = true, failed = false)
        try {
            pauseAccount()
            persistReceipt(users.accountDeletionReceipt(current.accessToken, current.requestKey))
        } catch (cancelled: CancellationException) {
            mutableState.value = mutableState.value.copy(busy = false)
            throw cancelled
        } catch (_: Exception) {
            mutableState.value = mutableState.value.copy(busy = false, failed = true)
        }
    }

    override suspend fun acknowledgeAndWipe() = gate.withLock {
        val receipt = attempt?.receipt?.toDomain() ?: return@withLock
        mutableState.value = mutableState.value.copy(busy = true, failed = false)
        try {
            pauseAccount()
            local.clearDeletedAccount()
            // Recovery credentials survive all teardown failures, including token-store writes.
            tokens.clear()
            // Nonsecret request/status receipt remains available for following external cleanup.
            attempts.rememberReceipt(receipt)
            attempts.clear()
            attempt = null
            mutableState.value = AccountDeletionState()
        } catch (cancelled: CancellationException) {
            mutableState.value = mutableState.value.copy(busy = false)
            throw cancelled
        } catch (_: Exception) {
            mutableState.value = mutableState.value.copy(busy = false, failed = true)
        }
    }

    private fun persistReceipt(receipt: AccountDeletionReceipt) {
        val current = requireNotNull(attempt)
        require(receipt.requestId == current.requestKey)
        val updated = current.copy(receipt = receipt.stored())
        attempts.save(updated)
        attempt = updated
        mutableState.value = AccountDeletionState(pendingRequest = true, receipt = receipt)
    }

    private suspend fun reconcileRejectedAuthorization() {
        val current = attempt ?: return
        try {
            // Only the backend's atomic key cancellation fence proves an expired request
            // cannot still apply. A missing receipt / failed request is never sufficient.
            when (val result = users.cancelAccountDeletion(current.accessToken, current.requestKey)) {
                is AccountDeletionCancellation.AlreadyDeleted -> persistReceipt(result.receipt)
                is AccountDeletionCancellation.Cancelled -> {
                    require(result.requestId == current.requestKey)
                    attempts.clear()
                    attempt = null
                    mutableState.value = AccountDeletionState(cancelled = true)
                }
            }
        } catch (cancelled: CancellationException) {
            mutableState.value = mutableState.value.copy(busy = false)
            throw cancelled
        } catch (_: Exception) {
            mutableState.value = mutableState.value.copy(busy = false, failed = true)
        }
    }
}
