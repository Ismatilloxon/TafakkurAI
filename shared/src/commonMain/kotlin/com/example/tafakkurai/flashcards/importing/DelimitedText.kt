package com.example.tafakkurai.flashcards.importing

/**
 * RFC 4180-style reader for .csv and .tsv exports. The delimiter is detected from the
 * first record (comma, semicolon for European Excel, or tab), quotes may span lines, and
 * a UTF-8 byte-order mark is ignored.
 */
object DelimitedText {
    private val CANDIDATES = charArrayOf(',', ';', '\t')

    fun decode(bytes: ByteArray): String {
        val text = bytes.decodeToString()
        return if (text.startsWith('﻿')) text.substring(1) else text
    }

    fun detectDelimiter(text: String): Char {
        val counts = IntArray(CANDIDATES.size)
        var quoted = false
        for (ch in text) {
            if (ch == '"') quoted = !quoted
            if (!quoted && (ch == '\n' || ch == '\r')) break
            if (!quoted) CANDIDATES.forEachIndexed { i, c -> if (ch == c) counts[i]++ }
        }
        val best = counts.indices.maxByOrNull { counts[it] } ?: 0
        return if (counts[best] == 0) ',' else CANDIDATES[best]
    }

    fun parse(text: String, delimiter: Char = detectDelimiter(text), maxRows: Int = MAX_IMPORT_ROWS + 1): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        fun endCell() { row += cell.toString().trim(); cell.clear() }
        fun endRow() {
            endCell()
            if (row.any { it.isNotEmpty() }) rows += row
            row = mutableListOf()
        }
        while (i < text.length && rows.size < maxRows) {
            val ch = text[i]
            when {
                quoted && ch == '"' && i + 1 < text.length && text[i + 1] == '"' -> { cell.append('"'); i++ }
                ch == '"' -> quoted = !quoted
                !quoted && ch == delimiter -> endCell()
                !quoted && ch == '\r' -> {
                    if (i + 1 < text.length && text[i + 1] == '\n') i++
                    endRow()
                }
                !quoted && ch == '\n' -> endRow()
                else -> cell.append(ch)
            }
            i++
        }
        if (rows.size < maxRows && (cell.isNotEmpty() || row.isNotEmpty())) endRow()
        return rows
    }
}
