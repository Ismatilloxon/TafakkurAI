package com.example.tafakkurai.learning.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.learning.domain.StudyCategory
import com.example.tafakkurai.learning.domain.StudyItem
import com.example.tafakkurai.learning.domain.StudyKind
import com.example.tafakkurai.rememberUrlOpener
import com.example.tafakkurai.ui.Card
import com.example.tafakkurai.ui.Fonts
import com.example.tafakkurai.ui.IconBadge
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.Overline
import com.example.tafakkurai.ui.ProgressBar
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.components.TfPrimaryButton
import com.example.tafakkurai.ui.components.TfSecondaryButton

@Composable
internal fun StudyIntroduction(kind: StudyKind) {
    val c = LocalTf.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TfText(tr(kind.titleKey), color = c.fg, size = 27f, weight = FontWeight.Bold, family = Fonts.display)
        TfText(tr("study.${kind.id}.detail"), color = c.fg2, size = 14f, lineHeight = 1.5f)
    }
}

@Composable
internal fun StudyCategoryRow(category: StudyCategory, completedCount: Int?, onOpen: () -> Unit) {
    val c = LocalTf.current
    val label = tr("study.category.open_a11y", tr(category.titleKey))
    Card(
        modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).semantics {
            role = Role.Button
            contentDescription = label
        },
        onClick = onOpen,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(category.icon, c.purple, size = 42)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TfText(tr(category.titleKey), color = c.fg, size = 16f, weight = FontWeight.SemiBold)
                TfText(tr("study.category.count", category.items.size), color = c.fg3, size = 12f)
                if (completedCount != null) {
                    TfText(tr("study.progress", completedCount, category.items.size), color = c.green, size = 12f)
                }
            }
            TfIcon("chevronRight", size = 18, color = c.fg3)
        }
    }
}

@Composable
internal fun StudyCategoryHeading(category: StudyCategory) {
    val c = LocalTf.current
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        IconBadge(category.icon, c.purple, size = 46, iconSize = 23)
        TfText(tr(category.titleKey), color = c.fg, size = 26f, weight = FontWeight.Bold, family = Fonts.display)
        TfText(tr("study.category.count", category.items.size), color = c.fg3, size = 13f)
    }
}

@Composable
internal fun StudyStartCard(kind: StudyKind, completedCount: Int?, total: Int, onStart: () -> Unit) {
    val c = LocalTf.current
    Card(Modifier.fillMaxWidth()) {
        if (kind == StudyKind.ARABIC) {
            TfText(tr("study.arabic.offer.title"), color = c.fg, size = 18f, weight = FontWeight.SemiBold)
            TfText(
                tr("study.arabic.offer.detail"), color = c.fg2, size = 13f, lineHeight = 1.5f,
                modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
            )
        }
        if (completedCount != null) {
            StudyProgressIndicator(completedCount, total)
        }
        TfText(
            tr("study.start.detail"), color = c.fg2, size = 13f, lineHeight = 1.5f,
            modifier = Modifier.padding(top = if (completedCount == null) 0.dp else 12.dp),
        )
        val labelKey = when {
            completedCount == null -> "study.start"
            completedCount >= total -> "study.review"
            else -> "study.resume"
        }
        TfPrimaryButton(tr(labelKey), onStart, Modifier.fillMaxWidth().padding(top = 16.dp), icon = "play")
    }
}

@Composable
internal fun StudyProgressIndicator(learned: Int, total: Int) {
    val c = LocalTf.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TfText(tr("study.progress", learned, total), color = c.purple, size = 13f, weight = FontWeight.SemiBold)
        ProgressBar(
            value = if (total > 0) learned.toFloat() / total else 0f,
            color = c.purple,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun StudyPreviewHeading() {
    Overline(tr("study.preview.title"))
}

@Composable
internal fun StudyPreviewCard(item: StudyItem) {
    val c = LocalTf.current
    Card(Modifier.fillMaxWidth()) {
        StudyArabicText(item.arabic, large = false)
        TfText(tr(item.meaningKey), color = c.fg2, size = 14f, lineHeight = 1.5f, modifier = Modifier.padding(top = 12.dp))
        StudySource(item)
    }
}

@Composable
internal fun StudyFlashcard(item: StudyItem, revealed: Boolean, onReveal: () -> Unit) {
    val c = LocalTf.current
    val a11y = tr("study.flashcard.reveal_a11y")
    val face = tr(if (revealed) "study.flashcard.back" else "study.flashcard.front")
    Card(
        modifier = Modifier.fillMaxWidth().heightIn(min = 250.dp).semantics {
            stateDescription = face
            if (!revealed) { role = Role.Button; contentDescription = a11y }
        },
        onClick = if (revealed) null else onReveal,
        pad = 22,
        radius = 22,
    ) {
        Overline(tr("study.flashcard.front"), c.purple)
        Column(
            Modifier.fillMaxWidth().padding(vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            StudyArabicText(item.arabic, large = true)
            if (revealed) {
                item.transliterationKey?.let { key ->
                    TfText(tr(key), color = c.gold, size = 16f, lineHeight = 1.5f)
                }
                Overline(tr("study.flashcard.back"), c.purple)
                TfText(
                    tr(item.meaningKey), color = c.fg, size = 19f, lineHeight = 1.55f,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            } else {
                TfText(tr("study.flashcard.hint"), color = c.fg3, size = 13f, lineHeight = 1.5f)
            }
        }
        StudySource(item)
    }
}

@Composable
private fun StudyArabicText(text: String, large: Boolean) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        TfText(
            text, color = LocalTf.current.fg, size = if (large) 29f else 23f,
            family = Fonts.serif, lineHeight = 1.7f, align = TextAlign.Right,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun StudySource(item: StudyItem) {
    val c = LocalTf.current
    val openUrl = rememberUrlOpener()
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        TfText(tr("study.source", tr(item.sourceLabel)), color = c.fg3, size = 11.5f, lineHeight = 1.5f)
        TfSecondaryButton(tr("study.source.open"), { openUrl(item.sourceUrl) }, Modifier.fillMaxWidth())
    }
}

@Composable
internal fun StudyCompletedCard(total: Int) {
    val c = LocalTf.current
    Card(Modifier.fillMaxWidth(), pad = 24) {
        IconBadge("checkCircle", c.green, size = 64, iconSize = 30)
        TfText(
            tr("study.completed.title"), color = c.fg, size = 25f, family = Fonts.display,
            weight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp),
        )
        TfText(
            tr("study.completed.detail", total), color = c.fg2, size = 14f, lineHeight = 1.5f,
            modifier = Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
internal fun StudyScopeNotice(kind: StudyKind) {
    TfText(
        tr(if (kind == StudyKind.ARABIC) "study.arabic.scope" else "study.scope"),
        color = LocalTf.current.fg3, size = 12f, lineHeight = 1.5f,
    )
}

@Composable
internal fun StudySavedNotice() {
    TfText(tr("study.session.saved"), color = LocalTf.current.fg3, size = 12f, lineHeight = 1.5f)
}

@Composable
internal fun StudyFeedback(key: String) {
    TfText(
        tr(key), color = LocalTf.current.danger, size = 13f, lineHeight = 1.5f,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}
