package com.example.tafakkurai.ai

import com.example.tafakkurai.ai.domain.AiPrompts
import com.example.tafakkurai.ai.domain.OnDeviceGenerationRequest
import com.example.tafakkurai.ai.domain.OnDeviceLanguageModel
import com.example.tafakkurai.ai.domain.PromptBudget
import com.example.tafakkurai.i18n.Language
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PromptBudgetTest {

    @Test
    fun a_whole_chat_prompt_fits_the_smallest_bundled_context_window() {
        Language.entries.forEach { language ->
            val rules = AiPrompts.chatSystem(language, "", "", "")
            val budget = PromptBudget.chat(
                language = language,
                contextTokens = OnDeviceLanguageModel.CONSERVATIVE_CONTEXT_TOKENS,
                maxOutputTokens = OnDeviceGenerationRequest.DEFAULT_MAX_OUTPUT_TOKENS,
                fixedCharacters = rules.length,
            )
            val assembled = AiPrompts.chatSystem(
                language = language,
                evidence = "e".repeat(budget.evidence),
                conversation = "c".repeat(budget.conversation),
                studySourceIndex = "",
            ).length + budget.question
            val ceiling = PromptBudget.inputCharacters(
                language = language,
                contextTokens = OnDeviceLanguageModel.CONSERVATIVE_CONTEXT_TOKENS,
                maxOutputTokens = OnDeviceGenerationRequest.DEFAULT_MAX_OUTPUT_TOKENS,
            )
            assertTrue(assembled <= ceiling, "$language assembles $assembled characters over $ceiling")
        }
    }

    @Test
    fun cyrillic_gets_a_smaller_character_budget_than_latin_for_the_same_window() {
        // The same sentence costs about twice the tokens in Cyrillic on a Qwen-family tokenizer,
        // so an equal character budget would overflow the window in Uzbek Cyrillic and Russian.
        val latin = PromptBudget.inputCharacters(Language.UZBEK_LATIN, 2048, 384)
        val cyrillic = PromptBudget.inputCharacters(Language.UZBEK_CYRILLIC, 2048, 384)
        assertTrue(cyrillic < latin)
        assertEquals(latin * 2 / 3, cyrillic)
    }

    @Test
    fun a_window_too_small_for_its_rules_still_leaves_room_for_the_question() {
        val budget = PromptBudget.chat(
            language = Language.ENGLISH,
            contextTokens = 512,
            maxOutputTokens = 384,
            fixedCharacters = 4_000,
        )
        assertTrue(budget.question > 0)
        assertTrue(budget.evidence >= 0)
        assertTrue(budget.conversation >= 0)
    }

    @Test
    fun a_larger_window_is_actually_used() {
        val small = PromptBudget.intentQuestion(Language.ENGLISH, 2048, 384, fixedCharacters = 1_000)
        val large = PromptBudget.intentQuestion(Language.ENGLISH, 4096, 384, fixedCharacters = 1_000)
        assertTrue(large > small)
    }

    @Test
    fun the_intent_classifier_is_told_the_answer_language_by_name() {
        Language.entries.forEach { language ->
            val prompt = AiPrompts.intentSystem(
                language = language,
                today = "2026-12-21",
                tomorrow = "2026-12-22",
                clockFact = "VerifiedClock=none.",
                calendarFact = "VerifiedDate=2026-12-21.",
                recurrenceFact = "VerifiedRecurrence=none.",
            )
            assertTrue(prompt.contains(AiPrompts.languageName(language)))
            assertTrue(prompt.contains("2026-12-22"))
        }
    }
}
