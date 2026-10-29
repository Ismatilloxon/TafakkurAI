package com.example.tafakkurai.ai

import com.example.tafakkurai.ai.domain.OnDeviceGenerationRequest
import com.example.tafakkurai.ai.domain.OnDeviceModelException
import com.example.tafakkurai.ai.domain.OnDeviceModelStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class IosOnDeviceLanguageModelTest {
    private val request = OnDeviceGenerationRequest("Use only source", "Explain", "en")

    @Test
    fun cancellationStopsTheNativeTaskAndPreservesCumulativeSnapshots() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val bridge = FakeBridge()
            IosAiCapabilities.install(bridge, NoCipher)
            val snapshots = mutableListOf<String>()
            val job = launch { IosOnDeviceLanguageModel().generate(request).collect { snapshots += it } }
            runCurrent()
            bridge.observer!!.onSnapshot("Local")
            runCurrent()
            bridge.observer!!.onSnapshot("Local source")
            runCurrent()
            job.cancelAndJoin()
            assertEquals(listOf("Local", "Local source"), snapshots)
            assertTrue(bridge.cancelled)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun unsupportedLocaleNeverStartsTheNativeModel() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val bridge = FakeBridge(OnDeviceModelStatus.LANGUAGE_UNSUPPORTED)
            IosAiCapabilities.install(bridge, NoCipher)
            var reason: OnDeviceModelStatus? = null
            val job = launch {
                try {
                    IosOnDeviceLanguageModel().generate(request.copy(languageTag = "uz-Latn")).collect {}
                } catch (error: OnDeviceModelException) {
                    reason = error.reason
                }
            }
            runCurrent()
            job.join()
            assertEquals(OnDeviceModelStatus.LANGUAGE_UNSUPPORTED, reason)
            assertFalse(bridge.started)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun concurrentRequestsAreSerializedUntilTheFirstTaskFinishes() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val bridge = FakeBridge()
            IosAiCapabilities.install(bridge, NoCipher)
            val model = IosOnDeviceLanguageModel()
            val first = launch { model.generate(request).collect {} }
            val second = launch { model.generate(request).collect {} }
            runCurrent()
            assertEquals(1, bridge.startCount)
            bridge.observer!!.onComplete()
            runCurrent()
            assertEquals(2, bridge.startCount)
            first.join()
            second.cancelAndJoin()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private class FakeBridge(private val status: OnDeviceModelStatus = OnDeviceModelStatus.READY) : IosLanguageModelBridge {
        var observer: IosLanguageModelObserver? = null
        var started = false
        var cancelled = false
        var startCount = 0
        override fun availability(languageTag: String) = status
        override fun start(request: OnDeviceGenerationRequest, observer: IosLanguageModelObserver): IosGenerationCancellation {
            this.observer = observer
            started = true
            startCount++
            return object : IosGenerationCancellation {
                override fun cancel() { cancelled = true }
            }
        }
    }

    private object NoCipher : IosLocalAiCipherBridge {
        override fun seal(plaintext: String): String? = null
        override fun open(ciphertext: String): String? = null
    }
}
