package com.example.tafakkurai.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.ProgressBar
import com.example.tafakkurai.ui.TfActivityIndicator
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfMotion
import com.example.tafakkurai.ui.TfShapes
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.drawHairline
import com.example.tafakkurai.ui.hairlineThickness
import com.example.tafakkurai.ui.tfPressable
import com.example.tafakkurai.ui.tfPressableSurface
import com.example.tafakkurai.ui.TfHaptic
import com.example.tafakkurai.ui.rememberHaptics

// ─────────────────────────────────────────────────────────────────────────────
// The grouped list.
//
// This is the product's main structural component, and the answer to the stack
// of individually-bordered cards that preceded it. A section is one rounded
// surface holding rows that share an edge, separated by inset hairlines — the
// construction every list in Settings, Reminders and Health is built from. It
// gives a screen a single left-hand column to read down, instead of a column of
// boxes each announcing its own boundary.
// ─────────────────────────────────────────────────────────────────────────────

/** Collects the rows of a [TfSection] so the section can place separators between them. */
@Stable
class TfSectionScope internal constructor() {
    internal val items = mutableListOf<@Composable () -> Unit>()

    /** Adds one row. */
    fun item(content: @Composable () -> Unit) {
        items += content
    }

    /** Adds [count] rows, which is the common case when rendering a collection. */
    fun items(count: Int, content: @Composable (index: Int) -> Unit) {
        repeat(count) { i -> items += { content(i) } }
    }

    /** Adds one row per element. */
    fun <T> items(values: List<T>, content: @Composable (T) -> Unit) {
        values.forEach { v -> items += { content(v) } }
    }
}

/**
 * A grouped section: an optional header, a rounded surface of rows, an optional footer.
 *
 * [header] is sentence case at footnote size, as the platform sets it — not a spaced-out
 * capitalised eyebrow. [footer] is where an explanation belongs, so a row can stay a row
 * instead of growing a paragraph of help text underneath its title.
 *
 * @param footerDestructive sets the footer in the destructive tint, which is where the platform
 *   reports why a form in the group was rejected — in place of the explanation, not beside it,
 *   so the reader is never given two paragraphs to compare.
 *
 * @param separatorInset where the rule between rows begins. Pass
 *   [TfLayout.separatorInsetWithIcon] when rows carry a leading glyph, so the rule starts at
 *   the text rather than under the icon.
 */
@Composable
fun TfSection(
    modifier: Modifier = Modifier,
    header: String? = null,
    footer: String? = null,
    footerDestructive: Boolean = false,
    inset: Boolean = true,
    separatorInset: Dp = TfLayout.rowInset,
    content: TfSectionScope.() -> Unit,
) {
    val c = LocalTf.current
    val scope = TfSectionScope().apply(content)
    if (scope.items.isEmpty()) return

    val horizontal = if (inset) TfLayout.screenMargin else 0.dp
    Column(modifier.fillMaxWidth()) {
        if (header != null) {
            TfText(
                text = header,
                style = T.sectionHeader,
                color = c.labelSecondary,
                modifier = Modifier.padding(
                    start = horizontal + TfLayout.rowInset,
                    end = horizontal + TfLayout.rowInset,
                    bottom = TfLayout.headerGap,
                ),
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontal)
                .clip(if (inset) TfShapes.group else RoundedCornerShape(14.dp))
                .background(c.surface),
        ) {
            scope.items.forEachIndexed { index, row ->
                row()
                if (index != scope.items.lastIndex) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = separatorInset)
                            .height(hairlineThickness)
                            .drawHairline(c.separator),
                    )
                }
            }
        }
        if (footer != null) {
            TfText(
                text = footer,
                style = T.sectionFooter,
                color = if (footerDestructive) c.destructive else c.labelSecondary,
                modifier = Modifier.padding(
                    start = horizontal + TfLayout.rowInset,
                    end = horizontal + TfLayout.rowInset,
                    top = TfLayout.footerGap,
                ),
            )
        }
    }
}

// ── Row furniture ────────────────────────────────────────────────────────────

/**
 * The leading glyph tile of a navigation row.
 *
 * This is the one place a tinted container around an icon is right: in a settings-style list it
 * is systematic — every row has one, at one size, so the tiles form a column the eye can scan —
 * rather than a colour block dropped behind an icon for decoration.
 */
@Composable
fun TfRowIcon(name: String, tint: Color, size: Dp = 29.dp) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(tint),
        contentAlignment = Alignment.Center,
    ) {
        TfIcon(name, size = (size.value * 0.58f).toInt(), color = Color.White)
    }
}

/** The trailing chevron that marks a row as leading somewhere. */
@Composable
private fun TfDisclosure() {
    TfIcon("chevronRight", size = 14, color = LocalTf.current.labelTertiary)
}

/**
 * The frame every row shares: a minimum height, the standard insets, and the pressed fill.
 *
 * Height is a minimum rather than a fixed value so a long title or a large Dynamic Type setting
 * grows the row instead of truncating inside it.
 */
@Composable
private fun TfRowFrame(
    onClick: (() -> Unit)?,
    contentDescription: String?,
    minHeight: Dp,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val c = LocalTf.current
    Row(
        modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.tfPressableSurface(onClick, resting = c.surface, contentDescription = contentDescription)
                } else {
                    Modifier
                },
            )
            .defaultMinSize(minHeight = minHeight)
            .padding(horizontal = TfLayout.rowInset, vertical = TfSpace.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TfSpace.md),
        content = content,
    )
}

// ── Rows ─────────────────────────────────────────────────────────────────────

/**
 * A row that leads somewhere.
 *
 * @param value a current setting shown at the trailing edge, before the chevron — the platform's
 *   way of answering "what is it set to?" without opening the screen.
 * @param detailMaxLines caps the subtitle, so a long description truncates instead of growing the
 *   row past the rhythm of the group. Left uncapped by default, for Dynamic Type.
 */
@Composable
fun TfNavigationRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    value: String? = null,
    icon: String? = null,
    iconTint: Color? = null,
    destructive: Boolean = false,
    detailMaxLines: Int = Int.MAX_VALUE,
) {
    val c = LocalTf.current
    val tint = if (destructive) c.destructive else c.label
    TfRowFrame(
        onClick = onClick,
        contentDescription = listOfNotNull(title, detail, value).joinToString(". "),
        minHeight = if (detail != null) TfLayout.rowHeightSubtitle else TfLayout.rowHeight,
        modifier = modifier,
    ) {
        if (icon != null) TfRowIcon(icon, iconTint ?: c.accent)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TfText(title, T.body, tint)
            if (detail != null) TfText(detail, T.footnote, c.labelSecondary, maxLines = detailMaxLines)
        }
        if (value != null) {
            TfText(
                text = value,
                style = T.body,
                color = c.labelSecondary,
                modifier = Modifier.widthIn(max = TfLayout.rowValueMaxWidth),
                maxLines = 1,
            )
        }
        TfDisclosure()
    }
}

/**
 * A row carrying a switch.
 *
 * The whole row toggles, and the switch itself is drawn rather than interactive, so there is one
 * target and one announcement instead of two.
 */
@Composable
fun TfToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    icon: String? = null,
    iconTint: Color? = null,
    enabled: Boolean = true,
) {
    val c = LocalTf.current
    // The platform taps back when a switch flips, so the reader knows it took without watching it.
    val haptics = rememberHaptics()
    Row(
        modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = {
                    haptics.play(TfHaptic.Selection)
                    onCheckedChange(it)
                },
            )
            .semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(title, detail).joinToString(". ")
            }
            .defaultMinSize(minHeight = if (detail != null) TfLayout.rowHeightSubtitle else TfLayout.rowHeight)
            .padding(horizontal = TfLayout.rowInset, vertical = TfSpace.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TfSpace.md),
    ) {
        // A disabled row dims its glyph tile too: a tile left in the accent reads as the one
        // live control in a greyed row, which is what a switch that depends on another switch
        // must not look like.
        if (icon != null) TfRowIcon(icon, if (enabled) iconTint ?: c.accent else c.disabled)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TfText(title, T.body, if (enabled) c.label else c.disabled)
            if (detail != null) TfText(detail, T.footnote, if (enabled) c.labelSecondary else c.disabled)
        }
        TfSwitch(checked = checked, enabled = enabled)
    }
}

/**
 * The platform's switch, at the platform's measurements: a 51×31 track with a 27pt thumb.
 *
 * Visual only — the owning row carries the interaction and the semantics.
 */
@Composable
fun TfSwitch(checked: Boolean, enabled: Boolean = true) {
    val c = LocalTf.current
    val reduced = rememberReducedMotion()
    val spec = tween<Dp>(if (reduced) 0 else TfMotion.quick, easing = TfMotion.easeInOut)
    val offset by animateDpAsState(if (checked) 20.dp else 0.dp, spec, label = "switch-thumb")
    val track by animateColorAsState(
        targetValue = when {
            !enabled -> c.disabled
            checked -> c.accent
            else -> c.fill
        },
        animationSpec = tween(if (reduced) 0 else TfMotion.quick),
        label = "switch-track",
    )
    Box(
        Modifier
            .size(width = 51.dp, height = 31.dp)
            .clip(CircleShape)
            .background(track)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = 2.dp + offset)
                .size(27.dp)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

/**
 * A row in a set where exactly one is chosen.
 *
 * Marked with a trailing checkmark in the accent, which is how iOS shows selection in a list;
 * the title stays in the primary label colour either way, so selection is never carried by a
 * weight change alone.
 */
@Composable
fun TfChoiceRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
) {
    val c = LocalTf.current
    val haptics = rememberHaptics()
    val stateLabel = tr(if (selected) "a11y.selected" else "a11y.not_selected")
    TfRowFrame(
        // Choosing is a selection, and the selection feedback generator is what the platform
        // plays for it — but only when the choice actually changes, not on a tap that confirms
        // what was already chosen.
        onClick = {
            if (!selected) haptics.play(TfHaptic.Selection)
            onClick()
        },
        contentDescription = null,
        minHeight = if (detail != null) TfLayout.rowHeightSubtitle else TfLayout.rowHeight,
        modifier = modifier.semantics(mergeDescendants = true) {
            role = Role.RadioButton
            this.selected = selected
            stateDescription = stateLabel
            contentDescription = listOfNotNull(title, detail).joinToString(". ")
        },
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TfText(title, T.body, c.label)
            if (detail != null) TfText(detail, T.footnote, c.labelSecondary)
        }
        if (selected) TfIcon("check", size = 17, color = c.accent)
    }
}

/**
 * A row that reports a value and does nothing when tapped.
 *
 * The title owns the row and the value is capped at [TfLayout.rowValueMaxWidth], so a long
 * value truncates instead of squeezing the title into a one-character column — the failure a
 * value measured before the weighted title produces in a language with long compounds.
 *
 * @param detail a second line under the title, for what the figure counts. A value is a number
 *   and should stay one; the sentence explaining it belongs here or in the section footer.
 * @param icon a leading glyph tile. Pass one on every row of a section or on none of them —
 *   a single tile in a group of plain rows puts the text column out of alignment.
 */
@Composable
fun TfValueRow(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    valueColor: Color? = null,
    icon: String? = null,
    iconTint: Color? = null,
) {
    val c = LocalTf.current
    TfRowFrame(
        onClick = null,
        contentDescription = null,
        minHeight = if (detail != null) TfLayout.rowHeightSubtitle else TfLayout.rowHeight,
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = listOfNotNull(title, detail, value).joinToString(". ")
        },
    ) {
        if (icon != null) TfRowIcon(icon, iconTint ?: c.accent)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TfText(title, T.body, c.label)
            if (detail != null) TfText(detail, T.footnote, c.labelSecondary)
        }
        TfText(
            text = value,
            style = T.body,
            color = valueColor ?: c.labelSecondary,
            modifier = Modifier.widthIn(max = TfLayout.rowValueMaxWidth),
            maxLines = 1,
        )
    }
}

/**
 * How a status row reads: something is working, something is held back, something is merely
 * reported. Three tones, because a fourth would be a shade rather than a meaning.
 */
enum class TfStatusTone { Positive, Caution, Neutral }

/**
 * A row that reports the state of the feature its group configures.
 *
 * A section footer is where an explanation belongs, but not where a state belongs: grey footnote
 * text under a group reads as small print, and a reader scanning the switches never learns that
 * the thing they are switching on is not ready. This gives that state a row of its own — a
 * tinted glyph, a short verdict, and the sentence that qualifies it — at the top of the group,
 * where it is read before the switches rather than after them.
 *
 * The tint is a second signal only: the verdict is already a word, so the row survives being
 * read without colour.
 */
@Composable
fun TfStatusRow(
    title: String,
    detail: String,
    tone: TfStatusTone,
    icon: String,
    modifier: Modifier = Modifier,
) {
    val c = LocalTf.current
    val tint = when (tone) {
        TfStatusTone.Positive -> c.success
        TfStatusTone.Caution -> c.warning
        TfStatusTone.Neutral -> c.labelSecondary
    }
    TfRowFrame(
        onClick = null,
        contentDescription = null,
        minHeight = TfLayout.rowHeightSubtitle,
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "$title. $detail"
        },
    ) {
        TfRowIcon(icon, tint)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TfText(title, T.bodyEmphasized, c.label)
            TfText(detail, T.footnote, c.labelSecondary)
        }
    }
}

/**
 * A row that is itself the action — "Sign out", "Delete account", "Add habit".
 *
 * The label carries the accent, or [destructive] red, because there is nothing else in the row
 * to signal that it is tappable.
 */
@Composable
fun TfActionRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: String? = null,
    centered: Boolean = false,
) {
    val c = LocalTf.current
    val active = enabled && !loading
    val tint = when {
        !active -> c.disabled
        destructive -> c.destructive
        else -> c.accent
    }
    val busyLabel = tr("a11y.busy")
    Row(
        modifier
            .fillMaxWidth()
            .tfPressableSurface(
                onClick,
                resting = c.surface,
                enabled = active,
                contentDescription = if (loading) "$title. $busyLabel" else title,
            )
            .defaultMinSize(minHeight = TfLayout.rowHeight)
            .padding(horizontal = TfLayout.rowInset, vertical = TfSpace.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (centered) Arrangement.Center else Arrangement.spacedBy(TfSpace.md),
    ) {
        // The label holds still and the indicator takes the glyph's place, so the row does not
        // change width mid-press and the reader can still read what they asked for.
        if (loading) TfActivityIndicator(size = 17, color = c.labelTertiary)
        else if (icon != null) TfIcon(icon, size = 19, color = tint)
        TfText(title, T.body, tint)
    }
}

/**
 * A figure with the progress behind it: XP toward the next level, a goal part-reached.
 *
 * A bare number says what has been earned but not how far it goes, and "71 / 100" makes the
 * reader do the division. The bar answers that at a glance, and it sits under the text column
 * rather than beside the value, so it can be read as a quantity rather than as decoration.
 *
 * The bar is drawn by [ProgressBar], which carries the range to assistive technology; the row
 * itself announces title and value, so VoiceOver reads one line, not three.
 */
@Composable
fun TfProgressRow(
    title: String,
    value: String,
    progress: Float,
    modifier: Modifier = Modifier,
    detail: String? = null,
    icon: String? = null,
    iconTint: Color? = null,
    barColor: Color? = null,
) {
    val c = LocalTf.current
    val bounded = progress.coerceIn(0f, 1f)
    Row(
        modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = TfLayout.rowHeightSubtitle)
            .padding(horizontal = TfLayout.rowInset, vertical = TfSpace.md)
            .semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(title, value, detail).joinToString(". ")
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TfSpace.md),
    ) {
        if (icon != null) TfRowIcon(icon, iconTint ?: c.accent)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TfSpace.sm)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TfSpace.md),
            ) {
                TfText(title, T.body, c.label, modifier = Modifier.weight(1f))
                TfText(
                    text = value,
                    style = T.body,
                    color = c.labelSecondary,
                    modifier = Modifier.widthIn(max = TfLayout.rowValueMaxWidth),
                    maxLines = 1,
                )
            }
            ProgressBar(
                value = bounded,
                color = barColor ?: c.accent,
                modifier = Modifier.fillMaxWidth(),
            )
            if (detail != null) TfText(detail, T.footnote, c.labelSecondary)
        }
    }
}

/**
 * A row holding content the caller composes, inside the section's own insets.
 *
 * For the cases a typed row cannot cover — a chart, a stepper, an inline editor — without
 * breaking the group's shared edges.
 */
@Composable
fun TfCustomRow(
    modifier: Modifier = Modifier,
    minHeight: Dp = TfLayout.rowHeight,
    verticalPadding: Dp = TfSpace.md,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = minHeight)
            .padding(horizontal = TfLayout.rowInset, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TfSpace.md),
        content = content,
    )
}

/**
 * A standalone section header, for a group of content that is not a [TfSection] — a horizontal
 * carousel, a grid, a chart. Keeps those headings aligned with grouped-list ones.
 */
@Composable
fun TfSectionHeader(
    text: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    val c = LocalTf.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(
                start = TfLayout.screenMargin + TfLayout.rowInset,
                end = TfLayout.screenMargin,
                bottom = TfLayout.headerGap,
            ),
        verticalAlignment = Alignment.Bottom,
    ) {
        TfText(text, T.sectionHeader, c.labelSecondary, modifier = Modifier.weight(1f))
        if (action != null) {
            TfText(
                text = action,
                style = T.footnoteEmphasized,
                color = c.accent,
                modifier = Modifier.tfPressable(onAction, contentDescription = action),
            )
        }
    }
}

/**
 * One row of a plain (full-width) list, for the lazy lists a section cannot hold.
 *
 * [TfSection] builds its own column, so it cannot be used inside a `LazyColumn` without turning
 * every item into a rounded group of one. This is the platform's other list style instead: rows
 * run edge to edge on the grouped surface, separated by hairlines inset to the text, with no
 * rounding and no outer margin. Pass [last] on the final item so the list does not end on a
 * separator that leads nowhere.
 *
 * Put a row component inside it — `TfNavigationRow`, `TfCustomRow` — not a card.
 */
@Composable
fun TfPlainRow(
    modifier: Modifier = Modifier,
    last: Boolean = false,
    separatorInset: Dp = TfLayout.rowInset,
    content: @Composable () -> Unit,
) {
    val c = LocalTf.current
    Column(modifier.fillMaxWidth().background(c.surface)) {
        content()
        if (!last) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = separatorInset)
                    .height(hairlineThickness)
                    .drawHairline(c.separator),
            )
        }
    }
}
