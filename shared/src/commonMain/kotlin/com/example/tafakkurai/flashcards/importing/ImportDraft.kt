package com.example.tafakkurai.flashcards.importing

/**
 * A card proposed by an import, editable on the review step and saved only when the user
 * presses Create. [back] may be blank for scanned highlights until the user fills it in.
 */
data class ImportDraft(
    val front: String,
    val back: String,
    val note: String = "",
    val tags: List<String> = emptyList(),
) {
    val isComplete: Boolean get() = front.isNotBlank() && back.isNotBlank()
}

/** Where a set of drafts came from; also the ActivityEvent `source`. */
enum class ImportSource(val eventSource: String) {
    SPREADSHEET("spreadsheet"),
    PDF("pdf"),
    IMAGE("image"),
}

const val MAX_IMPORT_FRONT = 160
const val MAX_IMPORT_BACK = 600
const val MAX_IMPORT_NOTE = 600
const val MAX_IMPORT_ROWS = 2_000
const val MAX_IMPORT_BYTES = 25 * 1024 * 1024

/** Normalised comparison key so "Obsessed " and "obsessed" count as one front. */
fun importKey(front: String): String = front.trim().lowercase().replace(Regex("\\s+"), " ")
