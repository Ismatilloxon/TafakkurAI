package com.example.tafakkurai.flashcards.importing

/**
 * Android has no bundled PDF text or OCR engine in this app yet, so both imports report
 * unsupported and the Add sheet does not offer them. Spreadsheet import works everywhere.
 */
private object UnsupportedSourceReader : FlashcardSourceReader {
    override val supportsPdf: Boolean = false
    override val supportsImageText: Boolean = false
    override suspend fun openPdf(bytes: ByteArray): PdfOpenResult = PdfOpenResult.Unreadable
    override suspend fun pdfText(bytes: ByteArray, pages: IntRange): List<String>? = null
    override suspend fun scanWords(imageBytes: ByteArray): List<ScannedWord>? = null
}

actual fun platformFlashcardSourceReader(): FlashcardSourceReader = UnsupportedSourceReader
