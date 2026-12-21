package com.example.tafakkurai.ai.domain

import com.example.tafakkurai.i18n.Language

/**
 * How much prompt text a local model can actually accept.
 *
 * [OnDeviceGenerationRequest.MAX_INPUT_CHARACTERS] is a privacy ceiling: it stops a whole private
 * database from reaching a platform model. It says nothing about the engine, and a request that
 * passes it can still exceed a bundled model's context window, which fails the whole turn instead
 * of shortening it. This object converts the admitted model's context window into character caps
 * for the parts a prompt is assembled from, longest-lived part first.
 *
 * Characters per token are deliberately pessimistic, and lower for Cyrillic: the same sentence in
 * Uzbek Cyrillic costs roughly twice the tokens of its Latin spelling on a Qwen-family tokenizer.
 * Budgeting low wastes a little context; budgeting high loses the answer.
 */
object PromptBudget {

    /** Room for the chat template, the schema grammar's preamble and tokenizer disagreement. */
    const val SAFETY_TOKENS: Int = 128

    /** Below this a prompt cannot carry its own rules, so a smaller result is never returned. */
    const val MIN_INPUT_CHARACTERS: Int = 600

    fun charactersPerToken(language: Language): Int = when (language) {
        Language.UZBEK_CYRILLIC, Language.RUSSIAN -> 2
        Language.UZBEK_LATIN, Language.ENGLISH -> 3
    }

    /** Total characters available for system prompt plus user prompt together. */
    fun inputCharacters(language: Language, contextTokens: Int, maxOutputTokens: Int): Int {
        val usable = contextTokens - maxOutputTokens - SAFETY_TOKENS
        return (usable * charactersPerToken(language)).coerceAtLeast(MIN_INPUT_CHARACTERS)
    }

    /**
     * Character caps for the variable parts of a chat prompt, after [fixedCharacters] of rules.
     * The question keeps its share first: an answer to a truncated question is worthless, while
     * evidence and history only make the answer better.
     */
    fun chat(
        language: Language,
        contextTokens: Int,
        maxOutputTokens: Int,
        fixedCharacters: Int,
    ): ChatAllocation {
        val remaining = (inputCharacters(language, contextTokens, maxOutputTokens) - fixedCharacters)
            .coerceAtLeast(MIN_QUESTION_CHARACTERS)
        val question = (remaining * 2 / 5).coerceIn(MIN_QUESTION_CHARACTERS, remaining)
        val rest = remaining - question
        val evidence = rest * 3 / 5
        return ChatAllocation(
            question = question,
            evidence = evidence,
            conversation = rest - evidence,
        )
    }

    /** Characters the classified message may keep, after [fixedCharacters] of rules and examples. */
    fun intentQuestion(
        language: Language,
        contextTokens: Int,
        maxOutputTokens: Int,
        fixedCharacters: Int,
    ): Int = (inputCharacters(language, contextTokens, maxOutputTokens) - fixedCharacters)
        .coerceAtLeast(MIN_QUESTION_CHARACTERS)

    data class ChatAllocation(val question: Int, val evidence: Int, val conversation: Int)

    /** A question shorter than this is not worth sending at all. */
    private const val MIN_QUESTION_CHARACTERS: Int = 240
}
