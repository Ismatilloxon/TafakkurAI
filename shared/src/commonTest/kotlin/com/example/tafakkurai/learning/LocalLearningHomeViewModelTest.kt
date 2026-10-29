package com.example.tafakkurai.learning

import com.example.tafakkurai.ai.domain.*
import com.example.tafakkurai.learning.presentation.LocalLearningHomeViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class LocalLearningHomeViewModelTest {
    @BeforeTest fun setup() { Dispatchers.setMain(StandardTestDispatcher()) }
    @AfterTest fun teardown() { Dispatchers.resetMain() }

    @Test
    fun defaultConsentDoesNotReadPersonalizedHistory() = runTest {
        val learning = FakeLearning()
        val vm = LocalLearningHomeViewModel(learning, FakeChat(), today = { "2026-09-08" }, dispatcher = StandardTestDispatcher(testScheduler))
        advanceUntilIdle()
        vm.refresh()
        advanceUntilIdle()
        assertEquals(0, learning.reads)
        assertFalse(vm.state.value.loading)
        assertNull(vm.state.value.learning)
    }

    @Test
    fun enabledPersonalizationReadsRealSnapshotAndNeverStartsTraining() = runTest {
        val learning = FakeLearning()
        val vm = LocalLearningHomeViewModel(learning, FakeChat(LocalAiPreferences(personalization = true)),
            today = { "2026-09-08" }, dispatcher = StandardTestDispatcher(testScheduler))
        advanceUntilIdle()
        assertEquals(1, learning.reads)
        assertFalse(learning.autoTrain)
        assertEquals(learning.value, vm.state.value.learning)
        vm.refresh()
        advanceUntilIdle()
        assertEquals(2, learning.reads)
    }

    @Test
    fun disablingConsentCancelsAnInFlightReadAndClearsExistingEvidence() = runTest {
        val learning = FakeLearning()
        learning.pending = CompletableDeferred()
        val chat = FakeChat(LocalAiPreferences(personalization = true))
        val vm = LocalLearningHomeViewModel(learning, chat, today = { "2026-09-08" }, dispatcher = StandardTestDispatcher(testScheduler))
        runCurrent()
        assertTrue(vm.state.value.loading)
        chat.setPersonalization(false)
        runCurrent()
        learning.pending!!.complete(learning.value)
        advanceUntilIdle()
        assertNull(vm.state.value.learning)
        assertFalse(vm.state.value.loading)
        assertFalse(vm.state.value.preferences.personalization)
    }

    @Test
    fun databaseFailureUsesLocalizedErrorAndCanBeRetried() = runTest {
        val learning = FakeLearning().also { it.fail = true }
        val vm = LocalLearningHomeViewModel(learning, FakeChat(LocalAiPreferences(personalization = true)),
            today = { "2026-09-08" }, dispatcher = StandardTestDispatcher(testScheduler))
        advanceUntilIdle()
        assertEquals("ai.storage.error", vm.state.value.errorKey)
        assertNull(vm.state.value.learning)
        learning.fail = false
        vm.refresh()
        advanceUntilIdle()
        assertNull(vm.state.value.errorKey)
        assertEquals(learning.value, vm.state.value.learning)
    }

    private class FakeLearning : LocalLearningRepository {
        var reads = 0
        var autoTrain = false
        var fail = false
        var pending: CompletableDeferred<LocalLearningSnapshot>? = null
        val value = LocalLearningSnapshot(LocalTrainingStatus.INSUFFICIENT_DATA, sampleCount = 3)
        override suspend fun snapshot(autoTrain: Boolean): LocalLearningSnapshot {
            reads++
            this.autoTrain = autoTrain
            if (fail) error("private database failure")
            return pending?.await() ?: value
        }
        override suspend fun retrain(): LocalLearningSnapshot = error("Visiting the learning hub must not train")
        override suspend fun reset() = Unit
    }

    private class FakeChat(private var value: LocalAiPreferences = LocalAiPreferences()) : LocalChatRepository {
        override val changes = MutableStateFlow(0L)
        override fun preferences() = value
        override fun setPersonalization(enabled: Boolean) {
            value = value.copy(personalization = enabled)
            changes.value++
        }
        override fun setEnabled(enabled: Boolean) { value = value.copy(enabled = enabled); changes.value++ }
        override fun history(): List<LocalChatMessage> = emptyList()
        override fun append(role: String, text: String): LocalChatMessage = error("Unexpected chat write")
        override fun clear() = Unit
        override fun storageBytes() = 0L
    }
}
