package com.example.tafakkurai.flashcards.importing

/**
 * Minimal Office Open XML reader: enough of .xlsx to list sheets and read cell text.
 * Formulas contribute their cached value; styles, dates and rich formatting are ignored.
 */
object XlsxReader {
    sealed interface Result {
        data class Ok(val sheets: List<SpreadsheetSheet>) : Result
        /** Password-protected workbooks are OLE files, not zip archives. */
        data object Protected : Result
        data object Unreadable : Result
    }

    private const val MAX_ENTRY_BYTES = 40 * 1024 * 1024

    fun read(bytes: ByteArray): Result {
        if (bytes.size >= 8 && bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte()) return Result.Protected
        val zip = ZipIndex.of(bytes) ?: return Result.Unreadable
        val workbook = zip.text("xl/workbook.xml") ?: return Result.Unreadable
        val rels = zip.text("xl/_rels/workbook.xml.rels").orEmpty()
        val shared = zip.text("xl/sharedStrings.xml")?.let(::sharedStrings).orEmpty()
        val targets = RELATIONSHIP.findAll(rels).associate { match ->
            attr(match.value, "Id") to attr(match.value, "Target")
        }
        val sheets = SHEET.findAll(workbook).mapNotNull { match ->
            val name = xmlDecode(attr(match.value, "name"))
            val target = targets[attr(match.value, "r:id")] ?: return@mapNotNull null
            val path = target.removePrefix("/").let { if (it.startsWith("xl/")) it else "xl/$it" }
            val xml = zip.text(path) ?: return@mapNotNull null
            SpreadsheetSheet(name, rows(xml, shared))
        }.toList()
        return if (sheets.isEmpty()) Result.Unreadable else Result.Ok(sheets)
    }

    private fun sharedStrings(xml: String): List<String> =
        SHARED_ITEM.findAll(xml).map { item -> textRuns(item.groupValues[1]) }.toList()

    private fun textRuns(fragment: String): String =
        TEXT_RUN.findAll(fragment).joinToString("") { xmlDecode(it.groupValues[1]) }

    private fun rows(xml: String, shared: List<String>): List<List<String>> {
        val out = mutableListOf<List<String>>()
        for (row in ROW.findAll(xml)) {
            if (out.size > MAX_IMPORT_ROWS) break
            val cells = HashMap<Int, String>()
            var nextColumn = 0
            for (cell in CELL.findAll(row.groupValues[1])) {
                val open = cell.groupValues[1]
                val body = cell.groupValues[2]
                val ref = attr(open, "r")
                val column = if (ref.isNotEmpty()) columnIndex(ref) else nextColumn
                nextColumn = column + 1
                val type = attr(open, "t")
                val raw = VALUE.find(body)?.groupValues?.get(1)?.let(::xmlDecode)
                val text = when (type) {
                    "s" -> raw?.toIntOrNull()?.let { shared.getOrNull(it) }
                    "inlineStr" -> textRuns(body)
                    "b" -> raw?.let { if (it == "1") "TRUE" else "FALSE" }
                    else -> raw
                }.orEmpty().trim()
                if (text.isNotEmpty() && column < MAX_COLUMNS) cells[column] = text
            }
            if (cells.isNotEmpty()) {
                val width = cells.keys.max() + 1
                out += List(width) { cells[it].orEmpty() }
            }
        }
        return out
    }

    private fun columnIndex(ref: String): Int {
        var index = 0
        for (ch in ref) {
            if (ch !in 'A'..'Z') break
            index = index * 26 + (ch - 'A' + 1)
        }
        return (index - 1).coerceAtLeast(0)
    }

    private fun attr(tag: String, name: String): String =
        Regex("(?:^|\\s)${Regex.escape(name)}=\"([^\"]*)\"").find(tag)?.groupValues?.get(1).orEmpty()

    internal fun xmlDecode(value: String): String {
        if ('&' !in value) return value
        return ENTITY.replace(value) { match ->
            when (val body = match.groupValues[1]) {
                "amp" -> "&"
                "lt" -> "<"
                "gt" -> ">"
                "quot" -> "\""
                "apos" -> "'"
                else -> {
                    val code = if (body.startsWith("#x") || body.startsWith("#X")) body.drop(2).toIntOrNull(16)
                    else body.drop(1).toIntOrNull()
                    code?.let { codePointToString(it) } ?: match.value
                }
            }
        }
    }

    private fun codePointToString(code: Int): String = when {
        code < 0 || code > 0x10FFFF -> ""
        code < 0x10000 -> code.toChar().toString()
        else -> {
            val shifted = code - 0x10000
            charArrayOf((0xD800 + (shifted shr 10)).toChar(), (0xDC00 + (shifted and 0x3FF)).toChar()).concatToString()
        }
    }

    private const val MAX_COLUMNS = 26
    private val RELATIONSHIP = Regex("<Relationship\\b[^>]*>")
    private val SHEET = Regex("<sheet\\b[^>]*>")
    private val SHARED_ITEM = Regex("<si>(.*?)</si>", RegexOption.DOT_MATCHES_ALL)
    private val TEXT_RUN = Regex("<t(?:\\s[^>]*)?>(.*?)</t>", RegexOption.DOT_MATCHES_ALL)
    private val ROW = Regex("<row\\b[^>]*>(.*?)</row>", RegexOption.DOT_MATCHES_ALL)
    private val CELL = Regex("<c\\b([^>]*?)(?:/>|>(.*?)</c>)", RegexOption.DOT_MATCHES_ALL)
    private val VALUE = Regex("<v>(.*?)</v>", RegexOption.DOT_MATCHES_ALL)
    private val ENTITY = Regex("&(#[xX]?[0-9a-fA-F]+|amp|lt|gt|quot|apos);")

    /** Central-directory index of a zip archive; entries inflate on demand. */
    private class ZipIndex private constructor(
        private val bytes: ByteArray,
        private val entries: Map<String, Entry>,
    ) {
        private class Entry(val method: Int, val compressedSize: Int, val size: Int, val localOffset: Int)

        fun text(name: String): String? = data(name)?.decodeToString()

        private fun data(name: String): ByteArray? {
            val entry = entries[name] ?: return null
            if (entry.size > MAX_ENTRY_BYTES || entry.localOffset + 30 > bytes.size) return null
            if (u32(bytes, entry.localOffset) != 0x04034b50L) return null
            val start = entry.localOffset + 30 + u16(bytes, entry.localOffset + 26) + u16(bytes, entry.localOffset + 28)
            val end = start + entry.compressedSize
            if (start < 0 || end > bytes.size || end < start) return null
            val raw = bytes.copyOfRange(start, end)
            return when (entry.method) {
                0 -> raw
                8 -> inflateRaw(raw, entry.size)
                else -> null
            }
        }

        companion object {
            fun of(bytes: ByteArray): ZipIndex? {
                if (bytes.size < 22) return null
                val minimum = (bytes.size - 22 - 0xFFFF).coerceAtLeast(0)
                var eocd = -1
                for (i in bytes.size - 22 downTo minimum) {
                    if (u32(bytes, i) == 0x06054b50L) { eocd = i; break }
                }
                if (eocd < 0) return null
                val count = u16(bytes, eocd + 10)
                var offset = u32(bytes, eocd + 16).toInt()
                val entries = HashMap<String, Entry>()
                repeat(count) {
                    if (offset < 0 || offset + 46 > bytes.size || u32(bytes, offset) != 0x02014b50L) return null
                    val method = u16(bytes, offset + 10)
                    val compressed = u32(bytes, offset + 20).toInt()
                    val size = u32(bytes, offset + 24).toInt()
                    val nameLength = u16(bytes, offset + 28)
                    val extraLength = u16(bytes, offset + 30)
                    val commentLength = u16(bytes, offset + 32)
                    val local = u32(bytes, offset + 42).toInt()
                    if (offset + 46 + nameLength > bytes.size) return null
                    val name = bytes.copyOfRange(offset + 46, offset + 46 + nameLength).decodeToString()
                    entries[name] = Entry(method, compressed, size, local)
                    offset += 46 + nameLength + extraLength + commentLength
                }
                return ZipIndex(bytes, entries)
            }

            private fun u16(b: ByteArray, i: Int): Int = (b[i].toInt() and 0xFF) or ((b[i + 1].toInt() and 0xFF) shl 8)
            private fun u32(b: ByteArray, i: Int): Long = (u16(b, i).toLong()) or (u16(b, i + 2).toLong() shl 16)
        }
    }
}
