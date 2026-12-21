package com.example.tafakkurai.ai

import android.content.Context
import com.example.tafakkurai.ai.domain.OnDeviceGenerationRequest
import com.example.tafakkurai.ai.domain.OnDeviceLanguageModel
import com.example.tafakkurai.ai.domain.OnDeviceModelException
import com.example.tafakkurai.ai.domain.OnDeviceModelStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Platform composition root; the adapter depends on replaceable file, device and engine ports. */
class AndroidOnDeviceLanguageModel internal constructor(
    private val modelSource: AndroidModelSource,
    private val device: AndroidAiDevice,
    private val engines: AndroidAiEngineFactory,
    memoryPressure: AndroidMemoryPressure? = null,
) : OnDeviceLanguageModel {
    constructor(context: Context) : this(
        AndroidModelFiles(context.applicationContext),
        AndroidSystemAiDevice(context.applicationContext),
        LiteRtAiEngineFactory(),
        AndroidSystemMemoryPressure(context.applicationContext),
    )

    private val generationLock = Mutex()

    /**
     * The engine that holds the loaded weights, kept between turns.
     *
     * Opening one reads the model from storage and initializes the native runtime, and every
     * message runs the intent classifier before the chat responder — so a per-call engine paid
     * that cost twice per question, which was most of the wait. Each turn still gets a fresh
     * conversation, so nothing of the previous turn is carried into the next one.
     */
    private var engine: CachedEngine? = null
    private val maintenance = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private class CachedEngine(val key: String, val engine: AndroidAiEngine)

    init {
        memoryPressure?.observe {
            // A loaded model is the app's largest allocation; give it back before the system asks
            // twice. The close waits for any generation in flight rather than cutting it off.
            maintenance.launch { generationLock.withLock { closeEngine() } }
        }
    }

    private fun closeEngine() {
        val open = engine ?: return
        engine = null
        runCatching { open.engine.close() }
    }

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
                val engine = cachedEngine(model)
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
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: OnDeviceModelException) {
                // A failed generation leaves native state this host cannot inspect; the next turn
                // loads the model again rather than reusing an engine that just failed.
                closeEngine()
                throw error
            } catch (_: LinkageError) {
                closeEngine()
                throw OnDeviceModelException(OnDeviceModelStatus.DEVICE_UNSUPPORTED)
            } catch (_: Exception) {
                closeEngine()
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

    /** Reuses the open engine when it holds this model, loading it only when it does not. */
    private suspend fun cachedEngine(model: VerifiedModel): AndroidAiEngine {
        engine?.let { open ->
            if (open.key == model.path) return open.engine
            closeEngine()
        }
        val opened = openEngine(model)
        engine = CachedEngine(model.path, opened)
        return opened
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
