package com.example.tafakkurai.flashcards.importing

/**
 * Finds explicit "term — meaning" lines in text the user supplied (a PDF page, notes).
 * Nothing is inferred from prose: a line becomes a card only when it contains one of the
 * supported separators with text on both sides.
 */
object TextPairs {
    private val SEPARATORS = listOf("\t", " — ", " – ", " - ", " = ", ": ")
    private val BULLET = Regex("^(?:[-•*▪◦]|\\d{1,3}[.)])\\s*")

    fun extract(text: String, limit: Int = MAX_IMPORT_ROWS): List<ImportDraft> {
        val seen = hashSetOf<String>()
        val out = mutableListOf<ImportDraft>()
        for (raw in text.lineSequence()) {
            if (out.size >= limit) break
            val line = raw.trim().replace(BULLET, "").trim()
            if (line.isEmpty()) continue
            val split = SEPARATORS.mapNotNull { token ->
                line.indexOf(token).takeIf { it > 0 }?.let { it to token }
            }.minByOrNull { it.first } ?: continue
            val front = line.substring(0, split.first).trim()
            val back = line.substring(split.first + split.second.length).trim()
            if (front.isEmpty() || back.isEmpty() || front.length > MAX_IMPORT_FRONT || back.length > MAX_IMPORT_BACK) continue
            if (seen.add(importKey(front))) out += ImportDraft(front, back)
        }
        return out
    }
}
