package com.example.tafakkurai.flashcards.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tafakkurai.flashcards.FlashcardStore
import com.example.tafakkurai.flashcards.importing.ColumnRole
import com.example.tafakkurai.flashcards.importing.DelimitedText
import com.example.tafakkurai.flashcards.importing.DocumentPickResult
import com.example.tafakkurai.flashcards.importing.FlashcardSourceReader
import com.example.tafakkurai.flashcards.importing.ImportDraft
import com.example.tafakkurai.flashcards.importing.ImportSource
import com.example.tafakkurai.flashcards.importing.PdfOpenResult
import com.example.tafakkurai.flashcards.importing.PhotoPickResult
import com.example.tafakkurai.flashcards.importing.SpreadsheetIssue
import com.example.tafakkurai.flashcards.importing.SpreadsheetMapping
import com.example.tafakkurai.flashcards.importing.SpreadsheetPreview
import com.example.tafakkurai.flashcards.importing.SpreadsheetSheet
import com.example.tafakkurai.flashcards.importing.TextPairs
import com.example.tafakkurai.flashcards.importing.XlsxReader
import com.example.tafakkurai.flashcards.importing.highlightedPhrases
import com.example.tafakkurai.flashcards.importing.importKey
import kotlinx.coroutines.launch
import uz.tafakkur.core.feedback.SnackbarController

data class SheetStep(
    val fileName: String = "",
    val sheets: List<SpreadsheetSheet> = emptyList(),
    val sheetIndex: Int = 0,
    val roles: List<ColumnRole> = emptyList(),
    val hasHeader: Boolean = false,
    val preview: SpreadsheetPreview = SpreadsheetPreview(emptyList(), 0, 0),
    val issue: SpreadsheetIssue? = null,
) {
    val sheet: SpreadsheetSheet? get() = sheets.getOrNull(sheetIndex)
}

enum class StepStatus { WAITING, RUNNING, DONE, FAILED }

data class PdfStep(
    val fileName: String = "",
    val bytes: ByteArray? = null,
    val pageCount: Int = 0,
    val fromPage: Int = 1,
    val toPage: Int = 1,
    /** Read pages, find pairs, remove duplicates, prepare review. */
    val steps: List<StepStatus> = List(4) { StepStatus.WAITING },
    val foundCount: Int = 0,
)

data class PhraseRow(val text: String, val confidence: Float, val selected: Boolean)

data class ImageStep(
    val fileName: String = "",
    val scanned: Boolean = false,
    val phrases: List<PhraseRow> = emptyList(),
) {
    val selectedCount: Int get() = phrases.count { it.selected }
    val lowConfidenceCount: Int get() = phrases.count { it.confidence < LOW_CONFIDENCE }

    companion object {
        const val LOW_CONFIDENCE = 0.6f
    }
}

data class DraftRow(val key: Int, val front: String, val back: String, val note: String, val tags: List<String>, val selected: Boolean) {
    val complete: Boolean get() = front.isNotBlank() && back.isNotBlank()
}

/** Error key for refused camera access; the banner then offers system Settings. */
const val CAMERA_DENIED_KEY = "flashcards.import.camera.denied"

data class FlashcardImportState(
    val source: ImportSource? = null,
    val busy: Boolean = false,
    /** A localized message key with an optional file name argument. */
    val errorKey: String? = null,
    val errorArg: String = "",
    val sheet: SheetStep = SheetStep(),
    val pdf: PdfStep = PdfStep(),
    val image: ImageStep = ImageStep(),
    val drafts: List<DraftRow> = emptyList(),
    /** Cards saved by Create; non-null closes the wizard. */
    val created: Int? = null,
    val skipped: Int = 0,
) {
    /** Camera access was refused; only system Settings can change that. */
    val errorOpensSettings: Boolean get() = errorKey == CAMERA_DENIED_KEY

    val selectedComplete: Int get() = drafts.count { it.selected && it.complete }
    val selectedIncomplete: Int get() = drafts.count { it.selected && !it.complete }
    val edited: Boolean get() = drafts.isNotEmpty() || sheet.sheets.isNotEmpty() || pdf.bytes != null || image.scanned
}

sealed interface FlashcardImportEvent {
    data class Begin(val source: ImportSource) : FlashcardImportEvent
    data class Picked(val result: DocumentPickResult) : FlashcardImportEvent
    data class PickedImage(val bytes: ByteArray?) : FlashcardImportEvent
    data class PhotoPicked(val result: PhotoPickResult) : FlashcardImportEvent
    data class ChooseSheet(val index: Int) : FlashcardImportEvent
    data class CycleRole(val column: Int) : FlashcardImportEvent
    data class Header(val on: Boolean) : FlashcardImportEvent
    data object SheetToReview : FlashcardImportEvent
    data class PageRange(val from: Int, val to: Int) : FlashcardImportEvent
    data object ExtractPdf : FlashcardImportEvent
    data class TogglePhrase(val index: Int) : FlashcardImportEvent
    data object ToggleAllPhrases : FlashcardImportEvent
    data object PhrasesToReview : FlashcardImportEvent
    data class ToggleDraft(val key: Int) : FlashcardImportEvent
    data object ToggleAllDrafts : FlashcardImportEvent
    data object SwapSelected : FlashcardImportEvent
    data class TagSelected(val tag: String) : FlashcardImportEvent
    data class EditDraft(val key: Int, val front: String, val back: String) : FlashcardImportEvent
    data object Create : FlashcardImportEvent
    data object DismissError : FlashcardImportEvent
}

/** One import wizard. Nothing is saved until [FlashcardImportEvent.Create]. */
class FlashcardImportViewModel(
    private val deckId: String,
    private val store: FlashcardStore,
    private val reader: FlashcardSourceReader,
    private val feedback: SnackbarController? = null,
) : ViewModel() {

    var state by mutableStateOf(FlashcardImportState())
        private set

    val supportsPdf: Boolean get() = reader.supportsPdf
    val supportsImageText: Boolean get() = reader.supportsImageText

    fun onEvent(event: FlashcardImportEvent) {
        when (event) {
            is FlashcardImportEvent.Begin -> if (state.source != event.source || state.created != null) {
                state = FlashcardImportState(source = event.source)
            }
            is FlashcardImportEvent.Picked -> picked(event.result)
            is FlashcardImportEvent.PickedImage -> event.bytes?.let { scanImage("", it) }
            is FlashcardImportEvent.PhotoPicked -> photoPicked(event.result)
            is FlashcardImportEvent.ChooseSheet -> state.sheet.sheets.getOrNull(event.index)?.let { sheet ->
                val header = SpreadsheetMapping.looksLikeHeader(sheet)
                updateSheet(state.sheet.copy(sheetIndex = event.index, hasHeader = header, roles = SpreadsheetMapping.defaultRoles(sheet, header)))
            }
            is FlashcardImportEvent.CycleRole -> {
                val roles = state.sheet.roles.toMutableList()
                if (event.column in roles.indices) {
                    val next = roles[event.column].next()
                    // FRONT and BACK are unique: taking one moves the previous holder to SKIP.
                    if (next == ColumnRole.FRONT || next == ColumnRole.BACK) {
                        roles.indices.filter { roles[it] == next }.forEach { roles[it] = ColumnRole.SKIP }
                    }
                    roles[event.column] = next
                    updateSheet(state.sheet.copy(roles = roles))
                }
            }
            is FlashcardImportEvent.Header -> updateSheet(state.sheet.copy(hasHeader = event.on))
            FlashcardImportEvent.SheetToReview -> setDrafts(state.sheet.preview.drafts)
            is FlashcardImportEvent.PageRange -> {
                val count = state.pdf.pageCount.coerceAtLeast(1)
                val from = event.from.coerceIn(1, count)
                val to = event.to.coerceIn(from, count)
                state = state.copy(pdf = state.pdf.copy(fromPage = from, toPage = to))
            }
            FlashcardImportEvent.ExtractPdf -> extractPdf()
            is FlashcardImportEvent.TogglePhrase -> {
                val rows = state.image.phrases.mapIndexed { i, row -> if (i == event.index) row.copy(selected = !row.selected) else row }
                state = state.copy(image = state.image.copy(phrases = rows))
            }
            FlashcardImportEvent.ToggleAllPhrases -> {
                val all = state.image.phrases.all { it.selected }
                state = state.copy(image = state.image.copy(phrases = state.image.phrases.map { it.copy(selected = !all) }))
            }
            FlashcardImportEvent.PhrasesToReview ->
                setDrafts(state.image.phrases.filter { it.selected }.map { ImportDraft(it.text, "") })
            is FlashcardImportEvent.ToggleDraft -> editDrafts { row -> if (row.key == event.key) row.copy(selected = !row.selected) else row }
            FlashcardImportEvent.ToggleAllDrafts -> {
                val all = state.drafts.all { it.selected }
                editDrafts { it.copy(selected = !all) }
            }
            FlashcardImportEvent.SwapSelected -> editDrafts { if (it.selected) it.copy(front = it.back, back = it.front) else it }
            is FlashcardImportEvent.TagSelected -> {
                val tag = event.tag.trim().replace(",", " ").replace(":", " ").take(40)
                if (tag.isNotEmpty()) editDrafts { if (it.selected && tag !in it.tags) it.copy(tags = it.tags + tag) else it }
            }
            is FlashcardImportEvent.EditDraft -> editDrafts {
                if (it.key == event.key) it.copy(front = event.front.take(160), back = event.back.take(600)) else it
            }
            FlashcardImportEvent.Create -> create()
            FlashcardImportEvent.DismissError -> state = state.copy(errorKey = null, errorArg = "")
        }
    }

    private fun picked(result: DocumentPickResult) {
        when (result) {
            DocumentPickResult.Cancelled -> Unit
            DocumentPickResult.Failed -> fail("flashcards.import.error.read")
            is DocumentPickResult.TooLarge -> fail("flashcards.import.error.too_large", result.name)
            is DocumentPickResult.Picked -> when (state.source) {
                ImportSource.SPREADSHEET -> openSpreadsheet(result.name, result.bytes)
                ImportSource.PDF -> openPdf(result.name, result.bytes)
                ImportSource.IMAGE -> scanImage(result.name, result.bytes)
                null -> Unit
            }
        }
    }

    private fun photoPicked(result: PhotoPickResult) {
        when (result) {
            PhotoPickResult.Cancelled -> Unit
            PhotoPickResult.Failed -> fail("flashcards.import.error.read")
            is PhotoPickResult.TooLarge -> fail("flashcards.import.error.too_large", result.name)
            is PhotoPickResult.Picked -> scanImage(result.name, result.bytes)
            PhotoPickResult.CameraDenied -> fail(CAMERA_DENIED_KEY)
            PhotoPickResult.CameraUnavailable -> fail("flashcards.import.camera.unavailable")
        }
    }

    private fun openSpreadsheet(name: String, bytes: ByteArray) {
        val isXlsx = name.endsWith(".xlsx", ignoreCase = true) ||
            (bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte())
        val sheets = if (isXlsx) {
            when (val read = XlsxReader.read(bytes)) {
                is XlsxReader.Result.Ok -> read.sheets
                XlsxReader.Result.Protected -> return fail("flashcards.import.error.protected", name)
                XlsxReader.Result.Unreadable -> return fail("flashcards.import.error.unreadable", name)
            }
        } else if (bytes.size >= 2 && bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte()) {
            return fail("flashcards.import.error.protected", name)
        } else {
            listOf(SpreadsheetSheet(name.substringBeforeLast('.'), DelimitedText.parse(DelimitedText.decode(bytes))))
        }
        val usable = sheets.filter { it.rows.isNotEmpty() }
        if (usable.isEmpty()) return fail("flashcards.import.error.empty", name)
        val first = usable.first()
        val header = SpreadsheetMapping.looksLikeHeader(first)
        state = state.copy(errorKey = null)
        updateSheet(SheetStep(name, usable, 0, SpreadsheetMapping.defaultRoles(first, header), header))
    }

    private fun updateSheet(step: SheetStep) {
        val sheet = step.sheet
        val next = if (sheet == null) step else step.copy(
            preview = SpreadsheetMapping.preview(sheet, step.roles, step.hasHeader),
            issue = SpreadsheetMapping.issue(sheet, step.roles, step.hasHeader),
        )
        state = state.copy(sheet = next)
    }

    private fun openPdf(name: String, bytes: ByteArray) {
        state = state.copy(busy = true, errorKey = null)
        viewModelScope.launch {
            when (val opened = reader.openPdf(bytes)) {
                is PdfOpenResult.Ok -> state = state.copy(
                    busy = false,
                    pdf = PdfStep(name, bytes, opened.pageCount, 1, opened.pageCount.coerceAtMost(DEFAULT_PAGE_SPAN)),
                )
                PdfOpenResult.Protected -> fail("flashcards.import.error.protected", name)
                PdfOpenResult.Unreadable -> fail("flashcards.import.error.unreadable", name)
            }
        }
    }

    private fun extractPdf() {
        val pdf = state.pdf
        val bytes = pdf.bytes ?: return
        fun mark(i: Int, status: StepStatus) {
            state = state.copy(pdf = state.pdf.copy(steps = state.pdf.steps.mapIndexed { j, s -> if (j == i) status else s }))
        }
        state = state.copy(busy = true, drafts = emptyList(), pdf = pdf.copy(steps = List(4) { StepStatus.WAITING }, foundCount = 0))
        viewModelScope.launch {
            mark(0, StepStatus.RUNNING)
            val pages = reader.pdfText(bytes, pdf.fromPage..pdf.toPage)
            if (pages == null) {
                mark(0, StepStatus.FAILED)
                return@launch fail("flashcards.import.error.unreadable", pdf.fileName)
            }
            mark(0, StepStatus.DONE)
            mark(1, StepStatus.RUNNING)
            val found = pages.flatMap { TextPairs.extract(it) }
            mark(1, StepStatus.DONE)
            mark(2, StepStatus.RUNNING)
            val seen = hashSetOf<String>()
            val unique = found.filter { seen.add(importKey(it.front)) }
            mark(2, StepStatus.DONE)
            mark(3, StepStatus.RUNNING)
            if (unique.isEmpty()) {
                mark(3, StepStatus.FAILED)
                state = state.copy(busy = false, errorKey = "flashcards.import.pdf.none", errorArg = "")
                return@launch
            }
            setDrafts(unique)
            state = state.copy(busy = false, pdf = state.pdf.copy(foundCount = unique.size))
            mark(3, StepStatus.DONE)
        }
    }

    private fun scanImage(name: String, bytes: ByteArray) {
        state = state.copy(busy = true, errorKey = null, image = ImageStep(fileName = name))
        viewModelScope.launch {
            val words = reader.scanWords(bytes)
            if (words == null) return@launch fail("flashcards.import.error.image", name)
            val phrases = highlightedPhrases(words).map { PhraseRow(it.text, it.confidence, selected = true) }
            state = state.copy(busy = false, image = ImageStep(name, scanned = true, phrases = phrases))
        }
    }

    private fun setDrafts(drafts: List<ImportDraft>) {
        state = state.copy(
            drafts = drafts.mapIndexed { i, d -> DraftRow(i, d.front, d.back, d.note, d.tags, selected = true) },
            created = null,
        )
    }

    private fun editDrafts(transform: (DraftRow) -> DraftRow) {
        state = state.copy(drafts = state.drafts.map(transform))
    }

    private fun create() {
        val s = state
        val source = s.source ?: return
        val chosen = s.drafts.filter { it.selected && it.complete }
            .map { ImportDraft(it.front, it.back, it.note, it.tags) }
        if (chosen.isEmpty()) return
        val subjectId = store.deckById(deckId)?.subjectId ?: return fail("flashcards.error.save")
        val title = when (source) {
            ImportSource.SPREADSHEET -> s.sheet.fileName
            ImportSource.PDF -> s.pdf.fileName
            ImportSource.IMAGE -> s.image.fileName
        }
        val result = store.importIntoDeck(deckId, subjectId, chosen, title, source)
        if (result == null) {
            fail("flashcards.error.save")
            return
        }
        feedback?.success("flashcards.import.created_toast")
        state = s.copy(created = result.added, skipped = result.skipped)
    }

    private fun fail(key: String, arg: String = "") {
        state = state.copy(busy = false, errorKey = key, errorArg = arg)
    }

    private companion object {
        const val DEFAULT_PAGE_SPAN = 10
    }
}
