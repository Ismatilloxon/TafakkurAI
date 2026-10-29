package com.example.tafakkurai.learning.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.learning.domain.StudyCategory
import com.example.tafakkurai.learning.domain.StudyKind
import com.example.tafakkurai.ui.BackBar
import com.example.tafakkurai.ui.components.TfEmptyState
import com.example.tafakkurai.ui.components.TfErrorState
import com.example.tafakkurai.ui.components.TfLoadingState
import com.example.tafakkurai.ui.components.TfPrimaryButton
import com.example.tafakkurai.ui.components.TfSearchField
import com.example.tafakkurai.ui.components.TfSecondaryButton

/** One shared topic library for meaning-based Qurʼan, hadith and Arabic study. */
@Composable
fun IslamicStudyLibraryScreen(
    kind: StudyKind,
    vm: IslamicStudyViewModel,
    onBack: () -> Unit,
    onOpenCategory: (String) -> Unit,
) {
    LaunchedEffect(kind) { vm.onEvent(IslamicStudyEvent.OpenLibrary(kind)) }
    val state = vm.state
    Column(Modifier.fillMaxSize()) {
        BackBar(tr(kind.titleKey), onBack)
        if (state.loadFailed) {
            TfErrorState(
                message = tr("study.load_failed"),
                retryLabel = tr("common.retry"),
                onRetry = { vm.onEvent(IslamicStudyEvent.Refresh) },
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 116.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "introduction") { StudyIntroduction(kind) }
                item(key = "search") {
                    TfSearchField(
                        query = state.query,
                        onQuery = { vm.onEvent(IslamicStudyEvent.Search(it)) },
                        placeholder = tr("study.search.hint"),
                        searchContentDescription = tr("study.search.a11y"),
                        clearContentDescription = tr("study.search.clear_a11y"),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (state.categories.isEmpty()) {
                    item(key = "empty") {
                        TfEmptyState(title = tr("study.search.empty", state.query), icon = "search")
                    }
                }
                items(state.categories, key = StudyCategory::id, contentType = { "study-category" }) { category ->
                    StudyCategoryRow(
                        category = category,
                        completedCount = vm.progress(category)?.completedItemIds?.size,
                        onOpen = { onOpenCategory(category.id) },
                    )
                }
                item(key = "scope") { StudyScopeNotice(kind) }
            }
        }
    }
}

/** Opening a topic previews its exact scope. Only the explicit start action records activity. */
@Composable
fun IslamicStudyCategoryScreen(
    kind: StudyKind,
    categoryId: String,
    vm: IslamicStudyViewModel,
    onBack: () -> Unit,
) {
    LaunchedEffect(kind, categoryId) { vm.onEvent(IslamicStudyEvent.OpenCategory(kind, categoryId)) }
    val state = vm.state
    val category = state.category?.takeIf { it.kind == kind && it.id == categoryId }
    val session = state.session?.takeIf { it.category.kind == kind && it.category.id == categoryId }
    Column(Modifier.fillMaxSize()) {
        BackBar(tr(kind.titleKey), onBack)
        when {
            state.loadFailed || (category == null && state.feedbackKey != null) -> TfErrorState(
                message = tr(state.feedbackKey ?: "study.load_failed"),
                retryLabel = tr("common.retry"),
                onRetry = { vm.onEvent(IslamicStudyEvent.OpenCategory(kind, categoryId)) },
            )
            category == null -> TfLoadingState(tr("study.loading"))
            else -> LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 116.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "heading") { StudyCategoryHeading(category) }
                if (state.feedbackKey != null) {
                    item(key = "feedback") { StudyFeedback(state.feedbackKey) }
                }
                when {
                    session == null -> {
                        item(key = "offer") {
                            val progress = vm.progress(category)
                            StudyStartCard(
                                kind = kind,
                                completedCount = progress?.completedItemIds?.size,
                                total = category.items.size,
                                onStart = { vm.onEvent(IslamicStudyEvent.Start) },
                            )
                        }
                        item(key = "preview-heading") { StudyPreviewHeading() }
                        items(category.items, key = { it.id }, contentType = { "study-preview" }) { item ->
                            StudyPreviewCard(item)
                        }
                    }
                    session.completed -> {
                        item(key = "completed") {
                            StudyCompletedCard(total = session.total)
                        }
                        item(key = "done") {
                            TfPrimaryButton(tr("common.done"), onBack, Modifier.fillMaxWidth())
                        }
                        item(key = "review") {
                            TfSecondaryButton(
                                label = tr("study.review"),
                                onClick = { vm.onEvent(IslamicStudyEvent.RestartReview) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    else -> {
                        item(key = "progress") {
                            StudyProgressIndicator(session.learnedCount, session.total)
                        }
                        session.currentItem?.let { card ->
                            item(key = "flashcard-${card.id}") {
                                StudyFlashcard(
                                    item = card,
                                    revealed = session.revealed,
                                    onReveal = { vm.onEvent(IslamicStudyEvent.Reveal) },
                                )
                            }
                            item(key = "actions-${card.id}") {
                                if (state.feedbackKey == "study.save_failed") {
                                    TfPrimaryButton(
                                        label = tr("common.retry"),
                                        onClick = { vm.onEvent(IslamicStudyEvent.RetryPending) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                } else if (session.revealed) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        TfPrimaryButton(
                                            label = tr("study.flashcard.learned"),
                                            onClick = { vm.onEvent(IslamicStudyEvent.Rate(learned = true)) },
                                            icon = "check",
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        TfSecondaryButton(
                                            label = tr("study.flashcard.again"),
                                            onClick = { vm.onEvent(IslamicStudyEvent.Rate(learned = false)) },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                } else {
                                    TfPrimaryButton(
                                        label = tr("study.flashcard.reveal"),
                                        onClick = { vm.onEvent(IslamicStudyEvent.Reveal) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                        if (state.feedbackKey == null) {
                            item(key = "saved") { StudySavedNotice() }
                        }
                    }
                }
                item(key = "scope") { StudyScopeNotice(kind) }
            }
        }
    }
}
