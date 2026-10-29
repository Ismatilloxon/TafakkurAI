package com.example.tafakkurai.flashcards.presentation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tafakkurai.flashcards.Rating
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.BreathOrb
import com.example.tafakkurai.ui.Fonts
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.RingGauge
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.pressScale
import com.example.tafakkurai.ui.soft
import com.example.tafakkurai.ui.components.TfIconButton
import com.example.tafakkurai.ui.components.TfLoadingState
import com.example.tafakkurai.ui.components.TfSecondaryButton
import com.example.tafakkurai.ui.components.rememberReducedMotion
import kotlinx.coroutines.delay
import org.koin.mp.KoinPlatform.getKoin
import kotlin.math.abs

@Composable
fun FlashcardReviewScreen(
    scopeKey: String,
    sessionKey: Int,
    onClose: () -> Unit,
    onDeckProgress: (deckId: String) -> Unit,
) {
    val scope = remember(scopeKey) { ReviewScope.parse(scopeKey) }
    val vm: FlashcardReviewViewModel = viewModel(key = "fc-review:$sessionKey:$scopeKey") {
        FlashcardReviewViewModel(scope, getKoin().get(), getKoin().get(), getKoin().getOrNull())
    }
    LaunchedEffect(Unit) { if (vm.state.phase == ReviewPhase.LOADING) vm.onEvent(FlashcardReviewEvent.Start) }
    FlashcardReviewContent(vm.state, vm::onEvent, onClose, onDeckProgress)
}

@Composable
private fun FlashcardReviewContent(
    state: FlashcardReviewState,
    onEvent: (FlashcardReviewEvent) -> Unit,
    onClose: () -> Unit,
    onDeckProgress: (String) -> Unit,
) {
    val c = LocalTf.current
    Column(Modifier.fillMaxSize()) {
        when (state.phase) {
            ReviewPhase.LOADING -> TfLoadingState(tr("flashcards.loading"))
            ReviewPhase.EMPTY -> {
                ReviewTopBar(state.title, null, false, onClose, {})
                Column(Modifier.padding(top = 24.dp)) {
                    if (state.errorKey != null) {
                        FcStateCard("zap", tr("flashcards.error.load_title"), tr(state.errorKey), tr("common.retry"), { onEvent(FlashcardReviewEvent.Start) }, tint = c.danger)
                    } else {
                        FcStateCard("checkCircle", tr("flashcards.review.empty_title"), tr("flashcards.review.empty_detail"), tr("common.done"), onClose, tint = c.green)
                    }
                }
            }
            ReviewPhase.STUDYING -> Studying(state, onEvent, onClose)
            ReviewPhase.COMPLETE -> Completion(state, onEvent, onClose, onDeckProgress)
        }
    }
}

@Composable
private fun ReviewTopBar(title: String, counter: String?, canUndo: Boolean, onClose: () -> Unit, onUndo: () -> Unit) {
    val c = LocalTf.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TfIconButton("x", tr("flashcards.review.close"), onClose)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            TfText(title, color = c.fg, size = 15f, weight = FontWeight.SemiBold, maxLines = 1, align = TextAlign.Center)
            counter?.let { TfText(it, color = c.fg3, size = 12f, family = Fonts.mono, maxLines = 1) }
        }
        if (canUndo) TfIconButton("repeat", tr("flashcards.review.undo"), onUndo)
        else Spacer(Modifier.size(44.dp))
    }
}

@Composable
private fun ColumnScope.Studying(state: FlashcardReviewState, onEvent: (FlashcardReviewEvent) -> Unit, onClose: () -> Unit) {
    val c = LocalTf.current
    val card = state.current ?: return
    val haptics = LocalHapticFeedback.current
    val reducedMotion = rememberReducedMotion()
    val shownPosition = (state.position + 1).coerceAtMost(state.total)

    // Auto-flip after the deck's delay; restarts for every new card.
    LaunchedEffect(card.id, state.position, state.revealed, state.autoFlipSeconds) {
        if (!state.revealed && state.autoFlipSeconds > 0) {
            delay(state.autoFlipSeconds * 1000L)
            onEvent(FlashcardReviewEvent.Reveal)
        }
    }

    fun rate(rating: Rating) {
        haptics.performHapticFeedback(if (rating == Rating.AGAIN) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
        onEvent(FlashcardReviewEvent.Rate(rating))
    }

    var drag by remember(card.id, state.position) { mutableFloatStateOf(0f) }
    val offset by animateFloatAsState(drag, if (reducedMotion) spring(stiffness = 2000f) else spring(dampingRatio = 0.8f, stiffness = 500f), label = "card-swipe")
    val threshold = 140f

    ReviewTopBar(state.title, tr("flashcards.review.counter", shownPosition, state.total), state.canUndo, onClose) {
        onEvent(FlashcardReviewEvent.Undo)
    }
    SegmentedProgress(state.outcomes, state.position, state.total, Modifier.padding(horizontal = 16.dp, vertical = 6.dp))

    val revealLabel = tr("flashcards.review.show_answer")
    val ratingLabels = Rating.entries.associateWith { ratingLabel(it) }
    val swipeHint = when {
        offset > threshold / 2 -> Rating.GOOD
        offset < -threshold / 2 -> Rating.AGAIN
        else -> null
    }
    Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
        FlipCard(
            revealed = state.revealed,
            reducedMotion = reducedMotion,
            modifier = Modifier.fillMaxSize().widthIn(max = 520.dp)
                .graphicsLayer {
                    translationX = offset
                    rotationZ = if (reducedMotion) 0f else offset / 40f
                }
                .pointerInput(card.id, state.position, state.revealed) {
                    if (!state.revealed) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            when {
                                drag > threshold -> rate(Rating.GOOD)
                                drag < -threshold -> rate(Rating.AGAIN)
                            }
                            drag = 0f
                        },
                        onDragCancel = { drag = 0f },
                    ) { change, amount ->
                        change.consume()
                        drag += amount
                    }
                }
                .then(if (state.revealed) Modifier else pressScale({ onEvent(FlashcardReviewEvent.Reveal) }, 0.99f))
                .semantics {
                    if (!state.revealed) {
                        role = Role.Button
                        contentDescription = "${card.question}. $revealLabel"
                    } else {
                        customActions = Rating.entries.map { r ->
                            CustomAccessibilityAction(ratingLabels.getValue(r)) { rate(r); true }
                        }
                    }
                },
            front = { CardFace(card.question, null, card.tags, state.fontScale.multiplier, tr("flashcards.review.tap_hint")) },
            back = {
                CardFace(card.answer, card.question, emptyList(), state.fontScale.multiplier, null, note = card.note)
                swipeHint?.let { hint ->
                    Box(
                        Modifier.align(if (hint == Rating.GOOD) Alignment.TopStart else Alignment.TopEnd)
                            .clip(RoundedCornerShape(8.dp)).background(ratingColor(hint).soft(0.18f))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) { TfText(ratingLabel(hint), color = ratingColor(hint), size = 13f, weight = FontWeight.Bold) }
                }
            },
        )
    }

    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.revealed) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Rating.entries.forEach { r ->
                    RatingButton(r, state.intervals[r].orEmpty(), { rate(r) }, Modifier.weight(1f))
                }
            }
            TfText(tr("flashcards.review.swipe_hint"), color = c.fg4, size = 12f, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        } else {
            StudyButton(revealLabel, { onEvent(FlashcardReviewEvent.Reveal) })
            val hint = if (state.autoFlipSeconds > 0) tr("flashcards.review.auto_flip", state.autoFlipSeconds) else tr("flashcards.review.recall_hint")
            TfText(hint, color = c.fg4, size = 12f, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun CardFace(
    text: String,
    prompt: String?,
    tags: List<String>,
    scale: Float,
    footer: String?,
    note: String = "",
) {
    val c = LocalTf.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        if (prompt != null) {
            TfText(prompt, color = c.fg3, size = 15f * scale, align = TextAlign.Center, maxLines = 3)
            Box(Modifier.size(width = 36.dp, height = 1.dp).background(c.line))
        }
        TfText(
            text, color = c.fg, size = (if (text.length > 80) 20f else 28f) * scale,
            weight = FontWeight.SemiBold, lineHeight = 1.3f, align = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (note.isNotBlank()) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.card2).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TfText(tr("flashcards.card.note").uppercase(), color = c.fg3, size = 10.5f, family = Fonts.mono, letterSpacing = 1f)
                TfText(note, color = c.fg2, size = 14f * scale, lineHeight = 1.4f)
            }
        }
        val visibleTags = tags.filterNot { ':' in it }.take(3)
        if (visibleTags.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                visibleTags.forEach { tag ->
                    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(c.card3).padding(horizontal = 8.dp, vertical = 3.dp)) {
                        TfText(tag, color = c.fg3, size = 11f, family = Fonts.mono, maxLines = 1)
                    }
                }
            }
        }
        footer?.let { TfText(it, color = c.fg4, size = 12f, align = TextAlign.Center) }
    }
}

@Composable
private fun Completion(
    state: FlashcardReviewState,
    onEvent: (FlashcardReviewEvent) -> Unit,
    onClose: () -> Unit,
    onDeckProgress: (String) -> Unit,
) {
    val c = LocalTf.current
    val s = state.summary ?: return
    val reducedMotion = rememberReducedMotion()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        if (reducedMotion) {
            Box(Modifier.size(96.dp).clip(RoundedCornerShape(48.dp)).background(c.gold.soft(0.16f)), contentAlignment = Alignment.Center) {
                TfIcon("checkCircle", size = 40, color = c.gold)
            }
        } else {
            BreathOrb(size = 112, color = c.gold, purple = c.purple)
        }
        TfText(tr("flashcards.complete.title"), color = c.fg, size = 26f, weight = FontWeight.Bold, align = TextAlign.Center)
        TfText(tr("flashcards.complete.detail", s.reviewed), color = c.fg2, size = 15f, align = TextAlign.Center, lineHeight = 1.4f)

        s.accuracyPercent?.let { percent ->
            val label = tr("flashcards.complete.accuracy")
            val percentText = tr("flashcards.percent", percent)
            RingGauge(
                value = percent / 100f, color = c.green, track = c.card3, strokeWidth = 10f, size = 132,
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "$label $percentText" },
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TfText(tr("flashcards.percent", percent), color = c.fg, size = 28f, weight = FontWeight.Bold, family = Fonts.mono)
                    TfText(label.uppercase(), color = c.fg3, size = 10f, family = Fonts.mono, letterSpacing = 1.2f)
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FcStatTile("${s.again}", ratingLabel(Rating.AGAIN), ratingColor(Rating.AGAIN))
            FcStatTile("${s.hard}", ratingLabel(Rating.HARD), ratingColor(Rating.HARD))
            FcStatTile("${s.good}", ratingLabel(Rating.GOOD), ratingColor(Rating.GOOD))
            FcStatTile("${s.easy}", ratingLabel(Rating.EASY), ratingColor(Rating.EASY))
        }

        if (s.grade.total > 0) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.card)
                    .border(1.dp, c.hair, RoundedCornerShape(18.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TfText(tr("flashcards.deck.grade_label").uppercase(), color = c.gold, size = 12f, family = Fonts.mono, letterSpacing = 1.6f, modifier = Modifier.weight(1f))
                    TfText(gradeText(s.grade), color = c.fg, size = 18f, weight = FontWeight.Bold, family = Fonts.mono)
                }
                GradeSegmentBar(s.grade, height = 8)
                GradeLegend(s.grade)
            }
        }

        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            StudyButton(tr("common.done"), onClose)
            if (s.reviewed > 0) TfSecondaryButton(tr("flashcards.complete.again"), { onEvent(FlashcardReviewEvent.StudyAgain) }, Modifier.fillMaxWidth())
            state.deckId?.let { id ->
                TfSecondaryButton(tr("flashcards.complete.deck_progress"), { onDeckProgress(id) }, Modifier.fillMaxWidth())
            }
        }
    }
}
