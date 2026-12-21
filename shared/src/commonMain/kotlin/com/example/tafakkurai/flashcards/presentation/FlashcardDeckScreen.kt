package com.example.tafakkurai.flashcards.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tafakkurai.flashcards.domain.CardStatus
import com.example.tafakkurai.flashcards.importing.ImportSource
import com.example.tafakkurai.flashcards.importing.platformFlashcardSourceReader
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.BackBar
import com.example.tafakkurai.ui.Fonts
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.pressScale
import com.example.tafakkurai.ui.soft
import com.example.tafakkurai.ui.components.TfBottomSheet
import com.example.tafakkurai.ui.components.TfConfirmationDialog
import com.example.tafakkurai.ui.components.TfIconButton
import com.example.tafakkurai.ui.components.TfLoadingState
import org.koin.mp.KoinPlatform.getKoin
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.tfPressable
import com.example.tafakkurai.ui.components.TfCustomRow
import com.example.tafakkurai.ui.components.TfPlainRow

/** Navigation out of a deck; the app maps each to a route. */
class DeckNavigation(
    val back: () -> Unit,
    val study: (ahead: Boolean) -> Unit,
    val openDeck: (String) -> Unit,
    val addCard: () -> Unit,
    val editCard: (String) -> Unit,
    val editDeck: () -> Unit,
    val settings: () -> Unit,
    val statistics: () -> Unit,
    val import: (ImportSource) -> Unit,
)

private enum class DeckSheet { NONE, ADD, ACTIONS }

@Composable
fun FlashcardDeckScreen(deckId: String, sessionKey: Int, nav: DeckNavigation) {
    val vm: FlashcardDeckViewModel = viewModel(key = "fc-deck:$sessionKey:$deckId") {
        FlashcardDeckViewModel(deckId, getKoin().get(), getKoin().get(), getKoin().getOrNull())
    }
    LaunchedEffect(Unit) { vm.onEvent(FlashcardDeckEvent.Refresh) }
    val state = vm.state
    LaunchedEffect(state.deleted) { if (state.deleted) nav.back() }
    LaunchedEffect(state.openDeckId) {
        state.openDeckId?.let {
            vm.onEvent(FlashcardDeckEvent.NavigationHandled)
            nav.openDeck(it)
        }
    }
    val reader = androidx.compose.runtime.remember { platformFlashcardSourceReader() }
    FlashcardDeckContent(state, vm::onEvent, nav, reader.supportsPdf, reader.supportsImageText)
}

@Composable
private fun FlashcardDeckContent(
    state: FlashcardDeckState,
    onEvent: (FlashcardDeckEvent) -> Unit,
    nav: DeckNavigation,
    pdfSupported: Boolean,
    imageSupported: Boolean,
) {
    val c = LocalTf.current
    var sheet by rememberSaveable { mutableStateOf(DeckSheet.NONE) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val copyName = tr("flashcards.deck.copy_name", state.name)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            BackBar(state.name, nav.back) {
                if (!state.missing && !state.loading) {
                    TfIconButton("more", tr("flashcards.deck.actions"), { sheet = DeckSheet.ACTIONS })
                }
            }
            when {
                state.loading -> TfLoadingState(tr("flashcards.loading"))
                state.missing -> Column(Modifier.padding(top = 24.dp)) {
                    FcStateCard("bookOpen", tr("flashcards.deck.missing_title"), tr("flashcards.deck.missing_detail"), tr("common.back"), nav.back)
                }
                state.errorKey != null -> Column(Modifier.padding(top = 24.dp)) {
                    FcStateCard("zap", tr("flashcards.error.load_title"), tr(state.errorKey), tr("common.retry"), { onEvent(FlashcardDeckEvent.Refresh) }, tint = c.danger)
                }
                else -> DeckBody(state, onEvent, nav) { sheet = DeckSheet.ADD }
            }
        }
        TfBottomSheet(visible = sheet == DeckSheet.ADD, onDismiss = { sheet = DeckSheet.NONE }, dismissLabel = tr("common.close")) {
            TfText(tr("flashcards.add.title"), color = c.fg, size = 20f, weight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            FcActionRow("penLine", tr("flashcards.add.manual"), { sheet = DeckSheet.NONE; nav.addCard() }, tr("flashcards.add.manual_detail"))
            FcActionRow("list", tr("flashcards.add.spreadsheet"), { sheet = DeckSheet.NONE; nav.import(ImportSource.SPREADSHEET) }, tr("flashcards.add.spreadsheet_detail"), tint = c.green)
            if (imageSupported) {
                FcActionRow("camera", tr("flashcards.add.scan"), { sheet = DeckSheet.NONE; nav.import(ImportSource.IMAGE) }, tr("flashcards.add.scan_detail"), tint = c.gold)
            }
            if (pdfSupported) {
                FcActionRow("fileText", tr("flashcards.add.pdf"), { sheet = DeckSheet.NONE; nav.import(ImportSource.PDF) }, tr("flashcards.add.pdf_detail"), tint = c.purple)
            }
            com.example.tafakkurai.ui.components.TfSecondaryButton(tr("common.cancel"), { sheet = DeckSheet.NONE }, Modifier.fillMaxWidth().padding(top = 8.dp))
        }
        TfBottomSheet(visible = sheet == DeckSheet.ACTIONS, onDismiss = { sheet = DeckSheet.NONE }, dismissLabel = tr("common.close")) {
            TfText(state.name, color = c.fg, size = 17f, weight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            FcActionRow("edit", tr("flashcards.deck.edit"), { sheet = DeckSheet.NONE; nav.editDeck() })
            FcActionRow("sliders", tr("flashcards.settings.title"), { sheet = DeckSheet.NONE; nav.settings() })
            FcActionRow("plus", tr("flashcards.add.title"), { sheet = DeckSheet.ADD })
            FcActionRow("barChart", tr("flashcards.stats.title"), { sheet = DeckSheet.NONE; nav.statistics() })
            FcActionRow("repeat", tr("flashcards.deck.duplicate"), { sheet = DeckSheet.NONE; onEvent(FlashcardDeckEvent.Duplicate(copyName)) })
            FcActionRow(
                "pause",
                tr(if (state.profile.paused) "flashcards.deck.resume" else "flashcards.deck.pause"),
                { sheet = DeckSheet.NONE; onEvent(FlashcardDeckEvent.TogglePauseDeck) },
                tr(if (state.profile.paused) "flashcards.deck.resume_detail" else "flashcards.deck.pause_detail"),
            )
            FcActionRow("trash", tr("flashcards.deck.delete"), { sheet = DeckSheet.NONE; confirmDelete = true }, destructive = true)
            com.example.tafakkurai.ui.components.TfSecondaryButton(tr("common.cancel"), { sheet = DeckSheet.NONE }, Modifier.fillMaxWidth().padding(top = 8.dp))
        }
    }
    if (confirmDelete) {
        TfConfirmationDialog(
            title = tr("flashcards.deck.delete_title"),
            message = tr("flashcards.deck.delete_message", state.name, state.total),
            confirmLabel = tr("flashcards.deck.delete"),
            cancelLabel = tr("common.cancel"),
            onConfirm = { confirmDelete = false; onEvent(FlashcardDeckEvent.Delete) },
            onCancel = { confirmDelete = false },
            destructive = true,
        )
    }
}

@Composable
private fun DeckBody(state: FlashcardDeckState, onEvent: (FlashcardDeckEvent) -> Unit, nav: DeckNavigation, onAdd: () -> Unit) {
    val c = LocalTf.current
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header", contentType = "header") { DeckHeader(state) }
        if (state.total == 0) {
            item(key = "empty", contentType = "state") {
                FcStateCard("fileText", tr("flashcards.deck.empty_title"), tr("flashcards.deck.empty_detail"), tr("flashcards.deck.add_first"), onAdd)
            }
            return@LazyColumn
        }
        item(key = "grade", contentType = "grade") { GradeCard(state) }
        item(key = "study", contentType = "study") {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.toStudy > 0) {
                    StudyButton(tr("flashcards.deck.study_count", state.toStudy), { nav.study(false) })
                } else {
                    CaughtUp(paused = state.profile.paused) { nav.study(true) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.example.tafakkurai.ui.components.TfSecondaryButton(tr("flashcards.add.short"), onAdd, Modifier.weight(1f))
                    com.example.tafakkurai.ui.components.TfSecondaryButton(tr("flashcards.settings.short"), nav.settings, Modifier.weight(1f))
                }
            }
        }
        item(key = "cards-label", contentType = "label") {
            FcSectionLabel(tr("flashcards.deck.cards_label", state.total))
        }
        item(key = "filters", contentType = "filters") {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FcChip(tr("flashcards.filter.all"), state.filter == null, { onEvent(FlashcardDeckEvent.Filter(null)) }, count = state.total)
                listOf(CardStatus.NEW, CardStatus.DUE, CardStatus.LEARNING, CardStatus.STRONG).forEach { status ->
                    FcChip(
                        statusLabel(status), state.filter == status, { onEvent(FlashcardDeckEvent.Filter(status)) },
                        count = state.statusCounts[status] ?: 0, dot = statusColor(status, c),
                    )
                }
            }
        }
        if (state.visibleCards.isEmpty()) {
            item(key = "filter-empty", contentType = "state") {
                TfText(tr("flashcards.deck.filter_empty"), color = c.fg3, size = 13f, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
            }
        }
        items(state.visibleCards, key = { it.id }, contentType = { "card" }) { card ->
            CardRow(card, onOpen = { nav.editCard(card.id) }, onStar = { onEvent(FlashcardDeckEvent.ToggleStar(card.id)) })
        }
    }
}

@Composable
private fun DeckHeader(state: FlashcardDeckState) {
    val c = LocalTf.current
    val color = deckColor(state.profile.appearance.colorIndex, c)
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(color.soft(0.16f)), contentAlignment = Alignment.Center) {
            TfIcon("bookOpen", size = 24, color = color)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TfText(state.name, color = c.fg, size = 22f, weight = FontWeight.Bold, maxLines = 2)
            val description = state.profile.appearance.description
            if (description.isNotBlank()) TfText(description, color = c.fg2, size = 13f, lineHeight = 1.4f, maxLines = 3)
            TfText(
                if (state.profile.paused) tr("flashcards.deck.paused_meta", state.total) else tr("flashcards.cards_count_short", state.total),
                color = c.fg3, size = 13f,
            )
        }
    }
}

@Composable
private fun GradeCard(state: FlashcardDeckState) {
    val c = LocalTf.current
    val d = state.distribution
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(16.dp)).background(c.card)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                TfText(tr("flashcards.deck.grade_label"), color = c.gold, size = 13f, weight = FontWeight.Medium)
                TfText(gradeText(d), color = c.fg, size = 28f, weight = FontWeight.Bold, family = Fonts.mono)
            }
            TfText(tr("flashcards.deck.grade_hint"), color = c.fg3, size = 12f, lineHeight = 1.35f, modifier = Modifier.weight(1f))
        }
        GradeChart(d)
    }
}

@Composable
private fun CaughtUp(paused: Boolean, onStudyAhead: () -> Unit) {
    val c = LocalTf.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.green.soft(0.08f))
            .border(1.dp, c.green.soft(0.3f), RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TfIcon("checkCircle", size = 18, color = c.green)
            TfText(tr(if (paused) "flashcards.deck.paused_title" else "flashcards.deck.caught_up"), color = c.fg, size = 16f, weight = FontWeight.SemiBold)
        }
        TfText(tr(if (paused) "flashcards.deck.paused_detail" else "flashcards.deck.caught_up_detail"), color = c.fg2, size = 13f, lineHeight = 1.4f)
        com.example.tafakkurai.ui.components.TfSecondaryButton(tr("flashcards.deck.study_ahead"), onStudyAhead, Modifier.fillMaxWidth())
    }
}

@Composable
private fun CardRow(card: CardRowUi, onOpen: () -> Unit, onStar: () -> Unit) {
    val c = LocalTf.current
    val status = statusLabel(card.status)
    // One row in the deck's list, on the list's own surface. Each card used to sit in a rounded
    // box of its own, which turned a hundred cards into a hundred boxes.
    val starLabel = tr(if (card.starred) "flashcards.action.unstar" else "flashcards.action.star", card.front)
    TfPlainRow {
        TfCustomRow(minHeight = TfLayout.rowHeightSubtitle) {
            Row(
                Modifier
                    .weight(1f)
                    .tfPressable(
                        onClick = onOpen,
                        role = Role.Button,
                        contentDescription = "${card.front}. ${card.back}. $status",
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TfSpace.md),
            ) {
                StatusDot(card.status)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    TfText(card.front, T.body, if (card.paused) c.labelTertiary else c.label, maxLines = 2)
                    TfText(card.back, T.footnote, c.labelSecondary, maxLines = 2)
                    if (card.paused) {
                        TfText(tr("flashcards.card.paused_label"), T.footnote, c.labelTertiary)
                    }
                }
            }
            TfIconButton(
                icon = "star",
                contentDescription = starLabel,
                onClick = onStar,
            )
        }
    }
}
