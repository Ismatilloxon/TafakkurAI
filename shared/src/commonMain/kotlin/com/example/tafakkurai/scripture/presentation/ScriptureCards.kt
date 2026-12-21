package com.example.tafakkurai.scripture.presentation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.scripture.domain.AyahReading
import com.example.tafakkurai.scripture.domain.HadithReading
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.Overline
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfMotion
import com.example.tafakkurai.ui.TfRadius
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.components.TfArabic
import com.example.tafakkurai.ui.rememberReducedMotionState
import com.example.tafakkurai.ui.soft
import com.example.tafakkurai.ui.tfPressable

/**
 * The two scripture cards, and the surface they share.
 *
 * Both are composed from the kit — [TfArabic] for every Arabic string, the token scale for
 * every measurement, [LocalTf] for every colour — so they follow the theme the reader picked,
 * light or dark, without a single literal of their own. The only thing local to this file is
 * the arrangement: a quiet gradient, a star field, scripture, its meaning, its citation, and
 * four controls.
 */

/**
 * The shared container: themed gradient, star field, grouped-card radius.
 *
 * Not clickable as a whole. Each card carries an explicit "open" row instead, so the four
 * controls inside it are not islands inside one giant tap target — a reader who misses the
 * bookmark glyph by 3pt should not silently navigate away from the verse.
 */
@Composable
private fun ScriptureSurface(
    accent: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalTf.current
    // Two stops, both derived from the theme's own surface and accent, so a palette change
    // carries the card with it instead of leaving one screen in last season's colours. The
    // accent is composited onto the surface rather than drawn over it, so the gradient is
    // opaque and the card does not reveal whatever happens to be scrolling underneath.
    val gradient = Brush.verticalGradient(
        listOf(
            c.surface,
            accent.soft(if (c.isLight) 0.07f else 0.10f).compositeOver(c.surface),
        ),
    )
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TfRadius.group))
            .background(gradient)
            .islamicStarField(accent),
        content = content,
    )
}

/**
 * The refresh / bookmark / copy / share row.
 *
 * Icon buttons at the full touch target, each with its own spoken label — a row of four unlabelled
 * glyphs is four unidentifiable controls to a screen reader. Bookmark states its *result*
 * ("Keep this verse" / "Remove from kept verses"), because a toggle that only names itself
 * leaves the reader guessing which way it is currently set.
 */
@Composable
private fun ScriptureActions(
    bookmarked: Boolean,
    bookmarkAddLabel: String,
    bookmarkRemoveLabel: String,
    refreshLabel: String,
    copyLabel: String,
    shareLabel: String,
    accent: Color,
    onRefresh: () -> Unit,
    onBookmark: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
) {
    val c = LocalTf.current
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TfSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ScriptureAction("refresh", refreshLabel, accent, onRefresh)
        ScriptureAction(
            icon = "bookmark",
            label = if (bookmarked) bookmarkRemoveLabel else bookmarkAddLabel,
            tint = if (bookmarked) c.gold else accent,
            onClick = onBookmark,
            filled = bookmarked,
        )
        ScriptureAction("copy", copyLabel, accent, onCopy)
        ScriptureAction("share", shareLabel, accent, onShare)
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun ScriptureAction(
    icon: String,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    filled: Boolean = false,
) {
    val c = LocalTf.current
    Box(
        Modifier
            .size(TfLayout.touchTarget)
            .clip(CircleShape)
            .then(if (filled) Modifier.background(c.gold.soft(0.16f)) else Modifier)
            .tfPressable(onClick, contentDescription = label),
        contentAlignment = Alignment.Center,
    ) { TfIcon(icon, size = 19, color = tint) }
}

/**
 * Crossfades the content when the reference changes.
 *
 * Keyed by the reference rather than by a counter so a refresh that happens to pick the same
 * verse does not animate — nothing changed, and a transition would say something did. Reduce
 * Motion drops the slide and keeps the fade.
 */
@Composable
private fun ScriptureTransition(
    reference: String,
    content: @Composable (String) -> Unit,
) {
    val reduced = rememberReducedMotionState()
    AnimatedContent(
        targetState = reference,
        transitionSpec = {
            if (reduced) {
                fadeIn(TfMotion.fade()) togetherWith fadeOut(TfMotion.fade())
            } else {
                (fadeIn(TfMotion.enter()) + slideInVertically(TfMotion.enter()) { it / 12 })
                    .togetherWith(fadeOut(TfMotion.exit()) + slideOutVertically(TfMotion.exit()) { -it / 12 })
            }
        },
        label = "scripture",
    ) { shown -> content(shown) }
}

// ── Verse of the moment ──────────────────────────────────────────────────────

/**
 * One ayah: Arabic, the reader's translation, the citation and its sources.
 *
 * The translation is shown only when the selected published edition has actually been cached
 * for this ayah. When it has not, the card says so in the reader's language — it never falls
 * back to another language's translation, to a transliteration of the Arabic, or to anything
 * this app generated.
 */
@Composable
fun AyahCard(
    reading: AyahReading,
    arabicSourceLabel: String,
    fetchingTranslation: Boolean,
    translationUnavailableOffline: Boolean,
    onRefresh: () -> Unit,
    onBookmark: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalTf.current
    val accent = c.gold
    val citation = tr(
        "scripture.ayah.citation",
        reading.surahNameLatin, reading.surahNumber, reading.ayahNumber,
    )
    ScriptureSurface(accent, modifier) {
        Column(
            Modifier.padding(TfSpace.lg),
            verticalArrangement = Arrangement.spacedBy(TfSpace.md),
        ) {
            ScriptureHeader(
                overline = tr("scripture.ayah.title"),
                trailing = citation,
                icon = "book",
                accent = accent,
            )
            ScriptureTransition(reading.reference) {
                Column(verticalArrangement = Arrangement.spacedBy(TfSpace.md)) {
                    // The surah's own name in Arabic, above its verse. Hidden from assistive
                    // technology: the citation line already names the surah in the reader's
                    // language, and reading it twice in two scripts helps nobody.
                    TfArabic(
                        text = reading.surahNameArabic,
                        sizeSp = 15f,
                        color = accent.soft(0.85f),
                        lineHeightMultiplier = 1.3f,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    // A long ayah is allowed to be long. No maxLines, no ellipsis: truncating
                    // scripture mid-sentence is worse than a tall card, and the Today screen
                    // scrolls.
                    TfArabic(
                        text = reading.arabic,
                        sizeSp = 23f,
                        color = c.label,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TranslationBlock(
                        translation = reading.translation,
                        sourceLabel = reading.translationSourceLabel,
                        fetching = fetchingTranslation,
                        unavailableOffline = translationUnavailableOffline,
                    )
                }
            }
            TfText(
                text = tr("scripture.ayah.source", arabicSourceLabel),
                style = T.caption2,
                color = c.labelTertiary,
                modifier = Modifier.fillMaxWidth(),
            )
            ScriptureActions(
                bookmarked = reading.bookmarked,
                bookmarkAddLabel = tr("scripture.action.bookmark_ayah"),
                bookmarkRemoveLabel = tr("scripture.action.unbookmark_ayah"),
                refreshLabel = tr("scripture.action.refresh_ayah"),
                copyLabel = tr("scripture.action.copy_ayah"),
                shareLabel = tr("scripture.action.share_ayah"),
                accent = accent,
                onRefresh = onRefresh,
                onBookmark = onBookmark,
                onCopy = onCopy,
                onShare = onShare,
            )
            ScriptureOpenRow(tr("scripture.ayah.open"), accent, onOpen)
        }
    }
}

@Composable
private fun TranslationBlock(
    translation: String?,
    sourceLabel: String?,
    fetching: Boolean,
    unavailableOffline: Boolean,
) {
    val c = LocalTf.current
    when {
        translation != null -> Column(verticalArrangement = Arrangement.spacedBy(TfSpace.xs)) {
            TfText(translation, T.translation, c.labelSecondary, Modifier.fillMaxWidth())
            sourceLabel?.let {
                TfText(tr("scripture.ayah.translator", it), T.caption2, c.labelTertiary)
            }
        }
        // Loading, offline and "never cached" are three different facts and read as three
        // different lines. A spinner where a translation belongs would imply one is coming
        // even when the device knows it is not.
        fetching -> TfText(tr("scripture.translation.loading"), T.footnote, c.labelTertiary)
        unavailableOffline -> TfText(tr("scripture.translation.offline"), T.footnote, c.labelTertiary)
        else -> TfText(tr("scripture.translation.unavailable"), T.footnote, c.labelTertiary)
    }
}

// ── Hadith of the moment ─────────────────────────────────────────────────────

/**
 * One report from the verified library: its Arabic, the app's own localized study summary, the
 * narrator where the attribution has been checked, and the collection with its report number.
 *
 * The scope notice is part of the card, not a footnote behind a disclosure: the meaning shown
 * is a study summary of the indicated teaching, and a reader must be able to see that without
 * tapping anything.
 */
@Composable
fun HadithCard(
    reading: HadithReading,
    onRefresh: () -> Unit,
    onBookmark: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalTf.current
    val accent = c.purple
    ScriptureSurface(accent, modifier) {
        Column(
            Modifier.padding(TfSpace.lg),
            verticalArrangement = Arrangement.spacedBy(TfSpace.md),
        ) {
            ScriptureHeader(
                overline = tr("scripture.hadith.title"),
                trailing = reading.sourceLabel,
                icon = "bookOpen",
                accent = accent,
            )
            ScriptureTransition(reading.reference) {
                Column(verticalArrangement = Arrangement.spacedBy(TfSpace.md)) {
                    TfArabic(
                        text = reading.arabic,
                        sizeSp = 21f,
                        color = c.label,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TfText(reading.meaning, T.translation, c.labelSecondary, Modifier.fillMaxWidth())
                    reading.narrator?.let {
                        TfText(tr("scripture.hadith.narrator", it), T.footnote, c.labelSecondary)
                    }
                }
            }
            TfText(
                text = tr("scripture.hadith.scope"),
                style = T.caption2,
                color = c.labelTertiary,
                modifier = Modifier.fillMaxWidth(),
            )
            ScriptureActions(
                bookmarked = reading.bookmarked,
                bookmarkAddLabel = tr("scripture.action.bookmark_hadith"),
                bookmarkRemoveLabel = tr("scripture.action.unbookmark_hadith"),
                refreshLabel = tr("scripture.action.refresh_hadith"),
                copyLabel = tr("scripture.action.copy_hadith"),
                shareLabel = tr("scripture.action.share_hadith"),
                accent = accent,
                onRefresh = onRefresh,
                onBookmark = onBookmark,
                onCopy = onCopy,
                onShare = onShare,
            )
            ScriptureOpenRow(tr("scripture.hadith.open"), accent, onOpen)
        }
    }
}

// ── Shared pieces ────────────────────────────────────────────────────────────

@Composable
private fun ScriptureHeader(overline: String, trailing: String, icon: String, accent: Color) {
    val c = LocalTf.current
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TfSpace.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TfIcon(icon, size = 15, color = accent)
        Overline(overline, accent)
        Spacer(Modifier.weight(1f))
        TfText(trailing, T.caption1, c.labelSecondary, maxLines = 1)
    }
}

@Composable
private fun ScriptureOpenRow(label: String, accent: Color, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TfRadius.control))
            .tfPressable(onOpen, contentDescription = label)
            .padding(vertical = TfSpace.sm),
        horizontalArrangement = Arrangement.spacedBy(TfSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TfText(label, T.footnote.copy(fontWeight = FontWeight.SemiBold), accent)
        TfIcon("chevronRight", size = 14, color = accent)
    }
}

/**
 * What either card shows when the rotation has nothing to show.
 *
 * Named states, not an empty box: "no verse yet" after a fresh install with no network is a
 * different problem from "the hadith library is empty", and only the first one is fixed by
 * going online.
 */
@Composable
fun ScriptureUnavailableCard(
    titleKey: String,
    messageKey: String,
    accent: Color,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalTf.current
    ScriptureSurface(accent, modifier) {
        Column(
            Modifier.padding(TfSpace.lg),
            verticalArrangement = Arrangement.spacedBy(TfSpace.sm),
        ) {
            Overline(tr(titleKey), accent)
            TfText(tr(messageKey), T.footnote, c.labelSecondary, Modifier.fillMaxWidth())
            Spacer(Modifier.height(TfSpace.xxs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScriptureAction("refresh", tr("common.retry"), accent, onRetry)
                TfText(tr("common.retry"), T.footnote, accent)
            }
        }
    }
}

/** Centre-aligned caption used by the detail screens under a verse. */
@Composable
internal fun ScriptureCaption(text: String) {
    TfText(
        text = text,
        style = T.caption2,
        color = LocalTf.current.labelTertiary,
        align = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}
