package com.example.tafakkurai.ai

import com.example.tafakkurai.ai.domain.OnDeviceActionSchema
import com.example.tafakkurai.ai.domain.OnDeviceGenerationRequest
import com.example.tafakkurai.ai.domain.OnDeviceModelException
import com.example.tafakkurai.ai.domain.OnDeviceModelStatus
import com.example.tafakkurai.ai.domain.OnDeviceResponseFormat
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.LogSeverity
import com.google.ai.edge.litertlm.ResponseFormat
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Pinned LiteRT-LM 0.17.0 adapter; weights can change without changing callers or domain code. */
internal class LiteRtAiEngineFactory : AndroidAiEngineFactory {
    override fun isAvailable(): Boolean = try {
        // This calls the JNI runtime, so missing libraries are detected before advertising READY.
        Engine.setNativeMinLogSeverity(LogSeverity.INFINITY)
        true
    } catch (_: LinkageError) {
        false
    } catch (_: Exception) {
        false
    }

    override fun open(model: VerifiedModel, backend: AndroidAiBackend): AndroidAiEngine {
        val engine = Engine(
            EngineConfig(
                modelPath = model.path,
                backend = if (backend == AndroidAiBackend.GPU) Backend.GPU() else Backend.CPU(threadCount = 4),
                maxNumTokens = 4096,
                // No private KV/prompt cache is persisted. Vision/audio executors stay disabled.
                cacheDir = ":nocache",
            ),
        )
        try {
            engine.initialize()
            return LiteRtAiEngine(engine)
        } catch (error: Throwable) {
            if (engine.isInitialized()) runCatching { engine.close() }
            throw error
        }
    }
}

private class LiteRtAiEngine(private val engine: Engine) : AndroidAiEngine {
    override fun generate(request: OnDeviceGenerationRequest): Flow<String> = flow {
        val structured = request.responseFormat == OnDeviceResponseFormat.ACTION_JSON
        // If LLGuidance initialization/decoding fails, this request fails. Never retry as prose.
        val responseFormat = if (structured) ResponseFormat.json(request.responseSchemaJson ?: OnDeviceActionSchema.json) else null
        engine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(request.systemPrompt),
                // Qwen3.5's published non-thinking settings for prose: at temperature 1.0 a small
                // model wandered off the question. Proposed actions stay deterministic, because
                // the same message must classify the same way every time.
                samplerConfig = if (structured) {
                    SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0)
                } else {
                    SamplerConfig(topK = 20, topP = 0.8, temperature = 0.7)
                },
                maxOutputToken = request.maxOutputTokens,
                automaticToolCalling = false,
                thinkingConfig = ThinkingConfig(enableThinking = false),
                enableResponseFormat = structured,
                extraContext = mapOf("enable_thinking" to false),
            ),
        ).use { conversation ->
            try {
                conversation.sendMessageAsync(request.userPrompt, responseFormat = responseFormat).collect { chunk ->
                    currentCoroutineContext().ensureActive()
                    if (chunk.toolCalls.isNotEmpty()) throw OnDeviceModelException(OnDeviceModelStatus.FAILED)
                    // Reasoning channels and non-text content never become user-facing response text.
                    val text = chunk.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
                    if (text.isNotEmpty()) emit(text)
                }
            } finally {
                // LiteRT's Flow does not cancel native work in awaitClose(). Do it before releasing.
                runCatching { conversation.cancelProcess() }
            }
        }
    }

    override fun close() {
        if (engine.isInitialized()) engine.close()
    }
}
