package com.example.tafakkurai.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfActivityIndicator
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfShapes
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.tfPressable
import com.example.tafakkurai.ui.tfPressableSurface

// ─────────────────────────────────────────────────────────────────────────────
// Buttons.
//
// Five levels of emphasis, and the rule that matters: at most one filled button
// is visible at a time. A screen where cancel is as loud as confirm has no
// primary action, and the previous kit stacked a filled accent button directly
// above a filled grey one in every dialog.
//
//   Primary     one per screen, the thing to do next
//   Tinted      an accented action that is not the only one
//   Secondary   a real alternative to the primary
//   Plain       text; inline and bar actions
//   Destructive deletes something; always confirmed
// ─────────────────────────────────────────────────────────────────────────────

/** Sizes a button for its context rather than making everything full width. */
enum class TfButtonSize(internal val minHeight: androidx.compose.ui.unit.Dp, internal val horizontal: androidx.compose.ui.unit.Dp) {
    /** Inline next to content. */
    Small(32.dp, TfSpace.md),

    /** The default. */
    Medium(44.dp, TfSpace.xl),

    /** A screen's committing action, usually above the safe area. */
    Large(50.dp, TfSpace.xxl),
}

@Composable
private fun TfButtonContent(
    label: String,
    tint: Color,
    icon: String?,
    loading: Boolean,
    size: TfButtonSize,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TfSpace.sm, Alignment.CenterHorizontally),
    ) {
        if (loading) {
            TfActivityIndicator(size = if (size == TfButtonSize.Small) 14 else 18, color = tint)
        } else if (icon != null) {
            TfIcon(icon, size = if (size == TfButtonSize.Small) 15 else 17, color = tint)
        }
        TfText(
            text = label,
            style = if (size == TfButtonSize.Small) T.subheadlineEmphasized else T.bodyEmphasized,
            color = tint,
            maxLines = 1,
        )
    }
}

/**
 * The one action a screen is for.
 *
 * While [loading] the label stays put and an indicator appears beside it, so the button does not
 * change width mid-press and the reader can still read what they asked for. Taps are refused for
 * the duration, which is what stops a double submission.
 */
@Composable
fun TfPrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: String? = null,
    destructive: Boolean = false,
    loading: Boolean = false,
    size: TfButtonSize = TfButtonSize.Medium,
) {
    val c = LocalTf.current
    val active = enabled && !loading
    val fill = when {
        !active -> c.fill
        destructive -> c.destructive
        else -> c.accent
    }
    val tint = if (active) c.onAccent else c.disabled
    val busyLabel = tr("a11y.busy")
    Box(
        modifier
            .defaultMinSize(minHeight = size.minHeight)
            .clip(TfShapes.button)
            .tfPressableSurface(onClick, resting = fill, enabled = active, contentDescription = label)
            .semantics {
                if (loading) stateDescription = busyLabel
                if (!enabled) disabled()
            }
            .padding(horizontal = size.horizontal),
        contentAlignment = Alignment.Center,
    ) {
        TfButtonContent(label, tint, icon, loading, size)
    }
}

/**
 * An accented action that is not the only one on screen.
 *
 * A tinted fill rather than a solid one, so two accented actions can sit side by side without
 * either claiming to be the primary.
 */
@Composable
fun TfTintedButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: String? = null,
    destructive: Boolean = false,
    loading: Boolean = false,
    size: TfButtonSize = TfButtonSize.Medium,
) {
    val c = LocalTf.current
    val active = enabled && !loading
    val base = if (destructive) c.destructive else c.accent
    val tint = if (active) base else c.disabled
    Box(
        modifier
            .defaultMinSize(minHeight = size.minHeight)
            .clip(TfShapes.button)
            .tfPressableSurface(
                onClick,
                resting = if (active) base.copy(alpha = if (c.isLight) 0.12f else 0.18f) else c.fillSecondary,
                enabled = active,
                contentDescription = label,
            )
            .padding(horizontal = size.horizontal),
        contentAlignment = Alignment.Center,
    ) {
        TfButtonContent(label, tint, icon, loading, size)
    }
}

/**
 * A genuine alternative to the primary action — "Not now", "Use a different method".
 *
 * A neutral fill with a primary label. It is deliberately quieter than [TfTintedButton]: a
 * secondary action should be findable, not persuasive.
 */
@Composable
fun TfSecondaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: String? = null,
    size: TfButtonSize = TfButtonSize.Medium,
) {
    val c = LocalTf.current
    Box(
        modifier
            .defaultMinSize(minHeight = size.minHeight)
            .clip(TfShapes.button)
            .tfPressableSurface(
                onClick,
                resting = if (enabled) c.fill else c.fillSecondary,
                enabled = enabled,
                contentDescription = label,
            )
            .padding(horizontal = size.horizontal),
        contentAlignment = Alignment.Center,
    ) {
        TfButtonContent(label, if (enabled) c.label else c.disabled, icon, false, size)
    }
}

/**
 * Text only: an inline action, a bar action, the cancel beside a confirm.
 *
 * No fill, no border. This is the level most actions in the product belong at, and the one the
 * previous kit had no component for, which is why so many minor actions became filled pills.
 */
@Composable
fun TfPlainButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: String? = null,
    destructive: Boolean = false,
    emphasized: Boolean = false,
    size: TfButtonSize = TfButtonSize.Medium,
) {
    val c = LocalTf.current
    val tint = when {
        !enabled -> c.disabled
        destructive -> c.destructive
        else -> c.accent
    }
    Box(
        modifier
            .defaultMinSize(minHeight = size.minHeight)
            .tfPressable(onClick, enabled = enabled, contentDescription = label)
            .padding(horizontal = TfSpace.sm),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TfSpace.xs),
        ) {
            if (icon != null) TfIcon(icon, size = 16, color = tint)
            TfText(
                text = label,
                style = if (emphasized) T.bodyEmphasized else T.body,
                color = tint,
                maxLines = 1,
            )
        }
    }
}

/**
 * The "add" affordance at the end of a list.
 *
 * A plain accented row with a leading plus, which is how the platform offers an addition inside
 * a list. It used to be a full-width outlined box, and an outline that wide reads as a drop
 * target rather than a button.
 */
@Composable
fun TfAddButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = LocalTf.current
    Row(
        modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = TfLayout.rowHeight)
            .tfPressable(onClick, enabled = enabled, contentDescription = label)
            .padding(horizontal = TfLayout.rowInset, vertical = TfSpace.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TfSpace.md),
    ) {
        TfIcon("plus", size = 18, color = if (enabled) c.accent else c.disabled)
        TfText(label, T.body, if (enabled) c.accent else c.disabled)
    }
}

/**
 * An icon-only control, at the platform's minimum target size.
 *
 * Needs a [contentDescription] because there is no visible label; the parameter is required
 * rather than optional for exactly that reason.
 */
@Composable
fun TfIconButton(
    icon: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    enabled: Boolean = true,
    filled: Boolean = false,
) {
    val c = LocalTf.current
    val tint = when {
        !enabled -> c.disabled
        destructive -> c.destructive
        else -> c.accent
    }
    Box(
        modifier
            .size(TfLayout.touchTarget)
            .clip(CircleShape)
            .then(if (filled) Modifier.background(c.fillSecondary) else Modifier)
            .tfPressable(onClick, enabled = enabled, contentDescription = contentDescription),
        contentAlignment = Alignment.Center,
    ) {
        TfIcon(icon, size = 20, color = tint)
    }
}

/**
 * A screen's committing action, pinned above the home indicator.
 *
 * Full width is right here and nowhere else: it is the last thing on the screen and there is
 * nothing beside it to balance against.
 */
@Composable
fun TfActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    destructive: Boolean = false,
) {
    TfPrimaryButton(
        label = label,
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        destructive = destructive,
        loading = loading,
        size = TfButtonSize.Large,
    )
}
