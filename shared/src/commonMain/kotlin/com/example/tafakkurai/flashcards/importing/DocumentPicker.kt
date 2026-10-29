package com.example.tafakkurai.flashcards.importing

import androidx.compose.runtime.Composable

/** File families an import step accepts. */
enum class DocumentKind { SPREADSHEET, PDF, IMAGE }

sealed interface DocumentPickResult {
    data class Picked(val name: String, val bytes: ByteArray) : DocumentPickResult
    data class TooLarge(val name: String) : DocumentPickResult
    data object Failed : DocumentPickResult
    data object Cancelled : DocumentPickResult
}

/** Returns a launcher for the system file picker (Files on iOS, the document picker on Android). */
@Composable
expect fun rememberDocumentPicker(kind: DocumentKind, onResult: (DocumentPickResult) -> Unit): () -> Unit
