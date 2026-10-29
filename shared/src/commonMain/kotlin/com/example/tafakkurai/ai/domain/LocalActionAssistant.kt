package com.example.tafakkurai.ai.domain

/** Previewed local command boundary; model prose never receives execution access. */
interface LocalActionAssistant {
    val maxSourceChars: Int
    fun resolve(action: ProposedAction): LocalProposal
    fun saveSource(action: ProposedAction.CreateFlashcards, content: String): LocalProposal
    fun execute(action: ProposedAction): LocalExecutionResult
}
