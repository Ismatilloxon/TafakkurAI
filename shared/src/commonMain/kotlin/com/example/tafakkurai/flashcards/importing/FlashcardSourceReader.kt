package com.example.tafakkurai.flashcards.importing

/** One recognised word or phrase on a photo, and whether it was marked with a highlighter. */
data class ScannedWord(val text: String, val confidence: Float, val highlighted: Boolean)

sealed interface PdfOpenResult {
    data class Ok(val pageCount: Int) : PdfOpenResult
    data object Protected : PdfOpenResult
    data object Unreadable : PdfOpenResult
}

/**
 * On-device document reading. Nothing leaves the phone. A platform without a capability
 * reports it unsupported and the matching import option is not offered.
 */
interface FlashcardSourceReader {
    val supportsPdf: Boolean
    val supportsImageText: Boolean

    suspend fun openPdf(bytes: ByteArray): PdfOpenResult

    /** Text of 1-based [pages]; one string per page, in order. Null when unreadable. */
    suspend fun pdfText(bytes: ByteArray, pages: IntRange): List<String>?

    /** Words in reading order; null when the image could not be decoded. */
    suspend fun scanWords(imageBytes: ByteArray): List<ScannedWord>?
}

expect fun platformFlashcardSourceReader(): FlashcardSourceReader

/** Joins neighbouring highlighted words into the phrases a reader marked. */
fun highlightedPhrases(words: List<ScannedWord>): List<ScannedWord> {
    val out = mutableListOf<ScannedWord>()
    var current: MutableList<ScannedWord>? = null
    fun flush() {
        current?.takeIf { it.isNotEmpty() }?.let { run ->
            val text = run.joinToString(" ") { it.text }.trim().trim(',', '.', ';', ':', '!', '?', '"', '“', '”')
            if (text.isNotEmpty()) out += ScannedWord(text, run.minOf { it.confidence }, true)
        }
        current = null
    }
    words.forEach { word ->
        if (word.highlighted) (current ?: mutableListOf<ScannedWord>().also { current = it }) += word
        else flush()
    }
    flush()
    val seen = hashSetOf<String>()
    return out.filter { seen.add(importKey(it.text)) }
}
