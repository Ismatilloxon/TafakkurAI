package com.example.tafakkurai.ai.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** A platform capability. Implementations never send prompts or user data to a server. */
interface OnDeviceLanguageModel {
    suspend fun availability(languageTag: String): OnDeviceModelStatus

    /**
     * Context window of the model this host would admit for [languageTag], in tokens, so callers
     * can size a prompt to the engine instead of to a fixed character ceiling. The default is the
     * smallest window any bundled model declares: a host that reports nothing is assumed small,
     * because overflowing the window loses the whole turn.
     */
    suspend fun contextTokens(languageTag: String): Int = CONSERVATIVE_CONTEXT_TOKENS

    /** Cold stream of complete response snapshots. Cancellation stops delivery and requests runtime cancellation. */
    fun generate(request: OnDeviceGenerationRequest): Flow<String>

    companion object {
        /** Matches the smallest `contextTokens` in the bundled model manifests. */
        const val CONSERVATIVE_CONTEXT_TOKENS: Int = 2048
    }
}

enum class OnDeviceModelStatus {
    READY,
    MODEL_MISSING,
    DEVICE_UNSUPPORTED,
    LANGUAGE_UNSUPPORTED,
    MODEL_NOT_READY,
    MODEL_INVALID,
    REQUEST_TOO_LARGE,
    FAILED,
}

/** The host must constrain ACTION_JSON generation to one JSON object, with no prose wrapper. */
enum class OnDeviceResponseFormat { TEXT, ACTION_JSON }

data class OnDeviceGenerationRequest(
    val systemPrompt: String,
    val userPrompt: String,
    val languageTag: String,
    val maxOutputTokens: Int = DEFAULT_MAX_OUTPUT_TOKENS,
    val responseFormat: OnDeviceResponseFormat = OnDeviceResponseFormat.TEXT,
    /** Trusted application-derived decoding constraint, never a schema supplied by chat text. */
    val responseSchemaJson: String? = null,
) {
    fun validate() {
        if (userPrompt.isBlank() || languageTag.isBlank() || maxOutputTokens !in 1..MAX_OUTPUT_TOKENS) {
            throw OnDeviceModelException(OnDeviceModelStatus.FAILED)
        }
        // A bounded request avoids feeding an entire private database into the platform model.
        // Tokenizers differ; each native engine also enforces its own context-token ceiling.
        if (systemPrompt.length + userPrompt.length > MAX_INPUT_CHARACTERS) {
            throw OnDeviceModelException(OnDeviceModelStatus.REQUEST_TOO_LARGE)
        }
        responseSchemaJson?.let { schema ->
            if (responseFormat != OnDeviceResponseFormat.ACTION_JSON || schema.isBlank()) {
                throw OnDeviceModelException(OnDeviceModelStatus.FAILED)
            }
            if (schema.length > MAX_SCHEMA_CHARACTERS) {
                throw OnDeviceModelException(OnDeviceModelStatus.REQUEST_TOO_LARGE)
            }
            if (runCatching { Json.parseToJsonElement(schema) is JsonObject }.getOrDefault(false).not()) {
                throw OnDeviceModelException(OnDeviceModelStatus.FAILED)
            }
        }
    }

    companion object {
        /** Shared by every caller so a prompt budget and the request agree on the output reserve. */
        const val DEFAULT_MAX_OUTPUT_TOKENS = 384
        const val MAX_INPUT_CHARACTERS = 12_000
        const val MAX_OUTPUT_TOKENS = 768
        const val MAX_OUTPUT_CHARACTERS = 16_384
        const val MAX_SCHEMA_CHARACTERS = 16_384
    }
}

/** Carries a localizable reason only, never the native exception's potentially private prompt. */
class OnDeviceModelException(val reason: OnDeviceModelStatus) : Exception(reason.name)

/** Used by previews, tests and hosts without an installed native capability. No fake generation. */
class UnavailableOnDeviceLanguageModel(
    private val reason: OnDeviceModelStatus = OnDeviceModelStatus.MODEL_MISSING,
) : OnDeviceLanguageModel {
    override suspend fun availability(languageTag: String) = reason
    override fun generate(request: OnDeviceGenerationRequest): Flow<String> = flow {
        throw OnDeviceModelException(reason)
    }
}
