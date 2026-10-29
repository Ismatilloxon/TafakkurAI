package com.example.tafakkurai.ai

import com.example.tafakkurai.ai.domain.LocalAiCipherException
import com.example.tafakkurai.ai.domain.OnDeviceGenerationRequest
import com.example.tafakkurai.ai.domain.OnDeviceModelException
import com.example.tafakkurai.ai.domain.OnDeviceModelStatus
import com.example.tafakkurai.ai.domain.OnDeviceActionSchema
import com.example.tafakkurai.ai.domain.OnDeviceResponseFormat
import com.example.tafakkurai.ai.domain.LocalClockFact
import com.example.tafakkurai.ai.domain.UnavailableLocalAiCipher
import com.example.tafakkurai.ai.domain.UnavailableOnDeviceLanguageModel
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class OnDeviceLanguageModelTest {
    @Test
    fun missingPlatformCapabilityNeverFabricatesAResponse() = runTest {
        val model = UnavailableOnDeviceLanguageModel()
        assertEquals(OnDeviceModelStatus.MODEL_MISSING, model.availability("uz-Latn"))
        val error = assertFailsWith<OnDeviceModelException> {
            model.generate(OnDeviceGenerationRequest("Use local sources", "Explain my study", "uz-Latn")).toList()
        }
        assertEquals(OnDeviceModelStatus.MODEL_MISSING, error.reason)
    }

    @Test
    fun oversizedContextIsRejectedInsteadOfSilentlyLosingSourceScope() {
        val error = assertFailsWith<OnDeviceModelException> {
            OnDeviceGenerationRequest("x".repeat(12_000), "source", "en").validate()
        }
        assertEquals(OnDeviceModelStatus.REQUEST_TOO_LARGE, error.reason)
    }

    @Test
    fun outputBudgetIsBounded() {
        assertFailsWith<OnDeviceModelException> {
            OnDeviceGenerationRequest("", "source", "en", maxOutputTokens = 769).validate()
        }
    }

    @Test
    fun response_schema_is_bounded_json_and_only_valid_for_action_generation() {
        val schema = OnDeviceActionSchema.forClock(LocalClockFact.Exact("22:00"))
        val request = OnDeviceGenerationRequest("Classify", "Remind me at 22:00", "en",
            responseFormat = OnDeviceResponseFormat.ACTION_JSON, responseSchemaJson = schema)
        request.validate()
        for (invalid in listOf("", "not JSON", "[]")) {
            assertEquals(OnDeviceModelStatus.FAILED, assertFailsWith<OnDeviceModelException> {
                request.copy(responseSchemaJson = invalid).validate()
            }.reason)
        }
        assertEquals(OnDeviceModelStatus.FAILED, assertFailsWith<OnDeviceModelException> {
            request.copy(responseFormat = OnDeviceResponseFormat.TEXT).validate()
        }.reason)
        assertEquals(OnDeviceModelStatus.REQUEST_TOO_LARGE, assertFailsWith<OnDeviceModelException> {
            request.copy(responseSchemaJson = "x".repeat(OnDeviceGenerationRequest.MAX_SCHEMA_CHARACTERS + 1)).validate()
        }.reason)
    }

    @Test
    fun absentEncryptionFailsClosedInBothDirections() {
        val cipher = UnavailableLocalAiCipher()
        assertFailsWith<LocalAiCipherException> { cipher.seal("private journal") }
        assertFailsWith<LocalAiCipherException> { cipher.open("private journal") }
    }
}
