package com.example.tafakkurai.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.learning.domain.LessonGuide
import com.example.tafakkurai.learning.domain.LessonPractice
import com.example.tafakkurai.learning.domain.LessonSourceRef
import com.example.tafakkurai.learning.domain.SeededLessonGuides
import com.example.tafakkurai.rememberUrlOpener
import com.example.tafakkurai.ui.Card
import com.example.tafakkurai.ui.Fonts
import com.example.tafakkurai.ui.IconBadge
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.Pill
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfShapes
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.BackBar
import com.example.tafakkurai.ui.soft
import com.example.tafakkurai.ui.components.TfArabic
import com.example.tafakkurai.ui.components.TfEmptyState
import com.example.tafakkurai.ui.components.TfErrorState
import com.example.tafakkurai.ui.components.TfLoadingState
import com.example.tafakkurai.ui.components.TfPlainButton
import com.example.tafakkurai.ui.components.TfPrimaryButton
import com.example.tafakkurai.ui.components.TfSecondaryButton
import com.example.tafakkurai.ui.components.TfSectionHeader
import com.example.tafakkurai.ui.components.TfTintedButton
import uz.tafakkur.domain.model.Gamification
import uz.tafakkur.domain.model.Lesson as DomainLesson

/** Seeded lessons resolve their words through the catalog; authored lessons keep backend text. */
@Composable
@ReadOnlyComposable
internal fun DomainLesson.localizedTitle(): String =
    SeededLessonGuides.forLesson(id)?.let { tr(it.titleKey) } ?: title

@Composable
@ReadOnlyComposable
internal fun DomainLesson.localizedSummary(): String =
    SeededLessonGuides.forLesson(id)?.let { tr(it.summaryKey) } ?: body

/**
 * One lesson, read top to bottom: what it teaches, where that comes from, what to do about it
 * today, a question to sit with, and then the single action that marks it complete.
 *
 * The practice button opens the feature that owns that practice; the lesson itself only records
 * that it was read, through the same replay-safe completion command as before.
 */
@Composable
fun LessonScreen(sessionKey: Int, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val vm = learnViewModel(sessionKey)
    val lesson = vm.selectedLesson
    val completion = vm.completion

    Column(Modifier.fillMaxSize()) {
        // The large serif title below already names the lesson; the bar says where it sits.
        BackBar(vm.selectedLessonSubject?.localizedTitle() ?: tr("learn.lesson.title"), onBack)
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
            completion != null -> LessonCompleted(
                completion = completion,
                next = vm.nextLesson,
                onNext = vm::openNextLesson,
                onBack = onBack,
            )
            // Keyed so moving to the next lesson starts it at the top, not mid-scroll.
            else -> key(lesson.id) {
                LessonBody(
                    lesson = lesson,
                    guide = SeededLessonGuides.forLesson(lesson.id),
                    position = vm.selectedLessonPosition,
                    total = vm.selectedSubjectLessonCount,
                    next = vm.nextLesson,
                    completing = vm.completing,
                    completionErrorKey = vm.completionErrorKey,
                    onComplete = vm::completeSelectedLesson,
                    onNext = vm::openNextLesson,
                    onBack = onBack,
                    onOpen = onOpen,
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.LessonBody(
    lesson: DomainLesson,
    guide: LessonGuide?,
    position: Int?,
    total: Int,
    next: DomainLesson?,
    completing: Boolean,
    completionErrorKey: String?,
    onComplete: () -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val c = LocalTf.current
    ScrollBody(gap = TfSpace.xxl.value.toInt()) {
        LessonHeader(lesson, guide, position, total)
        if (guide != null) {
            LessonParagraphs(tr("learn.section.idea"), guide.paragraphKeys.map { tr(it) })
            LessonSources(guide.sources)
            LessonPracticeCard(guide, onOpen)
            LessonReflection(guide, onOpen)
        } else if (lesson.body.isNotBlank()) {
            LessonParagraphs(tr("learn.section.idea"), listOf(lesson.body))
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = TfLayout.screenMargin),
            verticalArrangement = Arrangement.spacedBy(TfSpace.md),
        ) {
            completionErrorKey?.let { errorKey ->
                TfText(
                    tr(errorKey), T.footnote, c.danger,
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (!lesson.completed) {
                TfText(tr("learn.complete.hint"), T.footnote, c.labelSecondary)
                TfPrimaryButton(
                    label = tr(if (completing) "learn.completing" else "learn.complete"),
                    onClick = onComplete,
                    modifier = Modifier.fillMaxWidth(),
                    loading = completing,
                    icon = "checkCircle",
                )
            } else {
                LessonNextActions(next, onNext, onBack)
            }
        }
    }
}

@Composable
private fun LessonHeader(lesson: DomainLesson, guide: LessonGuide?, position: Int?, total: Int) {
    val c = LocalTf.current
    val meta = listOfNotNull(
        if (position != null && total > 0) {
            tr("learn.lesson.position", position, total)
        } else {
            tr("learn.lesson.number", lesson.orderIndex)
        },
        guide?.let { tr("learn.lesson.read_time", it.readMinutes) },
    ).joinToString(" · ")
    Column(
        Modifier.fillMaxWidth().padding(horizontal = TfLayout.screenMargin),
        verticalArrangement = Arrangement.spacedBy(TfSpace.sm),
    ) {
        TfText(meta, T.footnote, c.labelSecondary)
        TfText(
            lesson.localizedTitle(), color = c.label, size = 28f, family = Fonts.serif, lineHeight = 1.15f,
            modifier = Modifier.semantics { heading() },
        )
        val summary = lesson.localizedSummary()
        if (summary.isNotBlank() && guide != null) {
            TfText(summary, T.callout, c.labelSecondary)
        }
        if (lesson.completed) {
            Pill(
                text = tr("learn.status.completed"),
                color = c.green,
                soft = c.green.soft(0.16f),
                leading = { TfIcon("check", size = 12, color = c.green) },
            )
        }
    }
}

@Composable
private fun LessonParagraphs(header: String, paragraphs: List<String>) {
    val c = LocalTf.current
    Column {
        LessonSectionHeader(header)
        Column(
            Modifier.fillMaxWidth().padding(horizontal = TfLayout.screenMargin),
            verticalArrangement = Arrangement.spacedBy(TfSpace.md),
        ) {
            paragraphs.forEach { TfText(it, T.readingBody, c.label) }
        }
    }
}

@Composable
private fun LessonSources(sources: List<LessonSourceRef>) {
    val c = LocalTf.current
    val items = sources.mapNotNull { it.item }
    if (items.isEmpty()) return
    val openUrl = rememberUrlOpener()
    Column {
        LessonSectionHeader(tr("learn.section.sources"))
        Column(
            Modifier.fillMaxWidth().padding(horizontal = TfLayout.screenMargin),
            verticalArrangement = Arrangement.spacedBy(TfSpace.md),
        ) {
            items.forEach { item ->
                Card(Modifier.fillMaxWidth()) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        TfArabic(
                            text = item.arabic,
                            sizeSp = 22f,
                            color = c.label,
                            lineHeightMultiplier = 1.9f,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    TfText(
                        tr(item.meaningKey), T.subheadline, c.labelSecondary,
                        Modifier.padding(top = TfSpace.sm),
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(top = TfSpace.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TfText(tr(item.sourceLabel), T.footnote, c.labelTertiary, Modifier.weight(1f))
                        TfPlainButton(tr("study.source.open"), { openUrl(item.sourceUrl) })
                    }
                }
            }
            TfText(tr("study.scope"), T.footnote, c.labelTertiary)
        }
    }
}

@Composable
private fun LessonPracticeCard(guide: LessonGuide, onOpen: (String) -> Unit) {
    val c = LocalTf.current
    Column {
        LessonSectionHeader(tr("learn.section.practice"))
        Card(Modifier.fillMaxWidth().padding(horizontal = TfLayout.screenMargin)) {
            Column(verticalArrangement = Arrangement.spacedBy(TfSpace.md)) {
                guide.stepKeys.forEachIndexed { index, stepKey ->
                    val step = tr(stepKey)
                    val number = (index + 1).toString()
                    val stepA11y = tr("learn.practice.step_a11y", number, step)
                    Row(
                        Modifier.fillMaxWidth().clearAndSetSemantics {
                            contentDescription = stepA11y
                        },
                        horizontalArrangement = Arrangement.spacedBy(TfSpace.md),
                    ) {
                        Box(
                            Modifier
                                .size(24.dp)
                                .clip(TfShapes.full)
                                .background(c.accent.soft(0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            TfText(number, T.footnoteEmphasized, c.accent)
                        }
                        TfText(step, T.body, c.label, Modifier.weight(1f))
                    }
                }
                TfTintedButton(
                    label = tr(guide.practice.labelKey),
                    onClick = { onOpen(guide.practice.route) },
                    modifier = Modifier.fillMaxWidth().padding(top = TfSpace.xs),
                    icon = guide.practice.icon,
                )
            }
        }
    }
}

@Composable
private fun LessonReflection(guide: LessonGuide, onOpen: (String) -> Unit) {
    val c = LocalTf.current
    Column {
        LessonSectionHeader(tr("learn.section.reflect"))
        Card(Modifier.fillMaxWidth().padding(horizontal = TfLayout.screenMargin)) {
            TfText(tr(guide.reflectionKey), T.readingBody, c.label)
            // A reflection lesson already offers the journal as its practice; one door is enough.
            if (guide.practice != LessonPractice.REFLECTION) {
                Box(Modifier.padding(top = TfSpace.sm)) {
                    TfPlainButton(
                        tr("learn.reflect.write"),
                        { onOpen(LessonPractice.REFLECTION.route) },
                        icon = LessonPractice.REFLECTION.icon,
                    )
                }
            }
        }
    }
}

@Composable
private fun LessonNextActions(next: DomainLesson?, onNext: () -> Unit, onBack: () -> Unit) {
    val c = LocalTf.current
    if (next != null) {
        TfText(tr("learn.next.title", next.localizedTitle()), T.footnote, c.labelSecondary)
        TfPrimaryButton(tr("learn.next"), onNext, Modifier.fillMaxWidth(), icon = "chevronRight")
        TfSecondaryButton(tr("learn.back_to_subject"), onBack, Modifier.fillMaxWidth())
    } else {
        TfText(tr("learn.subject.finished"), T.footnote, c.labelSecondary)
        TfPrimaryButton(tr("learn.back_to_subject"), onBack, Modifier.fillMaxWidth())
    }
}

@Composable
private fun LessonSectionHeader(text: String) {
    TfSectionHeader(text, Modifier.semantics { heading() })
}

@Composable
private fun ColumnScope.LessonCompleted(
    completion: Gamification,
    next: DomainLesson?,
    onNext: () -> Unit,
    onBack: () -> Unit,
) {
    val c = LocalTf.current
    ScrollBody {
        Column(
            Modifier.fillMaxWidth().padding(top = 24.dp, start = TfLayout.screenMargin, end = TfLayout.screenMargin),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconBadge("checkCircle", c.green, size = 72, iconSize = 34)
            TfText(
                tr("learn.completed.title"), color = c.fg, size = 22f, weight = FontWeight.Bold,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            TfText(tr("learn.completed.detail"), color = c.fg2, size = 13f, lineHeight = 1.5f)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(tr("learn.completed.xp", completion.xp), c.gold, c.gold.soft(0.16f))
                Pill(tr("learn.completed.level", completion.level), c.purple, c.purple.soft(0.16f))
            }
            Pill(tr("learn.completed.streak", completion.streak), c.warn, c.warn.soft(0.16f))
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = TfLayout.screenMargin),
            verticalArrangement = Arrangement.spacedBy(TfSpace.md),
        ) {
            LessonNextActions(next, onNext, onBack)
        }
    }
}

