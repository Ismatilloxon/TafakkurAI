package com.example.tafakkurai.flashcards.importing

/**
 * Inflates a raw DEFLATE stream (no zlib header), as stored inside .xlsx zip entries.
 * Returns null when the data is corrupt or would exceed [expectedSize].
 */
expect fun inflateRaw(input: ByteArray, expectedSize: Int): ByteArray?
