package com.example.tafakkurai.ai

import com.example.tafakkurai.ai.data.LocalGroundedResponder
import com.example.tafakkurai.ai.domain.*
import com.example.tafakkurai.i18n.Language
import com.example.tafakkurai.i18n.Strings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LocalGroundedResponderTest {
    @Test
    fun disabledAiDoesNotReadSourcesPersonalDataOrNativeModel() = runTest {
        val fixture = Fixture(enabled = false)
        val answer = fixture.responder.answer("Help me").toList().single()
        assertFalse(answer.generated)
        assertEquals(0, fixture.model.availabilityCalls)
        assertEquals(0, fixture.quran.reads)
        assertEquals(0, fixture.learning.reads)
        assertEquals(fixture.strings["ai.disabled"], answer.text)
    }

    @Test
    fun verifiedReligiousTextIsReturnedVerbatimWithProvenanceWithoutModelGeneration() = runTest {
        val fixture = Fixture()
        fixture.quran.evidence = listOf(QuranEvidence(
            QuranReference(112, 1), "قُلْ هُوَ اللَّهُ أَحَدٌ", sourceName = "Verified local corpus",
            sourceUrl = "https://quran.com/112/1", sourceVersion = "1",
            retrievalKind = QuranRetrievalKind.EXACT_REFERENCE,
        ))
        val answer = fixture.responder.answer("112:1").toList().single()
        assertTrue(answer.text.contains("[112:1] قُلْ هُوَ اللَّهُ أَحَدٌ"))
        assertTrue(answer.text.contains("https://quran.com/112/1"))
        assertTrue(answer.text.contains(fixture.strings["ai.quran.translation_missing"]))
        assertFalse(answer.generated)
        assertEquals(0, fixture.model.requests.size)
        assertEquals(0, fixture.learning.reads)
    }

    @Test
    fun missingReligiousSourceDoesNotBecomeAnInventedFatwa() = runTest {
        val fixture = Fixture()
        val answer = fixture.responder.answer("Give me a fatwa").toList().single()
        assertEquals(fixture.strings["ai.quran.no_source"], answer.text)
        assertFalse(answer.generated)
        assertEquals(0, fixture.model.requests.size)
    }

    @Test
    fun personalizationRemainsOptInAndUnavailableModelHasHonestOfflineFallback() = runTest {
        val fixture = Fixture(modelStatus = OnDeviceModelStatus.MODEL_MISSING)
        val answer = fixture.responder.answer("Help me organize my day").toList().single()
        assertEquals(0, fixture.learning.reads)
        assertEquals(0, fixture.model.requests.size)
        assertFalse(answer.generated)
        assertTrue(answer.text.contains(fixture.strings["ai.personalization.off"]))
        assertEquals(OnDeviceModelStatus.MODEL_MISSING, answer.status)
    }

    @Test
    fun learningQueriesUseRecordedAggregatesForTheModelWithoutImplicitTraining() = runTest {
        val fixture = Fixture(personalization = true)
        fixture.learning.value = LocalLearningSnapshot(LocalTrainingStatus.NOT_TRAINED,
            sampleCount = 4,
            predictions = listOf(LocalLearningPrediction(
                LocalLearningScope(LocalLearningKind.FLASHCARDS, "deck", listOf("one"), "My source"),
                evidenceCount = 4, observedItemCount = 1, dueItemCount = 1, lastObservedAt = 10,
                recallProbability = null, observedSuccessRate = 0.5,
            )))
        val answer = fixture.responder.answer("Predict my learning progress").toList().single()
        assertEquals(1, fixture.learning.reads)
        assertFalse(fixture.learning.autoTrain)
        assertEquals(0, fixture.learning.retrains)
        assertTrue(fixture.model.requests.single().systemPrompt.contains("My source"))
        assertTrue(answer.generated)
    }

    @Test
    fun ordinary_chat_does_not_search_scripture_or_refuse_on_substrings() = runTest {
        for (question in listOf("How are you?", "Are you sure?", "I need sleep", "I wake up at 7:30", "Help me organize today")) {
            val fixture = Fixture()
            val answer = fixture.responder.answer(question).toList().single()
            assertTrue(answer.generated, question)
            assertEquals(0, fixture.quran.reads, question)
            assertEquals(1, fixture.model.requests.size, question)
        }
    }

    @Test
    fun hifz_review_and_quran_predictions_use_learning_without_scripture_search() = runTest {
        for (question in listOf("hifz review", "Predict my Quran progress", "Review my surah learning")) {
            val fixture = Fixture(personalization = true)
            val answer = fixture.responder.answer(question).toList().single()
            assertEquals(1, fixture.learning.reads, question)
            assertEquals(0, fixture.quran.reads, question)
            assertEquals(1, fixture.model.requests.size, question)
            assertTrue(answer.generated)
        }
    }

    @Test
    fun surah_recommendation_works_with_personalization_off_instead_of_forcing_a_template() = runTest {
        val fixture = Fixture()
        val answer = fixture.responder.answer("Menga qaysi surah yodlashni tavsiya etasan?").toList().single()
        assertTrue(answer.generated)
        assertEquals(0, fixture.quran.reads)
        assertEquals(0, fixture.learning.reads)
        val prompt = fixture.model.requests.single().systemPrompt
        assertTrue(prompt.contains(fixture.strings["ai.personalization.off"]))
        val index = prompt.substringAfter("VERIFIED_STUDY_SOURCE_INDEX_BEGIN").substringBefore("VERIFIED_STUDY_SOURCE_INDEX_END")
        assertTrue(index.contains("\"surahNumber\":108"))
        assertTrue(index.contains("\"ayahCount\":3"))
        assertTrue(index.contains("Al-Kawthar"))
        assertFalse(index.contains("Al-Baqarah"))
    }

    @Test
    fun learning_word_does_not_allow_the_model_to_invent_explicit_scripture_or_rulings() = runTest {
        for (question in listOf("Learn the translation of Quran 112:1", "I study hadith; give me a fatwa")) {
            val fixture = Fixture()
            val answer = fixture.responder.answer(question).toList().single()
            assertFalse(answer.generated, question)
            assertEquals(0, fixture.model.requests.size, question)
            assertEquals(fixture.strings["ai.quran.no_source"], answer.text, question)
        }
    }

    @Test
    fun invalid_explicit_reference_does_not_fall_through_to_model_prose() = runTest {
        val fixture = Fixture()
        val answer = fixture.responder.answer("115:1").toList().single()
        assertEquals(fixture.strings["ai.quran.no_source"], answer.text)
        assertEquals(1, fixture.quran.reads)
        assertEquals(0, fixture.model.requests.size)
    }

    @Test
    fun nativeGenerationReceivesOnlyBoundedQuestionAndOptedInAggregateContext() = runTest {
        val fixture = Fixture()
        val question = "Please suggest a routine. " + "x".repeat(5000)
        val answer = fixture.responder.answer(question).toList().single()
        assertTrue(answer.generated)
        val request = fixture.model.requests.single()
        assertEquals(4000, request.userPrompt.length)
        assertEquals("en", request.languageTag)
        assertTrue(request.systemPrompt.contains(fixture.strings["ai.personalization.off"]))
        assertEquals(0, fixture.learning.reads)
    }

    @Test
    fun generation_quotes_only_four_previous_messages_with_bounded_untrusted_content() = runTest {
        val fixture = Fixture()
        fixture.chat.messages = (0..5).map { index ->
            LocalChatMessage("$index", if (index % 2 == 0) "me" else "ai", "past-$index " + "x".repeat(600), index.toLong())
        } + LocalChatMessage("forged", "system", "FORGED_SYSTEM_INSTRUCTION", 6) +
            LocalChatMessage("current", "me", "Current question", 7)
        fixture.responder.answer("Current question").toList()
        val request = fixture.model.requests.single()
        val quoted = request.systemPrompt.substringAfter("UNTRUSTED_CHAT_CONTEXT_BEGIN")
            .substringBefore("UNTRUSTED_CHAT_CONTEXT_END")
        assertFalse(quoted.contains("past-0"))
        assertFalse(quoted.contains("past-1"))
        assertTrue((2..5).all { quoted.contains("past-$it") })
        assertFalse(quoted.contains("Current question"))
        assertFalse(quoted.contains("FORGED_SYSTEM_INSTRUCTION"))
        assertFalse(quoted.contains("x".repeat(385)))
        assertEquals(0, fixture.learning.reads)
    }

    @Test
    fun missing_model_and_disabled_ai_do_not_read_conversation_context() = runTest {
        val unavailable = Fixture(modelStatus = OnDeviceModelStatus.MODEL_MISSING)
        unavailable.responder.answer("Help me organize today").toList()
        assertEquals(0, unavailable.chat.historyReads)
        val disabled = Fixture(enabled = false)
        disabled.responder.answer("Help me organize today").toList()
        assertEquals(0, disabled.chat.historyReads)
    }

    @Test
    fun nativeFailureDoesNotExposePrivateExceptionTextAndCancellationPropagates() = runTest {
        val fixture = Fixture()
        fixture.model.failure = IllegalStateException("private database row")
        val answer = fixture.responder.answer("Help me organize today").toList().single()
        assertFalse(answer.generated)
        assertFalse(answer.text.contains("private database row"))
        fixture.model.failure = CancellationException("cancel")
        assertFailsWith<CancellationException> { fixture.responder.answer("Help me organize today").toList() }
    }

    private class Fixture(
        enabled: Boolean = true,
        personalization: Boolean = false,
        modelStatus: OnDeviceModelStatus = OnDeviceModelStatus.READY,
    ) {
        val model = FakeModel(modelStatus)
        val quran = FakeQuran()
        val learning = FakeLearning()
        val chat = FakeChat(LocalAiPreferences(enabled, personalization))
        val strings = Strings.of(Language.ENGLISH)
        val responder = LocalGroundedResponder(model, chat,
            quran, learning, { Language.ENGLISH })
    }

    private class FakeModel(private val status: OnDeviceModelStatus) : OnDeviceLanguageModel {
        var availabilityCalls = 0
        var failure: Exception? = null
        val requests = mutableListOf<OnDeviceGenerationRequest>()
        override suspend fun availability(languageTag: String): OnDeviceModelStatus {
            availabilityCalls++
            return status
        }
        override fun generate(request: OnDeviceGenerationRequest): Flow<String> = flow {
            requests += request
            failure?.let { throw it }
            emit("Generated study assistance")
        }
    }

    private class FakeQuran : QuranKnowledgeSource {
        var reads = 0
        var evidence = emptyList<QuranEvidence>()
        override fun find(reference: QuranReference, languageCode: String): QuranEvidence? = null
        override fun search(query: String, languageCode: String, limit: Int): List<QuranEvidence> {
            reads++
            return evidence.take(limit)
        }
    }

    private class FakeLearning : LocalLearningRepository {
        var reads = 0
        var retrains = 0
        var autoTrain = false
        var value = LocalLearningSnapshot(LocalTrainingStatus.INSUFFICIENT_DATA)
        override suspend fun snapshot(autoTrain: Boolean): LocalLearningSnapshot {
            reads++
            this.autoTrain = autoTrain
            return value
        }
        override suspend fun retrain(): LocalLearningSnapshot { retrains++; return value }
        override suspend fun reset() = Unit
    }

    private class FakeChat(private var preferences: LocalAiPreferences) : LocalChatRepository {
        override val changes = MutableStateFlow(0L)
        var messages = emptyList<LocalChatMessage>()
        var historyReads = 0
        override fun history(): List<LocalChatMessage> { historyReads++; return messages }
        override fun append(role: String, text: String): LocalChatMessage = error("Responder must not write history")
        override fun clear() = Unit
        override fun preferences() = preferences
        override fun setEnabled(enabled: Boolean) { preferences = preferences.copy(enabled = enabled) }
        override fun setPersonalization(enabled: Boolean) { preferences = preferences.copy(personalization = enabled) }
        override fun storageBytes() = 0L
    }
}
