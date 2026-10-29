package com.example.tafakkurai.ai.domain

/** Understanding a request is separate from resolving sources, previewing and executing it. */
interface LocalIntentInterpreter {
    suspend fun interpret(text: String): LocalIntentInterpretation
}

data class LocalIntentInterpretation(
    val intent: ParsedLocalIntent,
    val modelStatus: OnDeviceModelStatus,
)
