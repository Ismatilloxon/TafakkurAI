package com.example.tafakkurai.ai

import com.example.tafakkurai.ai.domain.OnDeviceGenerationRequest
import com.example.tafakkurai.ai.domain.OnDeviceModelException
import com.example.tafakkurai.ai.domain.OnDeviceModelStatus
import com.example.tafakkurai.ai.domain.OnDeviceResponseFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AndroidOnDeviceLanguageModelTest {
    @Test
    fun unavailableDeviceOrRuntimeDoesNotReadWeights() = runTest {
        for (capabilities in listOf(
            supportedDevice.copy(sdkVersion = 28),
            supportedDevice.copy(abis = listOf("x86_64")),
        )) {
            var prepared = false
            val model = AndroidOnDeviceLanguageModel(
                AndroidModelSource { prepared = true; verifiedModel },
                AndroidAiDevice { capabilities },
                FakeEngines(),
            )
            assertEquals(OnDeviceModelStatus.DEVICE_UNSUPPORTED, model.availability("uz"))
            assertEquals(false, prepared)
        }
        val engines = FakeEngines(available = false)
        assertEquals(OnDeviceModelStatus.DEVICE_UNSUPPORTED, provider(engines = engines).availability("uz"))
        assertTrue(engines.opened.isEmpty())
    }

    @Test
    fun missingLanguageAndMemoryStatusesAreDistinct() = runTest {
        assertEquals(OnDeviceModelStatus.MODEL_MISSING, provider(model = null).availability("uz"))
        assertEquals(OnDeviceModelStatus.LANGUAGE_UNSUPPORTED, provider().availability("ja"))
        assertEquals(OnDeviceModelStatus.READY, provider().availability("UZ_Cyrl"))
        assertEquals(OnDeviceModelStatus.DEVICE_UNSUPPORTED,
            provider(device = supportedDevice.copy(totalMemoryBytes = 7_999_999_999)).availability("uz"))
        assertEquals(OnDeviceModelStatus.MODEL_NOT_READY,
            provider(device = supportedDevice.copy(availableMemoryBytes = 1_073_741_824)).availability("uz"))
        assertEquals(OnDeviceModelStatus.MODEL_NOT_READY,
            provider(device = supportedDevice.copy(lowMemory = true)).availability("uz"))
    }

    @Test
    fun gpuInitializationFailureFallsBackBeforeDeliveryAndClosesEngine() = runTest {
        val engine = FakeEngine { flowOf("Sa", "lom") }
        val engines = FakeEngines(engine = engine, gpuFailure = IllegalStateException("GPU driver unavailable"))
        assertEquals(listOf("Sa", "Salom"), provider(engines = engines).generate(request).toList())
        assertEquals(listOf(AndroidAiBackend.GPU, AndroidAiBackend.CPU), engines.opened)
        assertTrue(engine.closed)
    }

    @Test
    fun nativeGenerationFailureDoesNotReplayOnCpuAndPrivateErrorIsRedacted() = runTest {
        val delivered = mutableListOf<String>()
        val firstDelivered = CompletableDeferred<Unit>()
        val engine = FakeEngine {
            flow {
                emit("First")
                // flowOn can cancel undelivered buffered snapshots on failure. Establish that
                // this test's first snapshot reached the collector before simulating the error.
                firstDelivered.await()
                error("private prompt content")
            }
        }
        val engines = FakeEngines(engine = engine)
        val failure = assertFailsWith<OnDeviceModelException> {
            provider(engines = engines).generate(request).collect { snapshot ->
                delivered += snapshot
                firstDelivered.complete(Unit)
            }
        }
        assertEquals(listOf("First"), delivered)
        assertEquals(listOf(AndroidAiBackend.GPU), engines.opened)
        assertEquals(OnDeviceModelStatus.FAILED, failure.reason)
        assertNull(failure.cause)
        assertEquals("FAILED", failure.message)
        assertTrue(engine.closed)
    }

    @Test
    fun structuredRequestKeepsItsResponseFormatThroughRuntimeSeam() = runTest {
        val structured = request.copy(responseFormat = OnDeviceResponseFormat.ACTION_JSON)
        val engine = FakeEngine { actual ->
            assertEquals(structured, actual)
            flowOf("{\"schemaVersion\":1,\"intent\":\"none\"}")
        }
        val result = provider(engines = FakeEngines(engine = engine)).generate(structured).toList()
        assertEquals(listOf("{\"schemaVersion\":1,\"intent\":\"none\"}"), result)
        assertTrue(engine.closed)
    }

    @Test
    fun cancellingCollectionClosesNativeEngine() = runTest {
        val engine = FakeEngine { flow { emit("First"); awaitCancellation() } }
        val result = provider(engines = FakeEngines(engine = engine)).generate(request).take(1).toList()
        assertEquals(listOf("First"), result)
        assertTrue(engine.closed)
    }

    @Test
    fun cancelledGpuInitializationNeverFallsBack() = runTest {
        val engines = FakeEngines(gpuFailure = CancellationException("cancel"))
        assertFailsWith<CancellationException> { provider(engines = engines).generate(request).toList() }
        assertEquals(listOf(AndroidAiBackend.GPU), engines.opened)
    }

    @Test
    fun invalidInputAndOutputAreRejectedWithoutInventingResponse() = runTest {
        val engines = FakeEngines()
        assertFailsWith<OnDeviceModelException> {
            provider(engines = engines).generate(request.copy(userPrompt = "")).toList()
        }
        assertTrue(engines.opened.isEmpty())
        for (output in listOf(" ", "x".repeat(OnDeviceGenerationRequest.MAX_OUTPUT_CHARACTERS + 1))) {
            val engine = FakeEngine { flowOf(output) }
            val failure = assertFailsWith<OnDeviceModelException> {
                provider(engines = FakeEngines(engine = engine)).generate(request).toList()
            }
            assertEquals(OnDeviceModelStatus.FAILED, failure.reason)
            assertTrue(engine.closed)
        }
    }

    private fun provider(
        model: VerifiedModel? = verifiedModel,
        device: AndroidAiCapabilities = supportedDevice,
        engines: FakeEngines = FakeEngines(),
    ) = AndroidOnDeviceLanguageModel(
        AndroidModelSource { check -> check(); model },
        AndroidAiDevice { device },
        engines,
    )

    private class FakeEngines(
        private val available: Boolean = true,
        private val engine: FakeEngine = FakeEngine { flowOf("Response") },
        private val gpuFailure: Throwable? = null,
    ) : AndroidAiEngineFactory {
        val opened = mutableListOf<AndroidAiBackend>()
        override fun isAvailable() = available
        override fun open(model: VerifiedModel, backend: AndroidAiBackend): AndroidAiEngine {
            opened += backend
            if (backend == AndroidAiBackend.GPU && gpuFailure != null) throw gpuFailure
            return engine
        }
    }

    private class FakeEngine(private val response: (OnDeviceGenerationRequest) -> Flow<String>) : AndroidAiEngine {
        var closed = false
        override fun generate(request: OnDeviceGenerationRequest) = response(request)
        override fun close() { closed = true }
    }

    private companion object {
        val supportedDevice = AndroidAiCapabilities(
            sdkVersion = 29,
            abis = listOf("arm64-v8a"),
            totalMemoryBytes = 8_000_000_000,
            availableMemoryBytes = 3_000_000_000,
            lowMemory = false,
        )
        val verifiedModel = VerifiedModel("/private/model.litertlm", "a".repeat(64), listOf("uz", "en", "ru"), 8_000_000_000)
        val request = OnDeviceGenerationRequest("Instruction", "Savol", "uz")
    }
}
