package com.example.tafakkurai.ai

import com.example.tafakkurai.ai.domain.*
import com.example.tafakkurai.ai.presentation.LocalAiSettingsViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class LocalAiSettingsViewModelTest {
    @BeforeTest fun before() { Dispatchers.setMain(StandardTestDispatcher()) }
    @AfterTest fun after() { Dispatchers.resetMain() }

    @Test fun lateSnapshotCannotRestorePrivateResultsAfterOptOutOrReset() = runTest {
        for (optOut in listOf(true, false)) {
            val release = CompletableDeferred<Unit>()
            val chat = Chat()
            val learning = Learning(release)
            val vm = LocalAiSettingsViewModel(chat, learning, UnavailableOnDeviceLanguageModel())
            runCurrent()
            vm.refresh("en")
            runCurrent()
            if (optOut) vm.setPersonalization(false) else vm.clearMemory()
            runCurrent()
            release.complete(Unit)
            runCurrent()
            assertNull(vm.state.value.learning)
            assertEquals(1, learning.resets)
            vm.closeSession()
        }
    }

    @Test fun closedSessionClearsPrivateUiAndCannotReload() = runTest {
        val release = CompletableDeferred<Unit>().apply { complete(Unit) }
        val vm = LocalAiSettingsViewModel(Chat(), Learning(release), UnavailableOnDeviceLanguageModel())
        runCurrent()
        vm.refresh("en")
        runCurrent()
        assertNotNull(vm.state.value.learning)
        vm.closeSession()
        vm.refresh("en")
        runCurrent()
        assertNull(vm.state.value.learning)
        assertFalse(vm.state.value.preferences.enabled)
    }

    @Test fun refreshDuringTrainingPreservesResultAndClearsTrainingState() = runTest {
        val learning = ControlledLearning()
        val vm = LocalAiSettingsViewModel(Chat(), learning, UnavailableOnDeviceLanguageModel())
        runCurrent()
        vm.train()
        runCurrent()
        assertTrue(vm.state.value.training)
        val snapshotCalls = learning.snapshotCalls

        vm.refresh("ru")
        runCurrent()
        assertTrue(vm.state.value.training)
        assertEquals(snapshotCalls, learning.snapshotCalls)

        learning.trainingRelease.complete(Unit)
        runCurrent()
        assertFalse(vm.state.value.training)
        assertEquals(60, vm.state.value.learning?.sampleCount)
        assertEquals(1, learning.trainingCalls)
        vm.closeSession()
    }

    @Test fun chatHistoryChangeDuringTrainingDoesNotDiscardItsResult() = runTest {
        val chat = Chat()
        val learning = ControlledLearning()
        val vm = LocalAiSettingsViewModel(chat, learning, UnavailableOnDeviceLanguageModel())
        runCurrent()
        vm.train()
        runCurrent()
        chat.clear()
        runCurrent()
        learning.trainingRelease.complete(Unit)
        runCurrent()
        assertFalse(vm.state.value.training)
        assertEquals(60, vm.state.value.learning?.sampleCount)
        vm.closeSession()
    }

    @Test fun optingInLoadsSnapshotWithCurrentLanguageWithoutTraining() = runTest {
        for (enableAi in listOf(true, false)) {
            val chat = Chat(if (enableAi) LocalAiPreferences(enabled = false, personalization = true)
                else LocalAiPreferences(enabled = true, personalization = false))
            val learning = ControlledLearning()
            val model = RecordingModel()
            val vm = LocalAiSettingsViewModel(chat, learning, model)
            runCurrent()
            vm.refresh("uz-Cyrl")
            runCurrent()
            assertNull(vm.state.value.learning)

            if (enableAi) vm.setEnabled(true) else vm.setPersonalization(true)
            runCurrent()

            assertEquals(40, vm.state.value.learning?.sampleCount)
            assertEquals("uz-Cyrl", model.languages.last())
            assertEquals(1, learning.snapshotCalls)
            assertEquals(0, learning.trainingCalls)
            assertFalse(vm.state.value.training)
            vm.closeSession()
        }
    }

    @Test fun cancelledTrainingCannotRestoreResultsAfterPrivacyChangeOrReset() = runTest {
        for (action in listOf("cancel", "disable", "optOut", "reset")) {
            val learning = ControlledLearning()
            val vm = LocalAiSettingsViewModel(Chat(), learning, UnavailableOnDeviceLanguageModel())
            runCurrent()
            vm.train()
            runCurrent()
            when (action) {
                "cancel" -> vm.cancelTraining()
                "disable" -> vm.setEnabled(false)
                "optOut" -> vm.setPersonalization(false)
                "reset" -> vm.clearMemory()
            }
            runCurrent()
            learning.trainingRelease.complete(Unit)
            runCurrent()
            assertFalse(vm.state.value.training, action)
            assertNull(vm.state.value.learning, action)
            assertEquals(if (action == "optOut" || action == "reset") 1 else 0, learning.resets, action)
            vm.closeSession()
        }
    }

    private class ControlledLearning : LocalLearningRepository {
        val trainingRelease = CompletableDeferred<Unit>()
        var snapshotCalls = 0
        var trainingCalls = 0
        var resets = 0
        override suspend fun snapshot(autoTrain: Boolean): LocalLearningSnapshot {
            assertFalse(autoTrain)
            snapshotCalls++
            return LocalLearningSnapshot(LocalTrainingStatus.NOT_TRAINED, sampleCount = 40)
        }
        override suspend fun retrain(): LocalLearningSnapshot = withContext(NonCancellable) {
            trainingCalls++
            trainingRelease.await()
            LocalLearningSnapshot(LocalTrainingStatus.READY, sampleCount = 60)
        }
        override suspend fun reset() { resets++ }
    }

    private class RecordingModel : OnDeviceLanguageModel {
        val languages = mutableListOf<String>()
        override suspend fun availability(languageTag: String): OnDeviceModelStatus {
            languages += languageTag
            return OnDeviceModelStatus.LANGUAGE_UNSUPPORTED
        }
        override fun generate(request: OnDeviceGenerationRequest) = kotlinx.coroutines.flow.emptyFlow<String>()
    }

    private class Learning(val release: CompletableDeferred<Unit>) : LocalLearningRepository {
        var resets = 0
        override suspend fun snapshot(autoTrain: Boolean): LocalLearningSnapshot = withContext(NonCancellable) {
            release.await()
            LocalLearningSnapshot(LocalTrainingStatus.READY, sampleCount = 40)
        }
        override suspend fun retrain() = snapshot(false)
        override suspend fun reset() { resets++ }
    }
    private class Chat(var prefs: LocalAiPreferences = LocalAiPreferences(personalization = true)) : LocalChatRepository {
        override val changes = MutableStateFlow(0L)
        override fun history() = emptyList<LocalChatMessage>()
        override fun append(role: String, text: String): LocalChatMessage = error("unused")
        override fun clear() { changes.value++ }
        override fun preferences() = prefs
        override fun setEnabled(enabled: Boolean) { prefs = prefs.copy(enabled = enabled); changes.value++ }
        override fun setPersonalization(enabled: Boolean) { prefs = prefs.copy(personalization = enabled); changes.value++ }
        override fun storageBytes() = 0L
    }
}
