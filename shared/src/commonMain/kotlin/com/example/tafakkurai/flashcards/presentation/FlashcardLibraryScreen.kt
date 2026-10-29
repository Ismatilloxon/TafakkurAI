package com.example.tafakkurai.flashcards.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tafakkurai.flashcards.domain.GradeDistribution
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.Fonts
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.pressScale
import com.example.tafakkurai.ui.soft
import com.example.tafakkurai.ui.components.TfBackButton
import com.example.tafakkurai.ui.components.TfIconButton
import com.example.tafakkurai.ui.components.TfSearchField
import org.koin.mp.KoinPlatform.getKoin

/** Flashcards home: what is due today, overall progress, and every deck. */
@Composable
fun FlashcardLibraryScreen(
    subjectId: String,
    sessionKey: Int,
    onBack: () -> Unit,
    onOpenDeck: (String) -> Unit,
    onStudyAll: () -> Unit,
    onNewDeck: () -> Unit,
    onStatistics: () -> Unit,
) {
    val vm: FlashcardLibraryViewModel = viewModel(key = "fc-library:$sessionKey:$subjectId") {
        FlashcardLibraryViewModel(subjectId, getKoin().get(), getKoin().get())
    }
    // Reload on every visit: reviews and edits elsewhere change counts and grades.
    LaunchedEffect(Unit) { vm.onEvent(FlashcardLibraryEvent.Refresh) }
    FlashcardLibraryContent(vm.state, vm::onEvent, onBack, onOpenDeck, onStudyAll, onNewDeck, onStatistics)
}

@Composable
private fun FlashcardLibraryContent(
    state: FlashcardLibraryState,
    onEvent: (FlashcardLibraryEvent) -> Unit,
    onBack: () -> Unit,
    onOpenDeck: (String) -> Unit,
    onStudyAll: () -> Unit,
    onNewDeck: () -> Unit,
    onStatistics: () -> Unit,
) {
    val c = LocalTf.current
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TfBackButton(onBack)
            Box(Modifier.weight(1f))
            TfIconButton("barChart", tr("flashcards.stats.title"), onStatistics)
            Box(Modifier.size(8.dp))
            TfIconButton("plus", tr("flashcards.deck.new"), onNewDeck)
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 116.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "title", contentType = "title") {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                    TfText(
                        tr("flashcards.title"), color = c.fg, size = 34f, weight = FontWeight.Bold, letterSpacing = -0.5f,
                        modifier = Modifier.semantics { heading() },
                    )
                    TfText(tr("flashcards.home.subtitle", state.decks.size), color = c.fg2, size = 15f, modifier = Modifier.padding(top = 2.dp))
                }
            }
            when {
                state.loading -> item(key = "loading", contentType = "loading") { LibrarySkeleton() }
                state.errorKey != null -> item(key = "error", contentType = "state") {
                    FcStateCard(
                        icon = "zap", title = tr("flashcards.error.load_title"), detail = tr(state.errorKey),
                        action = tr("common.retry"), onAction = { onEvent(FlashcardLibraryEvent.Refresh) }, tint = c.danger,
                    )
                }
                state.decks.isEmpty() -> item(key = "empty", contentType = "state") {
                    FcStateCard(
                        icon = "layoutGrid", title = tr("flashcards.empty.first_title"), detail = tr("flashcards.empty.first_detail"),
                        action = tr("flashcards.deck.create"), onAction = onNewDeck,
                    )
                }
                else -> {
                    item(key = "hero", contentType = "hero") {
                        DueHero(state.dueToday, state.streakDays, onStudyAll)
                    }
                    item(key = "tiles", contentType = "tiles") {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FcStatTile("${state.reviewedToday}", tr("flashcards.tile.reviewed"))
                            FcStatTile(gradeText(state.overall), tr("flashcards.tile.overall"), state.overall.letter?.let(::gradeColor))
                            FcStatTile(state.accuracyPercent?.let { tr("flashcards.percent", it) } ?: "—", tr("flashcards.tile.accuracy"))
                        }
                    }
                    item(key = "search", contentType = "search") {
                        TfSearchField(
                            query = state.query,
                            onQuery = { onEvent(FlashcardLibraryEvent.Query(it)) },
                            placeholder = tr("flashcards.search.placeholder"),
                            searchContentDescription = tr("flashcards.search.placeholder"),
                            clearContentDescription = tr("flashcards.search.clear"),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    item(key = "decks-label", contentType = "label") { FcSectionLabel(tr("flashcards.home.your_decks")) }
                    if (state.visibleDecks.isEmpty()) {
                        item(key = "no-results", contentType = "state") {
                            FcStateCard(
                                icon = "search", title = tr("flashcards.search.none_title", state.query),
                                detail = tr("flashcards.search.none_detail"), action = tr("flashcards.search.clear"),
                                onAction = { onEvent(FlashcardLibraryEvent.Query("")) }, primary = false,
                            )
                        }
                    }
                    items(state.visibleDecks, key = { it.id }, contentType = { "deck" }) { deck ->
                        DeckCard(deck) { onOpenDeck(deck.id) }
                    }
                }
            }
        }
    }
}

@Composable
fun gradeText(distribution: GradeDistribution): String {
    val percent = distribution.percent ?: return "—"
    val letter = distribution.letter ?: return "—"
    return tr("flashcards.grade_value", percent, letter.name)
}

@Composable
private fun DueHero(due: Int, streak: Int, onStudy: () -> Unit) {
    val c = LocalTf.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(c.accent.soft(0.16f), c.purple.soft(0.06f))))
            .border(1.dp, c.accent.soft(0.3f), RoundedCornerShape(20.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                TfText(tr("flashcards.home.due_today").uppercase(), color = c.fg3, size = 12f, family = Fonts.mono, letterSpacing = 1.6f)
                TfText("$due", color = c.fg, size = 44f, weight = FontWeight.Bold, family = Fonts.mono)
                TfText(tr("flashcards.home.cards_waiting", due), color = c.fg2, size = 14f)
            }
            if (streak > 0) {
                Row(
                    Modifier.clip(RoundedCornerShape(999.dp)).background(c.warn.soft(0.14f)).padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    TfIcon("flame", size = 14, color = c.warn)
                    TfText(tr("flashcards.streak_days", streak), color = c.warn, size = 13f, weight = FontWeight.SemiBold)
                }
            }
        }
        if (due > 0) StudyButton(tr("flashcards.home.study_count", due), onStudy)
        else TfText(tr("flashcards.home.caught_up"), color = c.green, size = 14f, weight = FontWeight.Medium)
    }
}

@Composable
private fun DeckCard(deck: DeckSummary, onClick: () -> Unit) {
    val c = LocalTf.current
    val color = deckColor(deck.colorIndex, c)
    val summary = tr("flashcards.deck.row_description", deck.name, deck.total, deck.toStudy)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(18.dp)).background(c.card)
            .border(1.dp, c.hair, RoundedCornerShape(18.dp))
            .then(pressScale(onClick, 0.985f))
            .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = summary }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(color.soft(0.16f)), contentAlignment = Alignment.Center) {
                TfIcon("bookOpen", size = 21, color = color)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                TfText(deck.name, color = c.fg, size = 16.5f, weight = FontWeight.SemiBold, maxLines = 2)
                TfText(tr("flashcards.cards_count_short", deck.total), color = c.fg3, size = 13f)
            }
            when {
                deck.paused -> TfText(tr("flashcards.deck.paused_label").uppercase(), color = c.fg3, size = 10.5f, family = Fonts.mono, letterSpacing = 0.8f)
                deck.toStudy > 0 -> ToStudyPill(deck.toStudy)
            }
        }
        if (deck.total > 0) {
            GradeSegmentBar(deck.distribution)
            GradeLegend(deck.distribution)
        }
    }
}

@Composable
private fun LibrarySkeleton() {
    val c = LocalTf.current
    val description = tr("flashcards.loading")
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).semantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(20.dp)).background(c.card2))
        repeat(3) {
            Box(Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(18.dp)).background(c.card))
        }
    }
}
