package com.example.tafakkurai.flashcards.importing

/** What a spreadsheet column becomes on the card. */
enum class ColumnRole { FRONT, BACK, NOTES, TAG, SKIP;
    fun next(): ColumnRole = entries[(ordinal + 1) % entries.size]
}

data class SpreadsheetSheet(val name: String, val rows: List<List<String>>) {
    val columnCount: Int get() = rows.maxOfOrNull { it.size } ?: 0
}

data class SpreadsheetPreview(
    val drafts: List<ImportDraft>,
    /** Rows dropped because the front or back cell was empty. */
    val incompleteRows: Int,
    /** Rows dropped because the same front appeared earlier in the file. */
    val duplicateRows: Int,
)

sealed interface SpreadsheetIssue {
    data object MissingFront : SpreadsheetIssue
    data object MissingBack : SpreadsheetIssue
    data object NoRows : SpreadsheetIssue
}

object SpreadsheetMapping {
    private val FRONT_HEADERS = setOf("front", "word", "term", "question", "savol", "soʻz", "so'z", "слово", "вопрос", "термин", "сўз")
    private val BACK_HEADERS = setOf("back", "meaning", "definition", "answer", "translation", "maʼno", "ma'no", "javob", "tarjima", "значение", "ответ", "перевод", "маъно")
    private val NOTE_HEADERS = setOf("note", "notes", "example", "izoh", "misol", "заметка", "пример", "изоҳ")
    private val TAG_HEADERS = setOf("tag", "tags", "teg", "тег", "теги")

    /** True when the first row reads like column names rather than a card. */
    fun looksLikeHeader(sheet: SpreadsheetSheet): Boolean =
        sheet.rows.firstOrNull()?.any { headerRole(it) != null } == true

    fun defaultRoles(sheet: SpreadsheetSheet, hasHeader: Boolean): List<ColumnRole> {
        val count = sheet.columnCount
        if (hasHeader) {
            val header = sheet.rows.firstOrNull().orEmpty()
            val guessed = (0 until count).map { headerRole(header.getOrElse(it) { "" }) }
            if (ColumnRole.FRONT in guessed && ColumnRole.BACK in guessed) {
                return guessed.map { it ?: ColumnRole.SKIP }
            }
        }
        return (0 until count).map { index ->
            when (index) {
                0 -> ColumnRole.FRONT
                1 -> ColumnRole.BACK
                else -> ColumnRole.SKIP
            }
        }
    }

    fun issue(sheet: SpreadsheetSheet, roles: List<ColumnRole>, hasHeader: Boolean): SpreadsheetIssue? = when {
        ColumnRole.FRONT !in roles -> SpreadsheetIssue.MissingFront
        ColumnRole.BACK !in roles -> SpreadsheetIssue.MissingBack
        sheet.rows.size <= (if (hasHeader) 1 else 0) -> SpreadsheetIssue.NoRows
        else -> null
    }

    fun preview(sheet: SpreadsheetSheet, roles: List<ColumnRole>, hasHeader: Boolean): SpreadsheetPreview {
        val frontColumn = roles.indexOf(ColumnRole.FRONT)
        val backColumn = roles.indexOf(ColumnRole.BACK)
        if (frontColumn < 0 || backColumn < 0) return SpreadsheetPreview(emptyList(), 0, 0)
        val noteColumns = roles.indices.filter { roles[it] == ColumnRole.NOTES }
        val tagColumns = roles.indices.filter { roles[it] == ColumnRole.TAG }
        val seen = hashSetOf<String>()
        val drafts = mutableListOf<ImportDraft>()
        var incomplete = 0
        var duplicate = 0
        sheet.rows.drop(if (hasHeader) 1 else 0).take(MAX_IMPORT_ROWS).forEach { row ->
            val front = row.getOrElse(frontColumn) { "" }.trim().take(MAX_IMPORT_FRONT)
            val back = row.getOrElse(backColumn) { "" }.trim().take(MAX_IMPORT_BACK)
            if (front.isEmpty() || back.isEmpty()) {
                incomplete++
                return@forEach
            }
            if (!seen.add(importKey(front))) {
                duplicate++
                return@forEach
            }
            val note = noteColumns.map { row.getOrElse(it) { "" }.trim() }.filter { it.isNotEmpty() }
                .joinToString("\n").take(MAX_IMPORT_NOTE)
            val tags = tagColumns.flatMap { row.getOrElse(it) { "" }.split(',', ';') }
                .map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            drafts += ImportDraft(front, back, note, tags)
        }
        return SpreadsheetPreview(drafts, incomplete, duplicate)
    }

    private fun headerRole(cell: String): ColumnRole? {
        val key = cell.trim().lowercase()
        return when (key) {
            in FRONT_HEADERS -> ColumnRole.FRONT
            in BACK_HEADERS -> ColumnRole.BACK
            in NOTE_HEADERS -> ColumnRole.NOTES
            in TAG_HEADERS -> ColumnRole.TAG
            else -> null
        }
    }
}
