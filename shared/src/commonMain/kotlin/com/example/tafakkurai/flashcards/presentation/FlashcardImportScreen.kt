package com.example.tafakkurai.flashcards.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tafakkurai.flashcards.importing.ColumnRole
import com.example.tafakkurai.flashcards.importing.DocumentKind
import com.example.tafakkurai.flashcards.importing.ImportSource
import com.example.tafakkurai.flashcards.importing.SpreadsheetIssue
import com.example.tafakkurai.flashcards.importing.platformFlashcardSourceReader
import com.example.tafakkurai.flashcards.importing.rememberDocumentPicker
import com.example.tafakkurai.flashcards.importing.rememberPhotoSource
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.Fonts
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.pressScale
import com.example.tafakkurai.ui.soft
import com.example.tafakkurai.ui.components.PlatformNestedBackHandler
import com.example.tafakkurai.ui.components.TfBottomSheet
import com.example.tafakkurai.ui.components.TfConfirmationDialog
import com.example.tafakkurai.ui.components.TfPlainButton
import com.example.tafakkurai.ui.components.TfPrimaryButton
import com.example.tafakkurai.ui.components.TfSecondaryButton
import com.example.tafakkurai.ui.components.TfSettingsToggleRow
import com.example.tafakkurai.ui.components.TfTextField
import org.koin.mp.KoinPlatform.getKoin

/** The wizard pages; each source walks a subset of them in order. */
private enum class ImportPage { CHOOSE, MAP, PAGES, PROCESS, HIGHLIGHTS, REVIEW, DONE }

private fun pagesFor(source: ImportSource): List<ImportPage> = when (source) {
    ImportSource.SPREADSHEET -> listOf(ImportPage.CHOOSE, ImportPage.MAP, ImportPage.REVIEW)
    ImportSource.PDF -> listOf(ImportPage.CHOOSE, ImportPage.PAGES, ImportPage.PROCESS, ImportPage.REVIEW)
    ImportSource.IMAGE -> listOf(ImportPage.CHOOSE, ImportPage.HIGHLIGHTS, ImportPage.REVIEW)
}

@Composable
fun FlashcardImportScreen(deckId: String, source: ImportSource, sessionKey: Int, onClose: () -> Unit) {
    val vm: FlashcardImportViewModel = viewModel(key = "fc-import:$sessionKey:$deckId:${source.name}") {
        FlashcardImportViewModel(deckId, getKoin().get(), platformFlashcardSourceReader(), getKoin().getOrNull())
    }
    LaunchedEffect(source) { vm.onEvent(FlashcardImportEvent.Begin(source)) }
    val s = vm.state
    val pages = pagesFor(source)
    var pageIndex by rememberSaveable { mutableIntStateOf(0) }
    var confirmCancel by rememberSaveable { mutableStateOf(false) }
    val page = if (s.created != null) ImportPage.DONE else pages[pageIndex.coerceIn(pages.indices)]
    fun advance() { if (pageIndex < pages.lastIndex) pageIndex++ }
    fun cancel() { if (s.edited && s.created == null) confirmCancel = true else onClose() }
    fun back() { if (pageIndex > 0 && page != ImportPage.DONE && !s.busy) pageIndex-- else cancel() }

    PlatformNestedBackHandler(enabled = pageIndex > 0 && page != ImportPage.DONE) { back() }

    // Advance when a step's work lands.
    LaunchedEffect(s.sheet.sheets, s.pdf.bytes, s.image.scanned) {
        if (page != ImportPage.CHOOSE) return@LaunchedEffect
        val ready = when (source) {
            ImportSource.SPREADSHEET -> s.sheet.sheets.isNotEmpty()
            ImportSource.PDF -> s.pdf.bytes != null
            ImportSource.IMAGE -> s.image.scanned
        }
        if (ready) advance()
    }
    LaunchedEffect(s.pdf.foundCount) { if (page == ImportPage.PROCESS && s.pdf.foundCount > 0) advance() }

    val kind = when (source) {
        ImportSource.SPREADSHEET -> DocumentKind.SPREADSHEET
        ImportSource.PDF -> DocumentKind.PDF
        ImportSource.IMAGE -> DocumentKind.IMAGE
    }
    val pickFile = rememberDocumentPicker(kind) { vm.onEvent(FlashcardImportEvent.Picked(it)) }
    // Photos can come from the camera, the photo library, or Files.
    val photos = rememberPhotoSource { vm.onEvent(FlashcardImportEvent.PhotoPicked(it)) }
    var photoChooser by rememberSaveable { mutableStateOf(false) }
    val pick: () -> Unit = if (source == ImportSource.IMAGE) ({ photoChooser = true }) else pickFile
    val title = tr("flashcards.import.${source.name.lowercase()}.title")
    val c = LocalTf.current

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (page != ImportPage.DONE) WizardHeader(title, pageIndex + 1, pages.size, ::back, ::cancel)
            val step = pageIndex + 1
            when (page) {
                ImportPage.CHOOSE -> ChoosePage(source, step, pages.size, s.busy, pick)
                ImportPage.MAP -> MapPage(s, vm::onEvent, step, pages.size) { vm.onEvent(FlashcardImportEvent.SheetToReview); advance() }
                ImportPage.PAGES -> PagesPage(s, vm::onEvent, step, pages.size) { advance(); vm.onEvent(FlashcardImportEvent.ExtractPdf) }
                ImportPage.PROCESS -> ProcessPage(s, step, pages.size) { vm.onEvent(FlashcardImportEvent.ExtractPdf) }
                ImportPage.HIGHLIGHTS -> HighlightsPage(s, vm::onEvent, step, pages.size) { vm.onEvent(FlashcardImportEvent.PhrasesToReview); advance() }
                ImportPage.REVIEW -> ReviewPage(s, vm::onEvent, step, pages.size)
                ImportPage.DONE -> DonePage(s.created ?: 0, s.skipped, onClose)
            }
        }
        s.errorKey?.let { key ->
            val settings = if (s.errorOpensSettings) {
                tr("flashcards.import.camera.open_settings") to { if (photos.openSettings()) vm.onEvent(FlashcardImportEvent.DismissError) }
            } else null
            ErrorBanner(tr(key, s.errorArg), Modifier.align(Alignment.BottomCenter), settings) { vm.onEvent(FlashcardImportEvent.DismissError) }
        }
        TfBottomSheet(visible = photoChooser, onDismiss = { photoChooser = false }, dismissLabel = tr("common.close")) {
            TfText(tr("flashcards.import.image.source_title"), color = c.fg, size = 20f, weight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            if (photos.cameraAvailable) {
                FcActionRow("camera", tr("flashcards.import.image.source_camera"), { photoChooser = false; photos.openCamera() }, tint = c.gold)
            }
            FcActionRow("image", tr("flashcards.import.image.source_gallery"), { photoChooser = false; photos.openGallery() }, tint = c.green)
            FcActionRow("fileText", tr("flashcards.import.image.source_files"), { photoChooser = false; pickFile() }, tint = c.purple)
            TfSecondaryButton(tr("common.cancel"), { photoChooser = false }, Modifier.fillMaxWidth().padding(top = 8.dp))
        }
    }
    if (confirmCancel) {
        TfConfirmationDialog(
            title = tr("flashcards.import.cancel_title"),
            message = tr("flashcards.import.cancel_message"),
            confirmLabel = tr("flashcards.import.cancel_confirm"),
            cancelLabel = tr("flashcards.import.keep_editing"),
            onConfirm = { confirmCancel = false; onClose() },
            onCancel = { confirmCancel = false },
            destructive = true,
        )
    }
}

@Composable
private fun ErrorBanner(text: String, modifier: Modifier, action: Pair<String, () -> Unit>?, onDismiss: () -> Unit) {
    val c = LocalTf.current
    val close = tr("common.close")
    Row(
        modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(18.dp)).background(c.card2)
            .border(1.dp, c.danger.soft(0.5f), RoundedCornerShape(18.dp)).padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TfIcon("zap", size = 16, color = c.danger)
        TfText(text, color = c.fg, size = 13f, lineHeight = 1.35f, modifier = Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 8.dp))
        action?.let { (label, onAction) -> TfPlainButton(label, onAction) }
        Box(
            Modifier.size(44.dp).then(pressScale(onDismiss, 0.9f)).semantics { role = Role.Button; contentDescription = close },
            contentAlignment = Alignment.Center,
        ) { TfIcon("x", size = 16, color = c.fg2) }
    }
}

@Composable
private fun PageScaffold(
    step: Int,
    steps: Int,
    title: String,
    detail: String?,
    primary: String?,
    primaryEnabled: Boolean = true,
    onPrimary: () -> Unit = {},
    footerNote: String? = null,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScrollIfNeeded().padding(top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            WizardTitle(step, steps, title, detail)
            content()
        }
        if (primary != null) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                footerNote?.let { TfText(it, color = LocalTf.current.fg3, size = 12f, align = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
                TfPrimaryButton(primary, onPrimary, Modifier.fillMaxWidth(), enabled = primaryEnabled)
            }
        }
    }
}

@Composable
private fun Modifier.verticalScrollIfNeeded(): Modifier = verticalScroll(rememberScrollState())

// ── Choose ───────────────────────────────────────────────────────────────────

@Composable
private fun ChoosePage(source: ImportSource, step: Int, steps: Int, busy: Boolean, pick: () -> Unit) {
    val c = LocalTf.current
    val key = source.name.lowercase()
    PageScaffold(
        step, steps, tr("flashcards.import.$key.choose_title"), tr("flashcards.import.$key.choose_detail"),
        primary = tr(
            when {
                busy -> "flashcards.import.reading"
                source == ImportSource.IMAGE -> "flashcards.import.image.add_photo"
                else -> "flashcards.import.choose_file"
            },
        ),
        primaryEnabled = !busy, onPrimary = pick,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(22.dp)).background(c.bg1)
                .then(if (busy) Modifier else pressScale(pick, 0.985f))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val icon = when (source) {
                ImportSource.SPREADSHEET -> "list"
                ImportSource.PDF -> "fileText"
                ImportSource.IMAGE -> "camera"
            }
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(22.dp)).background(c.accent.soft(0.14f)), contentAlignment = Alignment.Center) {
                TfIcon(icon, size = 28, color = c.accent)
            }
            TfText(tr("flashcards.import.$key.formats"), color = c.fg2, size = 13f, align = TextAlign.Center, lineHeight = 1.4f)
        }
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (1..3).forEach { i ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                    TfIcon("check", size = 14, color = c.green, modifier = Modifier.padding(top = 2.dp))
                    TfText(tr("flashcards.import.$key.tip$i"), color = c.fg2, size = 13f, lineHeight = 1.4f)
                }
            }
        }
    }
}

// ── Spreadsheet mapping ──────────────────────────────────────────────────────

@Composable
private fun MapPage(s: FlashcardImportState, onEvent: (FlashcardImportEvent) -> Unit, step: Int, steps: Int, onNext: () -> Unit) {
    val c = LocalTf.current
    val sheet = s.sheet
    val current = sheet.sheet ?: return
    val issueText = when (sheet.issue) {
        SpreadsheetIssue.MissingFront -> tr("flashcards.import.map.missing_front")
        SpreadsheetIssue.MissingBack -> tr("flashcards.import.map.missing_back")
        SpreadsheetIssue.NoRows -> tr("flashcards.import.map.no_rows")
        null -> null
    }
    val preview = sheet.preview
    val skippedNote = if (preview.incompleteRows + preview.duplicateRows > 0)
        tr("flashcards.import.map.skipped", preview.incompleteRows, preview.duplicateRows) else null
    PageScaffold(
        step, steps, tr("flashcards.import.map.title"), tr("flashcards.import.map.detail", sheet.fileName),
        primary = tr("flashcards.import.map.next", preview.drafts.size),
        primaryEnabled = sheet.issue == null && preview.drafts.isNotEmpty(), onPrimary = onNext,
        footerNote = skippedNote,
    ) {
        if (sheet.sheets.size > 1) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                sheet.sheets.forEachIndexed { i, sh -> FcChip(sh.name, i == sheet.sheetIndex, { onEvent(FlashcardImportEvent.ChooseSheet(i)) }) }
            }
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            TfSettingsToggleRow(tr("flashcards.import.map.header"), tr("flashcards.import.map.header_detail"), sheet.hasHeader, { onEvent(FlashcardImportEvent.Header(it)) })
        }
        FcSectionLabel(tr("flashcards.import.map.columns"))
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(current.columnCount.coerceAtMost(12)) { col ->
                val columnRole = sheet.roles.getOrElse(col) { ColumnRole.SKIP }
                val sample = current.rows.drop(if (sheet.hasHeader) 1 else 0).firstNotNullOfOrNull { it.getOrNull(col)?.takeIf(String::isNotBlank) }.orEmpty()
                val heading = if (sheet.hasHeader) current.rows.firstOrNull()?.getOrNull(col).orEmpty() else ""
                val name = heading.ifBlank { tr("flashcards.import.map.column", columnLetter(col)) }
                val roleLabel = tr("flashcards.import.role.${columnRole.name.lowercase()}")
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.card)
                        .then(pressScale({ onEvent(FlashcardImportEvent.CycleRole(col)) }, 0.985f))
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "$name. $sample"
                            stateDescription = roleLabel
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        TfText(name, color = c.fg, size = 15f, weight = FontWeight.Medium, maxLines = 1)
                        if (sample.isNotBlank()) TfText(sample, color = c.fg3, size = 13f, maxLines = 1)
                    }
                    val tint = roleColor(columnRole)
                    Box(Modifier.clip(RoundedCornerShape(14.dp)).background(tint.soft(0.14f)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                        TfText(roleLabel, color = tint, size = 13f, weight = FontWeight.SemiBold)
                    }
                }
            }
            TfText(tr("flashcards.import.map.tap_hint"), color = c.fg4, size = 12f)
        }
        issueText?.let {
            TfText(it, color = c.danger, size = 13f, modifier = Modifier.padding(horizontal = 20.dp))
        }
        if (preview.drafts.isNotEmpty()) {
            FcSectionLabel(tr("flashcards.import.map.preview"))
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                preview.drafts.take(3).forEach { d ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.card2).padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TfText(d.front, color = c.fg, size = 13f, weight = FontWeight.Medium, maxLines = 2, modifier = Modifier.weight(1f))
                        TfText(d.back, color = c.fg2, size = 13f, maxLines = 2, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun roleColor(role: ColumnRole) = LocalTf.current.let { c ->
    when (role) {
        ColumnRole.FRONT -> c.accent
        ColumnRole.BACK -> c.green
        ColumnRole.NOTES -> c.purple
        ColumnRole.TAG -> c.gold
        ColumnRole.SKIP -> c.fg3
    }
}

private fun columnLetter(index: Int): String {
    var n = index
    var out = ""
    do {
        out = ('A' + n % 26) + out
        n = n / 26 - 1
    } while (n >= 0)
    return out
}

// ── PDF ──────────────────────────────────────────────────────────────────────

@Composable
private fun PagesPage(s: FlashcardImportState, onEvent: (FlashcardImportEvent) -> Unit, step: Int, steps: Int, onNext: () -> Unit) {
    val c = LocalTf.current
    val pdf = s.pdf
    PageScaffold(
        step, steps, tr("flashcards.import.pdf.pages_title"), tr("flashcards.import.pdf.pages_detail", pdf.fileName, pdf.pageCount),
        primary = tr("flashcards.import.pdf.extract"), onPrimary = onNext,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(22.dp)).background(c.card)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PageStepper(tr("flashcards.import.pdf.from"), pdf.fromPage, { onEvent(FlashcardImportEvent.PageRange(it, pdf.toPage.coerceAtLeast(it))) })
            PageStepper(tr("flashcards.import.pdf.to"), pdf.toPage, { onEvent(FlashcardImportEvent.PageRange(pdf.fromPage, it)) })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FcChip(tr("flashcards.import.pdf.all_pages"), pdf.fromPage == 1 && pdf.toPage == pdf.pageCount, { onEvent(FlashcardImportEvent.PageRange(1, pdf.pageCount)) })
            }
        }
        TfText(tr("flashcards.import.pdf.pairs_hint"), color = c.fg3, size = 13f, lineHeight = 1.4f, modifier = Modifier.padding(horizontal = 20.dp))
    }
}

@Composable
private fun PageStepper(label: String, value: Int, onChange: (Int) -> Unit) {
    val c = LocalTf.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TfText(label, color = c.fg, size = 15f, weight = FontWeight.Medium, modifier = Modifier.weight(1f))
        com.example.tafakkurai.ui.components.TfIconButton("chevronLeft", tr("flashcards.import.pdf.previous_page"), { onChange(value - 1) })
        TfText("$value", color = c.fg, size = 17f, weight = FontWeight.Bold, family = Fonts.mono, align = TextAlign.Center, modifier = Modifier.width(48.dp))
        com.example.tafakkurai.ui.components.TfIconButton("chevronRight", tr("flashcards.import.pdf.next_page"), { onChange(value + 1) })
    }
}

@Composable
private fun ProcessPage(s: FlashcardImportState, step: Int, steps: Int, onRetry: () -> Unit) {
    val c = LocalTf.current
    val failed = s.pdf.steps.any { it == StepStatus.FAILED }
    PageScaffold(
        step, steps, tr("flashcards.import.pdf.process_title"), tr("flashcards.import.pdf.process_detail", s.pdf.fromPage, s.pdf.toPage),
        primary = if (failed && !s.busy) tr("common.retry") else null, onPrimary = onRetry,
    ) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            s.pdf.steps.forEachIndexed { i, status ->
                val label = tr("flashcards.import.pdf.step$i")
                val statusText = tr("flashcards.import.status.${status.name.lowercase()}")
                val (icon, tint) = when (status) {
                    StepStatus.WAITING -> "circle" to c.fg4
                    StepStatus.RUNNING -> "clock" to c.accent
                    StepStatus.DONE -> "checkCircle" to c.green
                    StepStatus.FAILED -> "x" to c.danger
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.card).padding(12.dp)
                        .semantics(mergeDescendants = true) { stateDescription = statusText },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TfIcon(icon, size = 18, color = tint)
                    TfText(label, color = if (status == StepStatus.WAITING) c.fg3 else c.fg, size = 15f)
                }
            }
        }
    }
}

// ── Photo highlights ─────────────────────────────────────────────────────────

@Composable
private fun HighlightsPage(s: FlashcardImportState, onEvent: (FlashcardImportEvent) -> Unit, step: Int, steps: Int, onNext: () -> Unit) {
    val c = LocalTf.current
    val image = s.image
    PageScaffold(
        step, steps, tr("flashcards.import.image.highlights_title"),
        tr(if (image.phrases.isEmpty()) "flashcards.import.image.none" else "flashcards.import.image.highlights_detail", image.phrases.size),
        primary = tr("flashcards.import.image.next", image.selectedCount),
        primaryEnabled = image.selectedCount > 0, onPrimary = onNext,
        footerNote = if (image.lowConfidenceCount > 0) tr("flashcards.import.image.low_confidence", image.lowConfidenceCount) else null,
    ) {
        if (image.phrases.isNotEmpty()) {
            Row(Modifier.padding(horizontal = 16.dp)) {
                FcChip(tr(if (image.phrases.all { it.selected }) "flashcards.import.select_none" else "flashcards.import.select_all"), false, { onEvent(FlashcardImportEvent.ToggleAllPhrases) })
            }
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            image.phrases.forEachIndexed { i, row ->
                val unsure = row.confidence < ImageStep.LOW_CONFIDENCE
                SelectRow(row.selected, { onEvent(FlashcardImportEvent.TogglePhrase(i)) }) {
                    Column(Modifier.weight(1f)) {
                        TfText(row.text, color = c.fg, size = 15f, maxLines = 2)
                        if (unsure) TfText(tr("flashcards.import.image.check_spelling"), color = c.warn, size = 12f)
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectRow(selected: Boolean, onToggle: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val c = LocalTf.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.card)
            .border(1.dp, if (selected) c.accent.soft(0.4f) else c.hair, RoundedCornerShape(18.dp))
            .then(pressScale(onToggle, 0.985f))
            .semantics(mergeDescendants = true) {
                role = Role.Checkbox
                toggleableState = ToggleableState(selected)
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CheckBox(selected)
        content()
    }
}

@Composable
private fun CheckBox(checked: Boolean) {
    val c = LocalTf.current
    Box(
        Modifier.size(22.dp).clip(RoundedCornerShape(14.dp)).background(if (checked) c.accent else c.card3)
            .border(1.dp, if (checked) c.accent else c.line, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) { if (checked) TfIcon("check", size = 14, color = c.bg0) }
}

// ── Review ───────────────────────────────────────────────────────────────────

@Composable
private fun ReviewPage(s: FlashcardImportState, onEvent: (FlashcardImportEvent) -> Unit, step: Int, steps: Int) {
    val c = LocalTf.current
    var tagSheet by rememberSaveable { mutableStateOf(false) }
    var tag by rememberSaveable { mutableStateOf("") }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth().imePadding(), contentPadding = PaddingValues(top = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "title") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        WizardTitle(step, steps, tr("flashcards.import.review.title"), tr("flashcards.import.review.detail", s.drafts.size))
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FcChip(tr(if (s.drafts.all { it.selected }) "flashcards.import.select_none" else "flashcards.import.select_all"), false, { onEvent(FlashcardImportEvent.ToggleAllDrafts) })
                            FcChip(tr("flashcards.import.review.swap"), false, { onEvent(FlashcardImportEvent.SwapSelected) })
                            FcChip(tr("flashcards.import.review.tag"), false, { tagSheet = true })
                        }
                    }
                }
                items(s.drafts, key = { it.key }) { row ->
                    DraftEditor(row, onEvent)
                }
            }
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (s.selectedIncomplete > 0) {
                    TfText(tr("flashcards.import.review.incomplete", s.selectedIncomplete), color = c.warn, size = 12f, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                TfPrimaryButton(
                    tr("flashcards.import.review.create", s.selectedComplete),
                    { onEvent(FlashcardImportEvent.Create) }, Modifier.fillMaxWidth(),
                    enabled = s.selectedComplete > 0 && !s.busy,
                )
            }
        }
        TfBottomSheet(visible = tagSheet, onDismiss = { tagSheet = false }, dismissLabel = tr("common.close")) {
            TfText(tr("flashcards.import.review.tag_title"), color = c.fg, size = 17f, weight = FontWeight.Bold, modifier = Modifier.padding(4.dp))
            TfTextField(tag, { tag = it }, tr("flashcards.import.review.tag_placeholder"), onImeAction = {
                onEvent(FlashcardImportEvent.TagSelected(tag)); tag = ""; tagSheet = false
            })
            TfPrimaryButton(tr("flashcards.import.review.tag_apply"), {
                onEvent(FlashcardImportEvent.TagSelected(tag)); tag = ""; tagSheet = false
            }, Modifier.fillMaxWidth().padding(top = 8.dp), enabled = tag.isNotBlank())
        }
    }
}

@Composable
private fun DraftEditor(row: DraftRow, onEvent: (FlashcardImportEvent) -> Unit) {
    val c = LocalTf.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(18.dp)).background(c.card)
            .border(1.dp, if (row.selected && !row.complete) c.warn.soft(0.5f) else c.hair, RoundedCornerShape(18.dp))
            .padding(8.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val label = tr(if (row.selected) "flashcards.import.review.deselect" else "flashcards.import.review.select", row.front)
        Box(
            Modifier.size(44.dp).then(pressScale({ onEvent(FlashcardImportEvent.ToggleDraft(row.key)) }, 0.9f))
                .semantics { role = Role.Checkbox; toggleableState = ToggleableState(row.selected); contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { CheckBox(row.selected) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TfTextField(row.front, { onEvent(FlashcardImportEvent.EditDraft(row.key, it, row.back)) }, tr("flashcards.card.front"))
            TfTextField(row.back, { onEvent(FlashcardImportEvent.EditDraft(row.key, row.front, it)) }, tr("flashcards.card.back"), singleLine = false)
            if (row.tags.isNotEmpty()) {
                TfText(row.tags.filterNot { ':' in it }.joinToString(" · "), color = c.fg3, size = 11f, family = Fonts.mono, maxLines = 1)
            }
        }
    }
}

// ── Done ─────────────────────────────────────────────────────────────────────

@Composable
private fun DonePage(created: Int, skipped: Int, onClose: () -> Unit) {
    val c = LocalTf.current
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.size(84.dp).clip(RoundedCornerShape(22.dp)).background(c.green.soft(0.14f)), contentAlignment = Alignment.Center) {
            TfIcon("checkCircle", size = 38, color = c.green)
        }
        TfText(tr("flashcards.import.done.title", created), color = c.fg, size = 22f, weight = FontWeight.Bold, align = TextAlign.Center)
        TfText(
            if (skipped > 0) tr("flashcards.import.done.skipped", skipped) else tr("flashcards.import.done.detail"),
            color = c.fg2, size = 15f, align = TextAlign.Center, lineHeight = 1.4f,
        )
        Spacer(Modifier.height(8.dp))
        StudyButton(tr("common.done"), onClose)
    }
}
