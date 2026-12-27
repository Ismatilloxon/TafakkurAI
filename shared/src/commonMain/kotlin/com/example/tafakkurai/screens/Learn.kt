package com.example.tafakkurai.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tafakkurai.*
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.*
import com.example.tafakkurai.ui.components.LocalFloatingTabInset
import com.example.tafakkurai.ui.components.TfEmptyState
import com.example.tafakkurai.ui.components.TfErrorState
import com.example.tafakkurai.ui.components.TfLoadingState
import com.example.tafakkurai.ui.components.TfPrimaryButton
import com.example.tafakkurai.vm.LearnViewModel
import org.koin.mp.KoinPlatform.getKoin
import androidx.compose.foundation.lazy.itemsIndexed
import com.example.tafakkurai.ui.components.TfNavigationRow
import com.example.tafakkurai.ui.components.TfPlainRow
import com.example.tafakkurai.ui.components.TfSection
import com.example.tafakkurai.ui.components.TfCustomRow
import com.example.tafakkurai.ui.components.TfSectionHeader
import com.example.tafakkurai.ui.tfPressableSurface
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.layout.padding
import com.example.tafakkurai.ui.TfShapes

@Composable
internal fun learnViewModel(sessionKey: Int): LearnViewModel = viewModel(key = "learn:$sessionKey") {
    LearnViewModel(
        getKoin().get(),
        getKoin().get(),
        getKoin().get(),
        getKoin().get(),
        getKoin().get(),
        getKoin().get(),
    )
}

@Composable
fun LearnScreen(
    sessionKey: Int,
    onLesson: () -> Unit,
    onSubject: (String) -> Unit,
    onFlashcards: () -> Unit,
) {
    val vm = learnViewModel(sessionKey)
    val c = LocalTf.current
    Column(Modifier.fillMaxSize()) {
        LargeTitle(tr("learn.title"))
        TfSection(separatorInset = TfLayout.separatorInsetWithIcon) {
            item {
                TfNavigationRow(
                    title = tr("learn.flashcards.title"),
                    onClick = onFlashcards,
                    detail = tr("learn.flashcards.detail"),
                    icon = "bookOpen",
                    iconTint = c.accent,
                )
            }
        }
        when {
            vm.subjectsLoading && vm.subjects.isEmpty() -> TfLoadingState(
                tr("learn.loading.subjects"),
                Modifier.weight(1f),
            )
            vm.subjectsErrorKey != null && vm.subjects.isEmpty() -> TfErrorState(
                message = tr(vm.subjectsErrorKey!!),
                retryLabel = tr("common.retry"),
                onRetry = vm::loadSubjects,
                modifier = Modifier.weight(1f),
            )
            vm.subjects.isEmpty() -> TfEmptyState(
                title = tr("learn.empty.subjects.title"),
                detail = tr("learn.empty.subjects.detail"),
                modifier = Modifier.weight(1f),
            )
            // One grouped list, the way the platform builds Settings: the sections carry their
            // own gaps, so the rows of a group share edges instead of floating apart.
            else -> LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 116.dp + LocalFloatingTabInset.current),
            ) {
                vm.selectedLesson?.takeIf { vm.completion == null }?.let { lesson ->
                    item(key = "resume:${lesson.id}", contentType = "resume") {
                        Column {
                            Spacer(Modifier.height(TfLayout.sectionGap))
                            TfSection(header = tr("learn.resume.label")) {
                                item {
                                    TfNavigationRow(
                                        title = lesson.localizedTitle(),
                                        onClick = onLesson,
                                        detail = vm.selectedLessonSubject?.localizedTitle(),
                                    )
                                }
                            }
                        }
                    }
                }
                item(key = "subjects-heading", contentType = "heading") {
                    Column {
                        Spacer(Modifier.height(TfLayout.sectionGap))
                        TfSectionHeader(tr("learn.subjects.title"))
                    }
                }
                itemsIndexed(vm.subjects, key = { _, s -> s.id }, contentType = { _, _ -> "subject" }) { index, subject ->
                    // Inset like every other group on the screen, and clipped at the two ends so
                    // the rows read as one card rather than as full-bleed slabs with gaps.
                    TfPlainRow(
                        modifier = Modifier
                            .padding(horizontal = HPAD.dp)
                            .clip(
                                when {
                                    vm.subjects.size == 1 -> TfShapes.group
                                    index == 0 -> TfShapes.groupTop
                                    index == vm.subjects.lastIndex -> TfShapes.groupBottom
                                    else -> RectangleShape
                                },
                            ),
                        last = index == vm.subjects.lastIndex,
                        separatorInset = TfLayout.separatorInsetWithIcon,
                    ) {
                        SubjectRow(subject) { onSubject(subject.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubjectRow(s: Subject, onOpen: () -> Unit) {
    val c = LocalTf.current
    // The subject's own accent tints its glyph tile, the way the platform tints the icon of a
    // settings row. It draws no card: the list is the group.
    TfNavigationRow(
        title = s.localizedTitle(),
        onClick = onOpen,
        detail = s.localizedDescription().takeIf { it.isNotBlank() },
        detailMaxLines = 2,
        icon = s.icon,
        iconTint = c.named(if (s.accent == "blue") "cyan" else s.accent),
    )
}

// ── Subject detail ───────────────────────────────────────────────────────────
@Composable
fun SubjectScreen(
    subjectId: String,
    sessionKey: Int,
    onBack: () -> Unit,
    onLesson: () -> Unit,
    onFlashcards: () -> Unit,
) {
    val vm = learnViewModel(sessionKey)
    val c = LocalTf.current
    val subject = vm.subjects.firstOrNull { it.id == subjectId }
    val subjectTitle = subject?.localizedTitle()
    val subjectDescription = subject?.localizedDescription().orEmpty()
    val col = c.cyan
    LaunchedEffect(subjectId) { vm.openSubject(subjectId) }

    Column(Modifier.fillMaxSize()) {
        BackBar(subjectTitle ?: tr("learn.subject.title"), onBack)
        when {
            vm.lessonsLoading -> TfLoadingState(tr("learn.loading.lessons"), Modifier.weight(1f))
            vm.lessonsErrorKey != null -> TfErrorState(
                message = tr(vm.lessonsErrorKey!!),
                retryLabel = tr("common.retry"),
                onRetry = vm::retryLessons,
                modifier = Modifier.weight(1f),
            )
            else -> LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(top = 12.dp, bottom = 116.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                subject?.let { realSubject ->
                    // The subject itself is the page's own summary, not a row to tap: its name is
                    // already the title of the screen, so this states what the subject covers and
                    // nothing more.
                    item(key = "subject:${realSubject.id}", contentType = "subject-summary") {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = TfLayout.screenMargin),
                            verticalArrangement = Arrangement.spacedBy(TfSpace.xs),
                        ) {
                            TfText(subjectTitle ?: realSubject.name, T.title3, c.label)
                            if (subjectDescription.isNotBlank()) {
                                TfText(subjectDescription, T.subheadline, c.labelSecondary)
                            }
                            if (vm.lessons.isNotEmpty()) {
                                val done = vm.lessons.count { it.completed }
                                Spacer(Modifier.height(TfSpace.sm))
                                ProgressBar(done.toFloat() / vm.lessons.size, c.accent)
                                TfText(
                                    tr("learn.subject.progress", done, vm.lessons.size),
                                    T.footnote,
                                    c.labelSecondary,
                                )
                            }
                        }
                    }
                }
                item(key = "flashcards", contentType = "action") {
                    TfSection(separatorInset = TfLayout.separatorInsetWithIcon) {
                        item {
                            TfNavigationRow(
                                title = tr("learn.flashcards.title"),
                                onClick = onFlashcards,
                                detail = tr("learn.flashcards.detail"),
                                icon = "bookOpen",
                                iconTint = col,
                            )
                        }
                    }
                }
                item(key = "lessons-heading", contentType = "heading") {
                    TfSectionHeader(tr("learn.lessons.title"))
                }
                if (vm.lessons.isEmpty()) {
                    item(key = "lessons-empty", contentType = "empty") {
                        TfEmptyState(
                            title = tr("learn.empty.lessons.title"),
                            detail = tr("learn.empty.lessons.detail"),
                        )
                    }
                } else {
                    itemsIndexed(
                        vm.lessons,
                        key = { _, lesson -> lesson.id },
                        contentType = { _, _ -> "lesson" },
                    ) { index, lesson ->
                        // Lessons run in order, so they run as one list: the number leads, the
                        // title and first line follow, and a finished lesson is marked with the
                        // platform's checkmark in place of its disclosure.
                        val title = lesson.localizedTitle()
                        val summary = lesson.localizedSummary()
                        val completedLabel = tr("learn.status.completed")
                        TfPlainRow(
                            modifier = Modifier
                                .padding(horizontal = HPAD.dp)
                                .clip(
                                    when {
                                        vm.lessons.size == 1 -> TfShapes.group
                                        index == 0 -> TfShapes.groupTop
                                        index == vm.lessons.lastIndex -> TfShapes.groupBottom
                                        else -> RectangleShape
                                    },
                                ),
                            last = index == vm.lessons.lastIndex,
                            separatorInset = TfLayout.separatorInsetWithIcon,
                        ) {
                            TfCustomRow(
                                modifier = Modifier.tfPressableSurface(
                                    onClick = {
                                        vm.openLesson(lesson.id)
                                        onLesson()
                                    },
                                    resting = c.surface,
                                    contentDescription = listOfNotNull(
                                        tr("learn.lesson.number", lesson.orderIndex),
                                        title,
                                        summary.takeIf { it.isNotBlank() },
                                        completedLabel.takeIf { lesson.completed },
                                    ).joinToString(". "),
                                ),
                                minHeight = TfLayout.rowHeightSubtitle,
                            ) {
                                Box(
                                    Modifier.width(TfSpace.xxl),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    TfText(lesson.orderIndex.toString(), T.numeric, c.labelSecondary)
                                }
                                Spacer(Modifier.width(TfSpace.md))
                                Column(
                                    Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    TfText(title, T.body, c.label, maxLines = 2)
                                    if (summary.isNotBlank()) {
                                        TfText(summary, T.footnote, c.labelSecondary, maxLines = 2)
                                    }
                                }
                                TfIcon(
                                    if (lesson.completed) "check" else "chevronRight",
                                    size = if (lesson.completed) 17 else 14,
                                    color = if (lesson.completed) c.accent else c.labelTertiary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
@ReadOnlyComposable
internal fun Subject.localizedTitle(): String = titleKey?.let { tr(it) } ?: name

@Composable
@ReadOnlyComposable
private fun Subject.localizedDescription(): String = descriptionKey?.let { tr(it) } ?: native
