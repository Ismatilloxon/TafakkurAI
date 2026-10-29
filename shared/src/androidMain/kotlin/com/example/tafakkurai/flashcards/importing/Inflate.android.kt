package com.example.tafakkurai.flashcards.importing

import java.util.zip.Inflater

actual fun inflateRaw(input: ByteArray, expectedSize: Int): ByteArray? {
    if (expectedSize < 0) return null
    val inflater = Inflater(true)
    return try {
        inflater.setInput(input)
        val out = ByteArray(expectedSize)
        var written = 0
        while (!inflater.finished() && written < expectedSize) {
            val n = inflater.inflate(out, written, expectedSize - written)
            if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
            written += n
        }
        if (written == expectedSize) out else null
    } catch (_: Exception) {
        null
    } finally {
        inflater.end()
    }
}
