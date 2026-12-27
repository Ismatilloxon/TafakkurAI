package com.example.tafakkurai.ai

import com.example.tafakkurai.ai.data.OnDeviceIntentInterpreter
import com.example.tafakkurai.ai.domain.*
import com.example.tafakkurai.i18n.Language
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class OnDeviceIntentInterpreterTest {
    @Test
    fun ready_model_understands_a_request_without_any_parser_keyword_gate() = runTest {
        val fixture = Fixture()
        fixture.model.output = """{"schemaVersion":1,"intent":"action","action":{"type":"create_task","title":"100 ta salovot","dueDate":"2026-10-13","dueTime":"22:00"}}"""
        val question = "Bugun kechki o‘nda yuzta salovot aytishni eslat"
        val result = fixture.interpreter.interpret(question)
        assertEquals(ParsedLocalIntent.Action(ProposedAction.CreateTask("100 ta salovot", "2026-10-13", "22:00")), result.intent)
        assertEquals(OnDeviceModelStatus.READY, result.modelStatus)
        val request = fixture.model.requests.single()
        assertEquals(OnDeviceResponseFormat.ACTION_JSON, request.responseFormat)
        assertEquals(OnDeviceActionSchema.forFacts(LocalClockFact.Exact("22:00"), LocalCalendarFact.Exact("2026-10-13", true)), request.responseSchemaJson)
        assertEquals(question, request.userPrompt)
        assertTrue(request.systemPrompt.contains("2026-10-13"))
        assertTrue(request.systemPrompt.contains("2026-10-14"))
        assertTrue(request.systemPrompt.contains("create_task: type,title,dueDate"))
        assertTrue(request.systemPrompt.contains("VerifiedClock=22:00"))
        assertTrue(request.systemPrompt.length + 4000 <= OnDeviceGenerationRequest.MAX_INPUT_CHARACTERS)
        assertEquals(384, request.maxOutputTokens)
        assertEquals(0, fixture.chat.historyReads)
    }

    @Test
    fun unavailable_model_keeps_the_deterministic_offline_path_and_honest_status() = runTest {
        val fixture = Fixture(status = OnDeviceModelStatus.MODEL_MISSING)
        val result = fixture.interpreter.interpret("add task Read tomorrow 22:00")
        assertIs<ParsedLocalIntent.Action>(result.intent)
        assertEquals(OnDeviceModelStatus.MODEL_MISSING, result.modelStatus)
        assertTrue(fixture.model.requests.isEmpty())
    }

    @Test
    fun model_classifies_questions_and_ambiguity_instead_of_a_keyword_mutation() = runTest {
        val fixture = Fixture()
        val none = fixture.interpreter.interpret("Explain how to create a task")
        assertEquals(ParsedLocalIntent.NotLocalAction, none.intent)
        fixture.model.output = """{"schemaVersion":1,"intent":"clarify"}"""
        val ambiguous = fixture.interpreter.interpret("Ertaga bomdoddan keyin shuni eslat")
        assertEquals(ParsedLocalIntent.NotLocalAction, ambiguous.intent)
        assertEquals(2, fixture.model.requests.size)
    }

    @Test
    fun hallucinated_time_never_previews_and_omitted_time_uses_the_explicit_user_fact() = runTest {
        val fixture = Fixture()
        val question = "Bugun kechki o‘nda yuzta salovot aytishni eslat"
        fixture.model.output = """{"schemaVersion":1,"intent":"action","action":{"type":"create_task","title":"100 ta salovot","dueDate":"2026-10-13","dueTime":"19:00"}}"""
        assertEquals(ParsedLocalIntent.Invalid(LocalActionIssue.NEEDS_CLARIFICATION),
            fixture.interpreter.interpret(question).intent)
        fixture.model.output = """{"schemaVersion":1,"intent":"action","action":{"type":"create_task","title":"100 ta salovot","dueDate":"2026-10-13"}}"""
        assertEquals(ParsedLocalIntent.Action(ProposedAction.CreateTask("100 ta salovot", "2026-10-13", "22:00")),
            fixture.interpreter.interpret(question).intent)
        assertEquals(2, fixture.model.requests.size)
    }

    @Test
    fun model_still_classifies_ambiguous_clocks_but_cannot_invent_a_schedule() = runTest {
        val fixture = Fixture()
        fixture.model.output = """{"schemaVersion":1,"intent":"action","action":{"type":"create_task","title":"Read","dueDate":"2026-10-13","dueTime":"22:00"}}"""
        for (question in listOf("Remind me at ten", "Har kuni 22:00 da eslat", "Ertaga bomdoddan keyin eslat", "Read 100 pages")) {
            assertEquals(ParsedLocalIntent.Invalid(LocalActionIssue.NEEDS_CLARIFICATION),
                fixture.interpreter.interpret(question).intent, question)
        }
        assertEquals(4, fixture.model.requests.size)
        fixture.model.requests.forEach { request ->
            assertEquals(OnDeviceActionSchema.forFacts(LocalTemporalFacts.parse(request.userPrompt),
                LocalCalendarFacts.parse(request.userPrompt, "2026-10-13")), request.responseSchemaJson)
            request.validate()
        }
    }

    @Test
    fun schema_and_postguards_reject_wrong_dates_historical_logs_and_unsupported_habit_schedules() = runTest {
        val fixture = Fixture()
        fixture.model.output = """{"schemaVersion":1,"intent":"action","action":{"type":"create_task","title":"Read","dueDate":"2026-10-14","dueTime":"22:00"}}"""
        assertEquals(ParsedLocalIntent.Invalid(LocalActionIssue.NEEDS_CLARIFICATION),
            fixture.interpreter.interpret("Bugun 22:00 da o‘qishni eslat").intent)
        fixture.model.output = """{"schemaVersion":1,"intent":"action","action":{"type":"log_activity","title":"Run","categoryId":"health","dueDate":"2026-10-12","durationMinutes":20}}"""
        assertEquals(ParsedLocalIntent.Invalid(LocalActionIssue.NEEDS_CLARIFICATION),
            fixture.interpreter.interpret("Kecha 20 minut yugurganimni qayd qil").intent)
        fixture.model.output = """{"schemaVersion":1,"intent":"action","action":{"type":"create_habit","name":"Read","categoryId":"reading"}}"""
        for (question in listOf("Har hafta o‘qish odatini qo‘sh", "Soat 22:00 da o‘qish odatini qo‘sh", "Ertaga o‘qish odatini boshlat")) {
            assertEquals(ParsedLocalIntent.Invalid(LocalActionIssue.NEEDS_CLARIFICATION),
                fixture.interpreter.interpret(question).intent, question)
        }
        assertEquals(5, fixture.model.requests.size)
    }

    @Test
    fun daily_habits_in_latin_and_cyrillic_reach_preview_without_inventing_a_schedule() = runTest {
        val fixture = Fixture()
        fixture.model.output = """{"schemaVersion":1,"intent":"action","action":{"type":"create_habit","name":"Kitob o‘qish","categoryId":"reading"}}"""
        for (question in listOf("Odat yarat: har kuni kitob o‘qish", "Одат ярат: ҳар куни китоб ўқиш")) {
            assertEquals(ParsedLocalIntent.Action(ProposedAction.CreateHabit("Kitob o‘qish", "reading")),
                fixture.interpreter.interpret(question).intent, question)
        }
        assertTrue(fixture.model.requests.all { it.systemPrompt.contains("VerifiedRecurrence=daily") })
    }

    @Test
    fun model_clarification_is_conversation_but_guard_rejections_remain_blocked() = runTest {
        val fixture = Fixture()
        fixture.model.output = """{"schemaVersion":1,"intent":"clarify"}"""
        for (question in listOf("men qaysi surah ni yodladim?", "Explain how to build a daily routine")) {
            assertEquals(ParsedLocalIntent.NotLocalAction, fixture.interpreter.interpret(question).intent)
        }
        fixture.model.output = """{"schemaVersion":1,"intent":"action","action":{"type":"create_task","title":"Read","dueDate":"2026-10-13","dueTime":"19:00"}}"""
        assertEquals(ParsedLocalIntent.Invalid(LocalActionIssue.NEEDS_CLARIFICATION),
            fixture.interpreter.interpret("Bugun 22:00 da o‘qishni eslat").intent)
    }

    @Test
    fun malformed_model_output_does_not_trigger_keyword_fallback_or_expose_native_errors() = runTest {
        val fixture = Fixture()
        fixture.model.output = "Private prose cannot execute a task"
        assertEquals(ParsedLocalIntent.Invalid(LocalActionIssue.INVALID_ARGUMENTS),
            fixture.interpreter.interpret("add task Read").intent)
        fixture.model.failure = IllegalStateException("Private database material")
        val failed = fixture.interpreter.interpret("add task Read")
        assertEquals(ParsedLocalIntent.Invalid(LocalActionIssue.ACTION_FAILED), failed.intent)
        assertEquals(OnDeviceModelStatus.FAILED, failed.modelStatus)
        assertFalse(failed.toString().contains("Private database material"))
    }

    @Test
    fun disabled_ai_never_calls_the_model_and_mid_generation_revocation_propagates_cancellation() = runTest {
        val fixture = Fixture()
        fixture.chat.setEnabled(false)
        assertFailsWith<CancellationException> { fixture.interpreter.interpret("add task Read") }
        assertEquals(0, fixture.model.availabilityCalls)
        fixture.chat.setEnabled(true)
        fixture.model.beforeEmit = { fixture.chat.setEnabled(false) }
        assertFailsWith<CancellationException> { fixture.interpreter.interpret("add task Read") }
        assertEquals(1, fixture.model.requests.size)
    }

    @Test
    fun a_message_that_fits_the_window_is_classified_and_a_longer_one_is_parsed_instead() = runTest {
        val fixture = Fixture()
        // The classifier shares the chat engine's context window, so what it accepts is what that
        // window holds, not the privacy ceiling. A longer message is never cut to fit: shortening
        // a command can turn it into a different command, and this decides whether data changes.
        val budget = PromptBudget.intentQuestion(
            language = Language.ENGLISH,
            contextTokens = OnDeviceLanguageModel.CONSERVATIVE_CONTEXT_TOKENS,
            maxOutputTokens = OnDeviceGenerationRequest.DEFAULT_MAX_OUTPUT_TOKENS,
            fixedCharacters = AiPrompts.intentSystem(
                language = Language.ENGLISH,
                today = "2026-10-13",
                tomorrow = "2026-10-14",
                clockFact = LocalTemporalFacts.parse("x").promptFact,
                calendarFact = LocalCalendarFacts.parse("x", "2026-10-13").promptFact,
                recurrenceFact = LocalRecurrenceFacts.parse("x").promptFact,
            ).length,
        )
        assertTrue(budget < 4000, "a 2048-token window cannot hold a 4000-character message")
        fixture.interpreter.interpret("x".repeat(budget))
        val sent = fixture.model.requests.single()
        sent.validate()
        assertEquals(budget, sent.userPrompt.length)

        val tooLarge = fixture.interpreter.interpret("x".repeat(budget + 1))
        assertEquals(OnDeviceModelStatus.REQUEST_TOO_LARGE, tooLarge.modelStatus)
        assertEquals(1, fixture.model.requests.size)
    }

    private class Fixture(status: OnDeviceModelStatus = OnDeviceModelStatus.READY) {
        val model = FakeModel(status)
        val chat = FakeChat()
        val interpreter = OnDeviceIntentInterpreter(model, chat, LocalActionParser(),
            language = { Language.ENGLISH }, today = { "2026-10-13" })
    }

    private class FakeModel(val status: OnDeviceModelStatus) : OnDeviceLanguageModel {
        var output = """{"schemaVersion":1,"intent":"none"}"""
        var availabilityCalls = 0
        var failure: Exception? = null
        var beforeEmit: () -> Unit = {}
        val requests = mutableListOf<OnDeviceGenerationRequest>()
        override suspend fun availability(languageTag: String): OnDeviceModelStatus { availabilityCalls++; return status }
        override fun generate(request: OnDeviceGenerationRequest): Flow<String> = flow {
            requests += request
            failure?.let { throw it }
            beforeEmit()
            emit(output)
        }
    }

    private class FakeChat : LocalChatRepository {
        override val changes = MutableStateFlow(0L)
        var prefs = LocalAiPreferences()
        var historyReads = 0
        override fun history(): List<LocalChatMessage> { historyReads++; return emptyList() }
        override fun append(role: String, text: String): LocalChatMessage = error("Interpreter cannot write")
        override fun clear() = Unit
        override fun preferences() = prefs
        override fun setEnabled(enabled: Boolean) { prefs = prefs.copy(enabled = enabled); changes.value++ }
        override fun setPersonalization(enabled: Boolean) { prefs = prefs.copy(personalization = enabled); changes.value++ }
        override fun storageBytes() = 0L
    }
}
