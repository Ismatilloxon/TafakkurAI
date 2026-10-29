package com.example.tafakkurai.learning.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tafakkurai.ai.domain.LocalLearningKind
import com.example.tafakkurai.ai.domain.LocalLearningPrediction
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.i18n.LocalStrings
import com.example.tafakkurai.i18n.formatJournalDate
import com.example.tafakkurai.learning.domain.IslamicStudyCatalog
import com.example.tafakkurai.learning.domain.StudyKind
import com.example.tafakkurai.ui.Card
import com.example.tafakkurai.ui.LargeTitle
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.SectionTitle
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.components.TfErrorState
import com.example.tafakkurai.ui.components.TfLoadingState
import com.example.tafakkurai.ui.components.TfSettingsLinkRow

/** Fully local learning entry point backed by the existing source-reviewed study feature. */
@Composable
fun LocalLearningHomeScreen(
    viewModel: LocalLearningHomeViewModel,
    onOpenStudy: (StudyKind) -> Unit,
    onFlashcards: () -> Unit,
    onCoach: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    Column(Modifier.fillMaxSize()) {
        LargeTitle(tr("learn.title"))
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 116.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(StudyKind.entries, key = { it.id }, contentType = { "study-destination" }) { kind ->
                Card(Modifier.fillMaxWidth()) {
                    TfSettingsLinkRow(
                        icon = when (kind) {
                            StudyKind.QURAN_MEANING -> "bookOpen"
                            StudyKind.HADITH -> "bookmark"
                            StudyKind.ARABIC -> "languages"
                        },
                        title = tr(kind.titleKey),
                        detail = tr("study.${kind.id}.detail"),
                        onClick = { onOpenStudy(kind) },
                    )
                }
            }
            item(key = "flashcards", contentType = "study-destination") {
                Card(Modifier.fillMaxWidth()) {
                    TfSettingsLinkRow("bookOpen", tr("learn.flashcards.title"), tr("learn.flashcards.detail"), onClick = onFlashcards)
                }
            }
            item(key = "local-assistant", contentType = "study-destination") {
                Card(Modifier.fillMaxWidth()) {
                    TfSettingsLinkRow("sparkles", tr("coach.title"), tr("coach.intro"), onClick = onCoach)
                }
            }
            item(key = "personal-learning-heading", contentType = "heading") {
                SectionTitle(tr("ai.learning.heading"))
            }
            when {
                state.loading -> item(key = "loading", contentType = "state") { TfLoadingState(tr("study.loading")) }
                state.errorKey != null -> item(key = "error", contentType = "state") {
                    TfErrorState(tr(state.errorKey!!), tr("common.retry"), viewModel::refresh)
                }
                !state.preferences.enabled || !state.preferences.personalization -> item(key = "personalization-off", contentType = "state") {
                    TfText(tr(if (state.preferences.enabled) "ai.personalization.off" else "ai.disabled"),
                        color = LocalTf.current.fg2, size = 13f, lineHeight = 1.5f)
                }
                else -> {
                    state.learning?.let { snapshot ->
                        item(key = "training-state", contentType = "state") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                TfText(tr("ai.training.${snapshot.status.name.lowercase()}"), color = LocalTf.current.fg2,
                                    size = 13f, lineHeight = 1.5f, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                                TfText(tr("ai.learning.provenance"), color = LocalTf.current.fg3, size = 12f, lineHeight = 1.5f)
                                state.progression?.takeIf { it.streakAtRisk || it.activeToday }?.let { progress ->
                                    TfText(tr(if (progress.streakAtRisk) "ai.learning.streak_risk" else "ai.learning.streak_safe"),
                                        color = if (progress.streakAtRisk) LocalTf.current.warn else LocalTf.current.green,
                                        size = 13f, lineHeight = 1.5f)
                                }
                            }
                        }
                        if (snapshot.predictions.isEmpty()) {
                            item(key = "no-learning-evidence", contentType = "state") {
                                TfText(tr("ai.learning.empty"), color = LocalTf.current.fg3, size = 13f, lineHeight = 1.5f)
                            }
                        }
                        items(snapshot.predictions.take(12), key = { "${it.scope.kind}:${it.scope.sourceId}" }, contentType = { "learning-evidence" }) {
                            LocalLearningEvidenceCard(it, state.nextReviewDates["${it.scope.kind}:${it.scope.sourceId}"], state.todayKey)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalLearningEvidenceCard(prediction: LocalLearningPrediction, nextReviewDate: String?, today: String) {
    val c = LocalTf.current
    val title = when {
        prediction.scope.sourceTitle != null -> prediction.scope.sourceTitle
        prediction.scope.surahNumber != null -> tr("ai.learning.surah", prediction.scope.surahNumber)
        prediction.scope.kind == LocalLearningKind.ISLAMIC_STUDY -> {
            val parts = prediction.scope.sourceId.split(':', limit = 2)
            val kind = parts.firstOrNull()?.let(StudyKind::fromId)
            val category = kind?.let { IslamicStudyCatalog.category(it, parts.getOrNull(1).orEmpty()) }
            category?.let { tr(it.titleKey) } ?: tr("ai.learning.islamic_study")
        }
        else -> tr("ai.learning.${prediction.scope.kind.name.lowercase()}")
    }.orEmpty()
    Card(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        TfText(title, color = c.fg, size = 16f, weight = FontWeight.SemiBold)
        TfText(tr("ai.learning.${prediction.scope.kind.name.lowercase()}"), color = c.fg3, size = 12f,
            modifier = Modifier.padding(top = 5.dp))
        TfText(tr("ai.learning.evidence", title, prediction.evidenceCount, prediction.observedItemCount),
            color = c.fg2, size = 13f, lineHeight = 1.5f, modifier = Modifier.padding(top = 8.dp))
        prediction.dueItemCount?.let { TfText(tr("ai.learning.due", it), color = c.fg2, size = 13f) }
        nextReviewDate?.let { date ->
            TfText(tr("ai.learning.next_review", LocalStrings.current.formatJournalDate(date, today)), color = c.fg2, size = 13f)
        }
        prediction.recallProbability?.let {
            TfText(tr("ai.learning.recall", (it * 100).toInt()), color = c.accent, size = 13f,
                modifier = Modifier.padding(top = 5.dp))
        }
    }
}
