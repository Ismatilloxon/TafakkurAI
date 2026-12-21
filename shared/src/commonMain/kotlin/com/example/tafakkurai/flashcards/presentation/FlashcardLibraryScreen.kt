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
import com.example.tafakkurai.ui.LargeTitle
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfShapes
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.tfPressable
import com.example.tafakkurai.ui.components.TfRowIcon
import com.example.tafakkurai.ui.components.TfSkeleton
import com.example.tafakkurai.ui.T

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
                LargeTitle(
                    tr("flashcards.title"),
                    subtitle = tr("flashcards.home.subtitle", state.decks.size),
                )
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
                        // One surface holding three figures, not three surfaces side by side.
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = TfLayout.screenMargin)
                                .clip(TfShapes.group)
                                .background(c.surface)
                                .padding(horizontal = TfSpace.lg, vertical = TfSpace.md),
                            horizontalArrangement = Arrangement.spacedBy(TfSpace.lg),
                        ) {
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

/**
 * What is waiting today, and the one control that starts it.
 *
 * It sits on the ordinary grouped surface. The tinted panel it replaced was a hero in the
 * dashboard sense — a block of accent wash whose only job was to look important — and it made
 * the real control, the study button inside it, harder to find rather than easier.
 */
@Composable
private fun DueHero(due: Int, streak: Int, onStudy: () -> Unit) {
    val c = LocalTf.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = TfLayout.screenMargin)
            .clip(TfShapes.group)
            .background(c.surface)
            .padding(TfSpace.lg),
        verticalArrangement = Arrangement.spacedBy(TfSpace.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                TfText(tr("flashcards.home.due_today"), T.footnote, c.labelSecondary)
                TfText("$due", T.numericLarge, c.label)
                TfText(tr("flashcards.home.cards_waiting", due), T.footnote, c.labelSecondary)
            }
            if (streak > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TfSpace.xs),
                ) {
                    TfIcon("flame", size = 14, color = c.warning)
                    TfText(tr("flashcards.streak_days", streak), T.footnoteEmphasized, c.labelSecondary)
                }
            }
        }
        if (due > 0) {
            StudyButton(tr("flashcards.home.study_count", due), onStudy)
        } else {
            TfText(tr("flashcards.home.caught_up"), T.footnote, c.success)
        }
    }
}

@Composable
private fun DeckCard(deck: DeckSummary, onClick: () -> Unit) {
    val c = LocalTf.current
    val color = deckColor(deck.colorIndex, c)
    val summary = tr("flashcards.deck.row_description", deck.name, deck.total, deck.toStudy)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = TfLayout.screenMargin)
            .clip(TfShapes.group)
            .background(c.surface)
            .tfPressable(onClick = onClick, role = Role.Button, contentDescription = summary)
            .padding(horizontal = TfLayout.rowInset, vertical = TfSpace.md),
        verticalArrangement = Arrangement.spacedBy(TfSpace.sm),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TfSpace.md),
        ) {
            TfRowIcon("bookOpen", color)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                TfText(deck.name, T.body, c.label, maxLines = 2)
                TfText(tr("flashcards.cards_count_short", deck.total), T.footnote, c.labelSecondary)
            }
            when {
                deck.paused -> TfText(tr("flashcards.deck.paused_label"), T.footnote, c.labelTertiary)
                deck.toStudy > 0 -> ToStudyPill(deck.toStudy)
            }
            TfIcon("chevronRight", size = 15, color = c.labelQuaternary)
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
        Modifier
            .fillMaxWidth()
            .padding(horizontal = TfLayout.screenMargin)
            .semantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(TfSpace.sm),
    ) {
        TfSkeleton(Modifier.fillMaxWidth().height(120.dp))
        repeat(3) { TfSkeleton(Modifier.fillMaxWidth().height(84.dp)) }
    }
}
