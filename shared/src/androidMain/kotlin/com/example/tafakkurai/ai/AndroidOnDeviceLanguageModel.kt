package com.example.tafakkurai.ai

import android.content.Context
import com.example.tafakkurai.ai.domain.OnDeviceGenerationRequest
import com.example.tafakkurai.ai.domain.OnDeviceLanguageModel
import com.example.tafakkurai.ai.domain.OnDeviceModelException
import com.example.tafakkurai.ai.domain.OnDeviceModelStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Platform composition root; the adapter depends on replaceable file, device and engine ports. */
class AndroidOnDeviceLanguageModel internal constructor(
    private val modelSource: AndroidModelSource,
    private val device: AndroidAiDevice,
    private val engines: AndroidAiEngineFactory,
) : OnDeviceLanguageModel {
    constructor(context: Context) : this(
        AndroidModelFiles(context.applicationContext),
        AndroidSystemAiDevice(context.applicationContext),
        LiteRtAiEngineFactory(),
    )

    private val generationLock = Mutex()

    override suspend fun availability(languageTag: String): OnDeviceModelStatus = withContext(Dispatchers.IO) {
        try {
            prepare(languageTag)
            OnDeviceModelStatus.READY
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: OnDeviceModelException) {
            error.reason
        } catch (_: LinkageError) {
            OnDeviceModelStatus.DEVICE_UNSUPPORTED
        } catch (_: Exception) {
            OnDeviceModelStatus.MODEL_INVALID
        }
    }

    override fun generate(request: OnDeviceGenerationRequest): Flow<String> = flow {
        request.validate()
        generationLock.withLock {
            try {
                val model = prepare(request.languageTag)
                // Fallback is allowed only during initialization, before any response is delivered.
                openEngine(model).use { engine ->
                    currentCoroutineContext().ensureActive()
                    val response = StringBuilder()
                    engine.generate(request).collect { text ->
                        currentCoroutineContext().ensureActive()
                        if (text.isNotEmpty()) {
                            response.append(text)
                            if (response.length > OnDeviceGenerationRequest.MAX_OUTPUT_CHARACTERS) {
                                throw OnDeviceModelException(OnDeviceModelStatus.FAILED)
                            }
                            emit(response.toString())
                        }
                    }
                    if (response.isBlank()) throw OnDeviceModelException(OnDeviceModelStatus.FAILED)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: OnDeviceModelException) {
                throw error
            } catch (_: LinkageError) {
                throw OnDeviceModelException(OnDeviceModelStatus.DEVICE_UNSUPPORTED)
            } catch (_: Exception) {
                // Never propagate native exceptions containing prompts or private context.
                throw OnDeviceModelException(OnDeviceModelStatus.FAILED)
            }
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun prepare(languageTag: String): VerifiedModel {
        val capabilities = device.read()
        if (capabilities.sdkVersion < MIN_ANDROID_API || "arm64-v8a" !in capabilities.abis || !engines.isAvailable()) {
            throw OnDeviceModelException(OnDeviceModelStatus.DEVICE_UNSUPPORTED)
        }
        val coroutineContext = currentCoroutineContext()
        val model = modelSource.prepare { coroutineContext.ensureActive() }
            ?: throw OnDeviceModelException(OnDeviceModelStatus.MODEL_MISSING)
        if (!model.supportsLanguage(languageTag)) throw OnDeviceModelException(OnDeviceModelStatus.LANGUAGE_UNSUPPORTED)
        // Copy/hash can be lengthy; read current headroom again immediately before inference.
        val memory = device.read()
        if (memory.totalMemoryBytes < model.minimumDeviceMemoryBytes) {
            throw OnDeviceModelException(OnDeviceModelStatus.DEVICE_UNSUPPORTED)
        }
        if (memory.lowMemory || memory.availableMemoryBytes < MIN_AVAILABLE_MEMORY_BYTES) {
            throw OnDeviceModelException(OnDeviceModelStatus.MODEL_NOT_READY)
        }
        return model
    }

    private suspend fun openEngine(model: VerifiedModel): AndroidAiEngine {
        currentCoroutineContext().ensureActive()
        try {
            return engines.open(model, AndroidAiBackend.GPU)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: LinkageError) {
            // A device can expose the CPU runtime while lacking a usable GPU driver.
        } catch (_: Exception) {
            // A failed GPU initialization has no conversation and no side effects to replay.
        }
        currentCoroutineContext().ensureActive()
        return engines.open(model, AndroidAiBackend.CPU)
    }

    internal companion object {
        const val MIN_ANDROID_API = 29
        const val MIN_AVAILABLE_MEMORY_BYTES = 2_147_483_648L
    }
}
