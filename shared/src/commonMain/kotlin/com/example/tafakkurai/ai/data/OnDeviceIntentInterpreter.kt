package com.example.tafakkurai.ai.data

import com.example.tafakkurai.ai.domain.*
import com.example.tafakkurai.habits.dateKeyOf
import com.example.tafakkurai.habits.dayNumberOfKey
import com.example.tafakkurai.i18n.Language
import com.example.tafakkurai.prayer.deviceDateKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Uses a replaceable local model for intent; deterministic parsing is only an unavailable-model fallback. */
class OnDeviceIntentInterpreter(
    private val model: OnDeviceLanguageModel,
    private val history: LocalChatRepository,
    private val parser: LocalActionParser,
    private val language: () -> Language,
    private val today: () -> String = ::deviceDateKey,
    private val decoder: ActionJsonDecoder = ActionJsonDecoder(),
) : LocalIntentInterpreter {
    override suspend fun interpret(text: String): LocalIntentInterpretation = withContext(Dispatchers.Default) {
        currentCoroutineContext().ensureActive()
        requireEnabled()
        val locale = language()
        val date = today()
        val tomorrow = dayNumberOfKey(date)?.let { dateKeyOf(it + 1) } ?: date
        val clock = LocalTemporalFacts.parse(text)
        val recurrence = LocalRecurrenceFacts.parse(text)
        val calendar = LocalCalendarFacts.parse(text, date)
        val status = try { model.availability(locale.code) }
        catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { OnDeviceModelStatus.FAILED }
        requireEnabled()
        if (status != OnDeviceModelStatus.READY) {
            val parsed = LocalTemporalFacts.ground(parser.parse(text, date, tomorrow), clock, recurrence)
            return@withContext LocalIntentInterpretation(LocalCalendarFacts.ground(parsed, calendar, date), status)
        }
        val instructions = AiPrompts.intentSystem(
            language = locale,
            today = date,
            tomorrow = tomorrow,
            clockFact = clock.promptFact,
            calendarFact = calendar.promptFact,
            recurrenceFact = recurrence.promptFact,
        )
        // The classifier shares the chat responder's engine, so it shares its context window too.
        // A message longer than the window used to fail the whole classification, which silently
        // demoted every action request to the deterministic parser.
        val questionBudget = PromptBudget.intentQuestion(
            language = locale,
            contextTokens = model.contextTokens(locale.code),
            maxOutputTokens = OnDeviceGenerationRequest.DEFAULT_MAX_OUTPUT_TOKENS,
            fixedCharacters = instructions.length,
        )
        if (text.length > questionBudget) {
            // This classifier decides whether the user's data changes, and a shortened command can
            // read as a different command, so an oversized message is parsed deterministically
            // rather than cut to fit. The status still says why the model was skipped.
            val parsed = LocalTemporalFacts.ground(parser.parse(text, date, tomorrow), clock, recurrence)
            return@withContext LocalIntentInterpretation(
                LocalCalendarFacts.ground(parsed, calendar, date),
                OnDeviceModelStatus.REQUEST_TOO_LARGE,
            )
        }
        val request = OnDeviceGenerationRequest(
            systemPrompt = instructions,
            userPrompt = text,
            languageTag = locale.code,
            responseFormat = OnDeviceResponseFormat.ACTION_JSON,
            responseSchemaJson = OnDeviceActionSchema.forFacts(clock, calendar),
        )
        try {
            request.validate()
            requireEnabled()
            var finalSnapshot = ""
            model.generate(request).collect { snapshot ->
                currentCoroutineContext().ensureActive()
                requireEnabled()
                if (snapshot.length > OnDeviceGenerationRequest.MAX_OUTPUT_CHARACTERS) {
                    throw OnDeviceModelException(OnDeviceModelStatus.REQUEST_TOO_LARGE)
                }
                finalSnapshot = snapshot
            }
            currentCoroutineContext().ensureActive()
            requireEnabled()
            val decoded = decoder.decode(finalSnapshot)
            // An uncertain classifier has no validated mutation to preview. Let the chat responder
            // answer or ask naturally. Rejections of actual action arguments still block below.
            if (decoded == ParsedLocalIntent.Invalid(LocalActionIssue.NEEDS_CLARIFICATION)) {
                return@withContext LocalIntentInterpretation(ParsedLocalIntent.NotLocalAction, status)
            }
            val parsed = LocalTemporalFacts.ground(decoded, clock, recurrence)
            LocalIntentInterpretation(LocalCalendarFacts.ground(parsed, calendar, date), status)
        } catch (cancel: CancellationException) { throw cancel }
        catch (failure: Exception) {
            val reason = (failure as? OnDeviceModelException)?.reason ?: OnDeviceModelStatus.FAILED
            LocalIntentInterpretation(ParsedLocalIntent.Invalid(LocalActionIssue.ACTION_FAILED), reason)
        }
    }

    private fun requireEnabled() {
        if (!history.preferences().enabled) throw CancellationException("AI disabled")
    }
}
