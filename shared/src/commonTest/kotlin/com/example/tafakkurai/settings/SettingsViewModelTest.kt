package com.example.tafakkurai.settings

import com.example.tafakkurai.settings.domain.*
import com.example.tafakkurai.settings.presentation.SettingsViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import kotlin.test.*
import uz.tafakkur.core.feedback.SnackbarController
import uz.tafakkur.core.feedback.SnackbarMessage
import uz.tafakkur.core.feedback.SnackbarType

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @BeforeTest
    fun setUp() { Dispatchers.setMain(StandardTestDispatcher()) }

    @AfterTest
    fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun repeatedTapsRunOneTeardownAndNavigateOnlyAfterCompletion() = runTest {
        val finished = CompletableDeferred<Unit>()
        var calls = 0
        var navigations = 0
        val vm = viewModel { calls++; finished.await() }
        vm.signOut { navigations++ }
        vm.signOut { navigations++ }
        runCurrent()
        assertTrue(vm.state.signingOut)
        assertEquals(1, calls)
        assertEquals(0, navigations)
        finished.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, navigations)
        assertFalse(vm.state.signOutFailed)
    }

    @Test
    fun keptUnsyncedWorkIsAnnouncedAndStillSignsOut() = runTest {
        val shown = mutableListOf<Pair<SnackbarType, String?>>()
        val notices = object : SnackbarController {
            override val current = MutableStateFlow<SnackbarMessage?>(null)
            override fun show(type: SnackbarType, textKey: String?, text: String?, durationMs: Long) {
                shown += type to textKey
            }
            override fun dismiss(id: Long) = Unit
        }
        var navigations = 0
        val vm = viewModel(signOutResult = SignOutResult.KEPT_UNSYNCED, notices = notices) {}
        vm.signOut { navigations++ }
        advanceUntilIdle()
        assertEquals(1, navigations)
        assertEquals(listOf<Pair<SnackbarType, String?>>(SnackbarType.WARNING to "settings.signout.unsynced_kept"), shown)

        val cleared = viewModel(notices = notices) {}
        cleared.signOut { navigations++ }
        advanceUntilIdle()
        assertEquals(2, navigations)
        assertEquals(1, shown.size, "a confirmed wipe must not warn")
    }

    @Test
    fun failedTeardownStaysOnScreenAndCanBeRetried() = runTest {
        var calls = 0
        var navigations = 0
        val vm = viewModel { if (++calls == 1) error("wipe failed") }
        vm.signOut { navigations++ }
        advanceUntilIdle()
        assertTrue(vm.state.signOutFailed)
        assertFalse(vm.state.signingOut)
        assertEquals(0, navigations)
        vm.dismissSignOutError()
        assertFalse(vm.state.signOutFailed)
        vm.signOut { navigations++ }
        advanceUntilIdle()
        assertEquals(2, calls)
        assertEquals(1, navigations)
        assertFalse(vm.state.signOutFailed)
    }

    @Test fun pendingDeletionBlocksSignOutSyncAndCloudPreferenceWrites() = runTest {
        var signOuts = 0
        var syncs = 0
        var privacyWrites = 0
        val deletion = object : SettingsDeletionGateway {
            override val state = MutableStateFlow(AccountDeletionState(pendingRequest = true))
            override suspend fun requestDeletion() = Unit
            override suspend fun refreshReceipt() = Unit
            override suspend fun acknowledgeAndWipe() = Unit
        }
        val vm = viewModel(deletion, onSync = { syncs++ }, onPrivacy = { privacyWrites++ }) { signOuts++ }
        vm.signOut { error("Must stay in recovery") }
        vm.syncNow()
        vm.setCloudConversationEnabled(true)
        advanceUntilIdle()
        assertEquals(0, signOuts)
        assertEquals(0, syncs)
        assertEquals(0, privacyWrites)
    }

    @Test fun failedLocalDeletionAcknowledgementDoesNotNavigateAway() = runTest {
        var navigations = 0
        val deletion = object : SettingsDeletionGateway {
            override val state = MutableStateFlow(AccountDeletionState(pendingRequest = true,
                receipt = AccountDeletionReceipt(AccountDeletionStatus.DELETED, "request", "2026-10-13T07:00:00Z", false)))
            override suspend fun requestDeletion() = Unit
            override suspend fun refreshReceipt() = Unit
            override suspend fun acknowledgeAndWipe() { state.value = state.value.copy(failed = true) }
        }
        val vm = viewModel(deletion) {}
        vm.acknowledgeDeletion { navigations++ }
        advanceUntilIdle()
        assertEquals(0, navigations)
        assertTrue(vm.deletionState.value.pendingRequest)
    }

    private fun viewModel(
        deletion: SettingsDeletionGateway? = null,
        onSync: () -> Unit = {},
        onPrivacy: (Boolean) -> Unit = {},
        signOutResult: SignOutResult = SignOutResult.CLEARED,
        notices: SnackbarController? = null,
        signOut: suspend () -> Unit,
    ): SettingsViewModel {
        val repository = object : SettingsRepository {
            override fun read() = SettingsPreferences()
            override fun setCloudConversationEnabled(enabled: Boolean) = onPrivacy(enabled)
        }
        val sync = object : SettingsSyncGateway {
            override val status = MutableStateFlow<SettingsSyncStatus>(SettingsSyncStatus.Idle(0))
            override fun syncNow() = onSync()
        }
        val account = object : SettingsAccountGateway {
            override suspend fun signOut(): SignOutResult {
                signOut.invoke()
                return signOutResult
            }
        }
        return SettingsViewModel(
            GetSettingsUseCase(repository), SetCloudConversationUseCase(repository),
            ObserveSettingsSyncUseCase(sync), SyncSettingsNowUseCase(sync),
            SignOutSettingsUseCase(account), deletion, notices,
        )
    }
}
