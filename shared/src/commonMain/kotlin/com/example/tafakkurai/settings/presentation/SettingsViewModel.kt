package com.example.tafakkurai.settings.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tafakkurai.settings.domain.GetSettingsUseCase
import com.example.tafakkurai.settings.domain.ObserveSettingsSyncUseCase
import com.example.tafakkurai.settings.domain.SetCloudConversationUseCase
import com.example.tafakkurai.settings.domain.SettingsSyncStatus
import com.example.tafakkurai.settings.domain.SignOutSettingsUseCase
import com.example.tafakkurai.settings.domain.SyncSettingsNowUseCase
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import com.example.tafakkurai.settings.domain.SettingsDeletionGateway
import com.example.tafakkurai.settings.domain.AccountDeletionState
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.tafakkurai.settings.domain.SignOutResult
import uz.tafakkur.core.feedback.SnackbarController
import uz.tafakkur.core.feedback.SnackbarType

data class SettingsUiState(
    val cloudConversationEnabled: Boolean = false,
    val signingOut: Boolean = false,
    val signOutFailed: Boolean = false,
)

class SettingsViewModel(
    getSettings: GetSettingsUseCase,
    private val setCloudConversation: SetCloudConversationUseCase,
    observeSync: ObserveSettingsSyncUseCase,
    private val syncNow: SyncSettingsNowUseCase,
    private val signOut: SignOutSettingsUseCase,
    private val deletion: SettingsDeletionGateway? = null,
    private val notices: SnackbarController? = null,
) : ViewModel() {
    var state by mutableStateOf(
        SettingsUiState(cloudConversationEnabled = getSettings().cloudConversationEnabled),
    )
        private set

    val syncStatus: StateFlow<SettingsSyncStatus> = observeSync()
    val deletionState: StateFlow<AccountDeletionState> = deletion?.state ?: MutableStateFlow(AccountDeletionState())

    fun setCloudConversationEnabled(enabled: Boolean) {
        if (deletionState.value.pendingRequest || deletionState.value.busy) return
        setCloudConversation(enabled)
        state = state.copy(cloudConversationEnabled = enabled)
    }

    fun syncNow() { if (!deletionState.value.pendingRequest && !deletionState.value.busy) syncNow.invoke() }

    fun signOut(onSuccess: () -> Unit) {
        if (state.signingOut || deletionState.value.pendingRequest || deletionState.value.busy) return
        state = state.copy(signingOut = true, signOutFailed = false)
        viewModelScope.launch {
            runCatching { signOut() }
                .onSuccess { result ->
                    // App-wide snackbar: it must survive the navigation to the sign-in screen.
                    if (result == SignOutResult.KEPT_UNSYNCED) {
                        notices?.show(SnackbarType.WARNING, textKey = "settings.signout.unsynced_kept")
                    }
                    onSuccess()
                }
                .onFailure { state = state.copy(signingOut = false, signOutFailed = true) }
        }
    }

    fun dismissSignOutError() {
        state = state.copy(signOutFailed = false)
    }

    fun deleteAccount() {
        if (state.signingOut || deletionState.value.busy) return
        viewModelScope.launch { deletion?.requestDeletion() }
    }

    fun refreshDeletionReceipt() {
        if (deletionState.value.busy) return
        viewModelScope.launch { deletion?.refreshReceipt() }
    }

    fun acknowledgeDeletion(onSuccess: () -> Unit) {
        if (deletionState.value.busy || deletionState.value.receipt == null) return
        viewModelScope.launch {
            deletion?.acknowledgeAndWipe()
            if (!deletionState.value.pendingRequest) onSuccess()
        }
    }
}
