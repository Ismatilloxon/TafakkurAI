package com.example.tafakkurai.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfActivityIndicator
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.drawHairline
import com.example.tafakkurai.ui.hairlineThickness
import com.example.tafakkurai.ui.tfPressableSurface

// ─────────────────────────────────────────────────────────────────────────────
// Alerts.
//
// An alert interrupts, so it is reserved for a decision that cannot wait and
// cannot be undone. Everything else — a save that worked, a value that is out of
// range, a sync that is behind — belongs inline, next to the thing it is about.
//
// The construction is the platform's: a narrow centred panel, title then message,
// and the actions as full-width rows divided by hairlines. The previous dialog
// stacked two filled buttons, which made cancelling look as consequential as
// confirming.
// ─────────────────────────────────────────────────────────────────────────────

/** How an alert action reads. */
enum class TfAlertRole {
    /** The expected choice. Emphasised. */
    Default,

    /** The way out. Never emphasised, always present where the alert asks a question. */
    Cancel,

    /** Removes something. Red, and never the emphasised row. */
    Destructive,
}

/** One row of an alert's action list. */
data class TfAlertAction(
    val label: String,
    val role: TfAlertRole = TfAlertRole.Default,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/**
 * An alert.
 *
 * Two actions sit side by side, as the platform lays them out; three or more stack, because
 * three labels in a row cannot be read at a glance. Cancel is always the left or last row, so
 * muscle memory finds it.
 *
 * @param busy keeps the panel up and refuses input while the confirmed action runs, so the
 *   reader is not left wondering whether their tap registered.
 */
@Composable
fun TfAlert(
    title: String,
    actions: List<TfAlertAction>,
    onDismiss: () -> Unit,
    message: String? = null,
    busy: Boolean = false,
    content: @Composable (ColumnScope.() -> Unit)? = null,
) {
    val c = LocalTf.current
    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !busy,
            dismissOnClickOutside = !busy,
        ),
    ) {
        Column(
            Modifier
                .widthIn(max = 280.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.surfaceElevated),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TfSpace.lg, vertical = TfSpace.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(TfSpace.xs),
            ) {
                TfText(title, T.headline, c.label, align = TextAlign.Center)
                if (message != null) {
                    TfText(message, T.footnote, c.labelSecondary, align = TextAlign.Center)
                }
                content?.let {
                    Box(Modifier.padding(top = TfSpace.md)) {
                        Column(content = it)
                    }
                }
                if (busy) {
                    Box(Modifier.padding(top = TfSpace.md)) { TfActivityIndicator(size = 20) }
                }
            }
            TfAlertActions(actions, busy)
        }
    }
}

@Composable
private fun TfAlertActions(actions: List<TfAlertAction>, busy: Boolean) {
    val c = LocalTf.current
    if (actions.isEmpty()) return
    // Cancel reads last in a stack and first in a pair — the platform's own ordering.
    val ordered = actions.sortedBy { if (it.role == TfAlertRole.Cancel) 1 else 0 }

    Box(Modifier.fillMaxWidth().height(hairlineThickness).drawHairline(c.separator))

    if (ordered.size == 2) {
        Row(Modifier.fillMaxWidth()) {
            val pair = listOf(ordered.last(), ordered.first())
            pair.forEachIndexed { index, action ->
                TfAlertButton(action, busy, Modifier.weight(1f))
                if (index == 0) {
                    Box(Modifier.width(hairlineThickness).height(44.dp).drawHairline(c.separator))
                }
            }
        }
    } else {
        ordered.forEachIndexed { index, action ->
            TfAlertButton(action, busy, Modifier.fillMaxWidth())
            if (index != ordered.lastIndex) {
                Box(Modifier.fillMaxWidth().height(hairlineThickness).drawHairline(c.separator))
            }
        }
    }
}

@Composable
private fun TfAlertButton(
    action: TfAlertAction,
    busy: Boolean,
    modifier: Modifier,
    resting: androidx.compose.ui.graphics.Color? = null,
) {
    val c = LocalTf.current
    val enabled = action.enabled && !busy
    val tint = when {
        !enabled -> c.disabled
        action.role == TfAlertRole.Destructive -> c.destructive
        else -> c.accent
    }
    Box(
        modifier
            .tfPressableSurface(
                action.onClick,
                resting = resting ?: c.surfaceElevated,
                enabled = enabled,
                contentDescription = action.label,
            )
            .defaultMinSize(minHeight = TfLayout.touchTarget)
            .padding(horizontal = TfSpace.md, vertical = TfSpace.md),
        contentAlignment = Alignment.Center,
    ) {
        TfText(
            text = action.label,
            style = if (action.role == TfAlertRole.Cancel) T.body else T.bodyEmphasized,
            color = tint,
            align = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/**
 * A confirmation before something irreversible.
 *
 * Name the thing in [title] and the consequence in [message]; the confirm label should repeat
 * the verb ("Delete entry") rather than saying "OK", so the alert can be answered from the
 * button alone.
 */
@Composable
fun TfConfirmationDialog(
    title: String,
    message: String,
    confirmLabel: String,
    cancelLabel: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    destructive: Boolean = false,
    busy: Boolean = false,
) {
    TfAlert(
        title = title,
        message = message,
        busy = busy,
        onDismiss = onCancel,
        actions = listOf(
            TfAlertAction(cancelLabel, TfAlertRole.Cancel, onClick = onCancel),
            TfAlertAction(
                label = confirmLabel,
                role = if (destructive) TfAlertRole.Destructive else TfAlertRole.Default,
                onClick = onConfirm,
            ),
        ),
    )
}

/**
 * An action sheet: a set of choices presented from the bottom, with the way out separated from
 * them.
 *
 * Use it where the choices are peers and one of them may be destructive — "Replace photo",
 * "Remove photo", "Cancel". For a yes-or-no decision use [TfConfirmationDialog] instead.
 */
@Composable
fun BoxScope.TfActionSheet(
    visible: Boolean,
    actions: List<TfAlertAction>,
    cancelLabel: String,
    onDismiss: () -> Unit,
    title: String? = null,
    message: String? = null,
) {
    val c = LocalTf.current
    val choices = actions.filter { it.role != TfAlertRole.Cancel }
    TfSheet(
        visible = visible,
        onDismiss = onDismiss,
        dismissLabel = cancelLabel,
        detent = TfDetent.Small,
        showGrabber = false,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = TfSpace.sm, vertical = TfSpace.sm),
            verticalArrangement = Arrangement.spacedBy(TfSpace.sm),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surface),
            ) {
                if (title != null || message != null) {
                    Column(
                        Modifier.fillMaxWidth().padding(TfSpace.lg),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(TfSpace.xxs),
                    ) {
                        title?.let { TfText(it, T.footnoteEmphasized, c.labelSecondary, align = TextAlign.Center) }
                        message?.let { TfText(it, T.footnote, c.labelSecondary, align = TextAlign.Center) }
                    }
                    Box(Modifier.fillMaxWidth().height(hairlineThickness).drawHairline(c.separator))
                }
                choices.forEachIndexed { index, action ->
                    TfAlertButton(action, busy = false, modifier = Modifier.fillMaxWidth(), resting = c.surface)
                    if (index != choices.lastIndex) {
                        Box(Modifier.fillMaxWidth().height(hairlineThickness).drawHairline(c.separator))
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surface),
            ) {
                TfAlertButton(
                    action = TfAlertAction(cancelLabel, TfAlertRole.Default, onClick = onDismiss),
                    busy = false,
                    modifier = Modifier.fillMaxWidth(),
                    resting = c.surface,
                )
            }
        }
    }
}
