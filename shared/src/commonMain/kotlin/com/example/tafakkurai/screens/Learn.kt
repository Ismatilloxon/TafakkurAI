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
private fun learnViewModel(sessionKey: Int): LearnViewModel = viewModel(key = "learn:$sessionKey") {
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
                                    TfNavigationRow(title = lesson.title, onClick = onLesson)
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
                                        lesson.title,
                                        lesson.body.takeIf { it.isNotBlank() },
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
                                    TfText(lesson.title, T.body, c.label, maxLines = 2)
                                    if (lesson.body.isNotBlank()) {
                                        TfText(lesson.body, T.footnote, c.labelSecondary, maxLines = 2)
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
private fun Subject.localizedTitle(): String = titleKey?.let { tr(it) } ?: name

@Composable
@ReadOnlyComposable
private fun Subject.localizedDescription(): String = descriptionKey?.let { tr(it) } ?: native

@Composable
fun LessonScreen(sessionKey: Int, onBack: () -> Unit) {
    val vm = learnViewModel(sessionKey)
    val c = LocalTf.current
    val lesson = vm.selectedLesson
    val completion = vm.completion

    Column(Modifier.fillMaxSize()) {
        BackBar(lesson?.title ?: tr("learn.lesson.title"), onBack)
        when {
            vm.lessonLoading -> TfLoadingState(tr("learn.loading.lesson"), Modifier.weight(1f))
            vm.lessonErrorKey != null -> TfErrorState(
                message = tr(vm.lessonErrorKey!!),
                retryLabel = tr("common.retry"),
                onRetry = vm::retryLesson,
                modifier = Modifier.weight(1f),
            )
            lesson == null -> TfEmptyState(
                title = tr("learn.empty.lesson.title"),
                detail = tr("learn.empty.lesson.detail"),
                modifier = Modifier.weight(1f),
            )
            completion != null -> ScrollBody {
                Column(
                    Modifier.fillMaxWidth().padding(top = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IconBadge("checkCircle", c.green, size = 72, iconSize = 34)
                    TfText(tr("learn.completed.title"), color = c.fg, size = 22f, weight = FontWeight.Bold)
                    TfText(tr("learn.completed.detail"), color = c.fg2, size = 13f, lineHeight = 1.5f)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill(tr("learn.completed.xp", completion.xp), c.gold, c.gold.soft(0.16f))
                        Pill(tr("learn.completed.level", completion.level), c.purple, c.purple.soft(0.16f))
                    }
                    Pill(tr("learn.completed.streak", completion.streak), c.warn, c.warn.soft(0.16f))
                }
                Box(Modifier.padding(horizontal = HPAD.dp, vertical = 4.dp)) {
                    TfPrimaryButton(tr("learn.back_to_subject"), onBack, Modifier.fillMaxWidth())
                }
            }
            else -> ScrollBody {
                Column(
                    Modifier.padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Overline(tr("learn.lesson.number", lesson.orderIndex))
                    TfText(lesson.title, color = c.fg, size = 28f, family = Fonts.serif, lineHeight = 1.1f)
                    TfText(lesson.body, color = c.fg2, size = 15f, lineHeight = 1.65f, modifier = Modifier.padding(top = 4.dp))
                }
                vm.completionErrorKey?.let { errorKey ->
                    InsetCard {
                        TfText(tr(errorKey), color = c.danger, size = 13f, lineHeight = 1.45f)
                    }
                }
                Box(Modifier.padding(horizontal = HPAD.dp, vertical = 4.dp)) {
                    TfPrimaryButton(
                        label = tr(
                            when {
                                lesson.completed -> "learn.completed.title"
                                vm.completing -> "learn.completing"
                                else -> "learn.complete"
                            },
                        ),
                        onClick = vm::completeSelectedLesson,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !vm.completing && !lesson.completed,
                        icon = "checkCircle",
                    )
                }
            }
        }
    }
}
