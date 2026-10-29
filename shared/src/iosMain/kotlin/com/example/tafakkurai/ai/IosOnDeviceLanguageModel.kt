package com.example.tafakkurai.ai

import com.example.tafakkurai.ai.domain.LocalAiCipher
import com.example.tafakkurai.ai.domain.LocalAiCipherException
import com.example.tafakkurai.ai.domain.OnDeviceGenerationRequest
import com.example.tafakkurai.ai.domain.OnDeviceLanguageModel
import com.example.tafakkurai.ai.domain.OnDeviceModelException
import com.example.tafakkurai.ai.domain.OnDeviceModelStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Swift owns FoundationModels (a Swift-only framework) and never receives a database handle. */
interface IosLanguageModelBridge {
    fun availability(languageTag: String): OnDeviceModelStatus
    fun start(request: OnDeviceGenerationRequest, observer: IosLanguageModelObserver): IosGenerationCancellation
}

interface IosGenerationCancellation {
    fun cancel()
}

interface IosLanguageModelObserver {
    fun onSnapshot(value: String)
    fun onComplete()
    fun onFailure(reason: OnDeviceModelStatus)
}

/** CryptoKit reports failure as null so no Swift error can cross the Kotlin boundary uncaught. */
interface IosLocalAiCipherBridge {
    fun seal(plaintext: String): String?
    fun open(ciphertext: String): String?
}

/** Install once in the native host's App.init before the Compose controller is created. */
object IosAiCapabilities {
    internal var model: IosLanguageModelBridge? = null
        private set
    internal var cipher: IosLocalAiCipherBridge? = null
        private set

    fun install(model: IosLanguageModelBridge, cipher: IosLocalAiCipherBridge) {
        this.model = model
        this.cipher = cipher
    }
}

class IosOnDeviceLanguageModel : OnDeviceLanguageModel {
    private val lock = Mutex()

    override suspend fun availability(languageTag: String): OnDeviceModelStatus = withContext(Dispatchers.Main) {
        IosAiCapabilities.model?.availability(languageTag) ?: OnDeviceModelStatus.DEVICE_UNSUPPORTED
    }

    override fun generate(request: OnDeviceGenerationRequest): Flow<String> = flow {
        request.validate()
        lock.withLock {
            val bridge = IosAiCapabilities.model ?: throw OnDeviceModelException(OnDeviceModelStatus.DEVICE_UNSUPPORTED)
            val status = bridge.availability(request.languageTag)
            if (status != OnDeviceModelStatus.READY) throw OnDeviceModelException(status)
            emitAll(callbackFlow {
                val cancellation = bridge.start(request, object : IosLanguageModelObserver {
                    override fun onSnapshot(value: String) {
                        if (value.length > OnDeviceGenerationRequest.MAX_OUTPUT_CHARACTERS) {
                            close(OnDeviceModelException(OnDeviceModelStatus.FAILED))
                        } else {
                            trySend(value)
                        }
                    }

                    override fun onComplete() { close() }
                    override fun onFailure(reason: OnDeviceModelStatus) { close(OnDeviceModelException(reason)) }
                })
                awaitClose { cancellation.cancel() }
            }.buffer(kotlinx.coroutines.channels.Channel.CONFLATED))
        }
    }.flowOn(Dispatchers.Main)
}

class IosLocalAiCipher : LocalAiCipher {
    override fun seal(plaintext: String): String =
        IosAiCapabilities.cipher?.seal(plaintext) ?: throw LocalAiCipherException()

    override fun open(ciphertext: String): String =
        IosAiCapabilities.cipher?.open(ciphertext) ?: throw LocalAiCipherException()
}
