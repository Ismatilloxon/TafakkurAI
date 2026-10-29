package com.example.tafakkurai.settings.domain

import kotlinx.coroutines.flow.StateFlow

enum class AccountDeletionStatus { DELETED, PENDING_EXTERNAL_CLEANUP }

/** Server acknowledgement; pending provider/media cleanup is never presented as complete. */
data class AccountDeletionReceipt(
    val status: AccountDeletionStatus,
    val requestId: String,
    val deletedAt: String,
    val appleRevocationRequired: Boolean,
) {
    init {
        require(requestId.isNotBlank() && deletedAt.isNotBlank())
    }
}

/** Public recovery state deliberately excludes the preserved authorization credential. */
data class AccountDeletionState(
    val pendingRequest: Boolean = false,
    val busy: Boolean = false,
    val failed: Boolean = false,
    val storageUnavailable: Boolean = false,
    val cancelled: Boolean = false,
    val receipt: AccountDeletionReceipt? = null,
)

sealed interface AccountDeletionCancellation {
    data class Cancelled(val requestId: String) : AccountDeletionCancellation
    data class AlreadyDeleted(val receipt: AccountDeletionReceipt) : AccountDeletionCancellation
}

class AccountDeletionAuthorizationRejected : Exception("account_deletion_authorization_rejected")

/** One durable, idempotent deletion flow shared by Settings and the app-level recovery gate. */
interface SettingsDeletionGateway {
    val state: StateFlow<AccountDeletionState>
    fun lastAcknowledgedReceipt(): AccountDeletionReceipt? = null
    suspend fun requestDeletion()
    suspend fun refreshReceipt()
    suspend fun acknowledgeAndWipe()
}

/** Local teardown after server acknowledgement. Never flushes or invokes remote sign-out. */
interface DeletedAccountLocalDataGateway {
    suspend fun clearDeletedAccount()
}

data class SettingsPublicLinks(
    val privacyPolicyUrl: String? = null,
    val termsUrl: String? = null,
    val supportUrl: String? = null,
) {
    init {
        listOfNotNull(privacyPolicyUrl, termsUrl, supportUrl).forEach {
            require(it.startsWith("https://") && it.substringAfter("https://").substringBefore('/').isNotBlank())
            require(it.none(Char::isWhitespace))
        }
    }
    val available: Boolean get() = listOfNotNull(privacyPolicyUrl, termsUrl, supportUrl).isNotEmpty()
}
