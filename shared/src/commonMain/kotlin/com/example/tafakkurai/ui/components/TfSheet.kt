package com.example.tafakkurai.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfMotion
import com.example.tafakkurai.ui.TfShapes
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.drawBottomHairline

// ─────────────────────────────────────────────────────────────────────────────
// Sheets.
//
// One presentation for every modal task in the product, at the height the task
// needs. A sheet is for something focused and finishable — compose an entry,
// pick an option, confirm a destructive step — and it always offers a way out
// that does not require finding a button: tap the dimmed area, or drag it down.
// ─────────────────────────────────────────────────────────────────────────────

/** How tall a sheet sits, as a share of the screen. */
enum class TfDetent(val fraction: Float) {
    /** Just enough for a short list or a confirmation. */
    Small(0.38f),

    /** The default: a form or a short composer. */
    Medium(0.58f),

    /** Most of the screen, for content that scrolls. */
    Large(0.9f),
}

/**
 * A modal sheet.
 *
 * Must be placed in a [BoxScope] that fills the screen, so the dim covers everything behind it.
 * The content keeps clear of the home indicator and lifts above the keyboard, which is why a
 * composer inside a sheet does not end up typing behind its own keys.
 *
 * @param heightFraction overrides [detent] when a caller needs an exact share of the screen.
 */
@Composable
fun BoxScope.TfSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    dismissLabel: String,
    modifier: Modifier = Modifier,
    detent: TfDetent = TfDetent.Medium,
    heightFraction: Float? = null,
    showGrabber: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalTf.current
    val reduced = rememberReducedMotion()
    val scrimInteraction = remember { MutableInteractionSource() }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(TfMotion.enter(TfMotion.standard)),
        exit = fadeOut(TfMotion.exit()),
        modifier = Modifier.matchParentSize(),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(c.scrim)
                .semantics { contentDescription = dismissLabel }
                .clickable(
                    interactionSource = scrimInteraction,
                    indication = null,
                    onClick = onDismiss,
                ),
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = if (reduced) {
            fadeIn(TfMotion.fade())
        } else {
            slideInVertically(TfMotion.spring()) { it } + fadeIn(TfMotion.enter(TfMotion.quick))
        },
        exit = if (reduced) {
            fadeOut(TfMotion.fade())
        } else {
            slideOutVertically(TfMotion.exit(TfMotion.standard)) { it } + fadeOut(TfMotion.exit())
        },
        modifier = Modifier.align(Alignment.BottomCenter),
    ) {
        BoxWithConstraints {
            val target = maxHeight * (heightFraction ?: detent.fraction)
            Column(
                modifier
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .height(target)
                    .clip(TfShapes.sheet)
                    .background(c.surfaceElevated)
                    // Swallow taps so a tap inside the sheet never reaches the scrim behind it.
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .windowInsetsPadding(WindowInsets.ime)
                    .windowInsetsPadding(WindowInsets.navigationBars),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                if (showGrabber) TfGrabber(onDismiss)
                content()
            }
        }
    }
}

/**
 * The drag handle at the top of a sheet.
 *
 * Dragging it down past a short threshold dismisses, which is what the handle looks like it
 * should do. It is marked as decorative for assistive technology because the dim already
 * carries a labelled dismiss action.
 */
@Composable
private fun TfGrabber(onDismiss: () -> Unit) {
    val c = LocalTf.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = TfSpace.sm)
            .pointerInput(onDismiss) {
                var travelled = 0f
                detectVerticalDragGestures(
                    onDragStart = { travelled = 0f },
                    onDragEnd = { if (travelled > 60f) onDismiss() },
                ) { _, delta -> travelled += delta }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = TfLayout.grabberWidth, height = TfLayout.grabberHeight)
                .clip(TfShapes.full)
                .background(c.labelQuaternary),
        )
    }
}

/**
 * A sheet's own title row, with a cancel on the left and a commit on the right.
 *
 * The same arrangement the platform uses for a presented form, so the reader does not have to
 * hunt for which side saves.
 */
@Composable
fun TfSheetHeader(
    title: String,
    modifier: Modifier = Modifier,
    leading: @Composable (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    val c = LocalTf.current
    Box(
        modifier
            .fillMaxWidth()
            .drawBottomHairline(c.separator)
            .heightIn(min = TfLayout.navBarHeight)
            .padding(horizontal = TfSpace.sm),
    ) {
        leading?.let { Box(Modifier.align(Alignment.CenterStart)) { it() } }
        TfText(
            text = title,
            style = T.headline,
            color = c.label,
            maxLines = 1,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 72.dp),
        )
        trailing?.let { Box(Modifier.align(Alignment.CenterEnd)) { it() } }
    }
}

/**
 * The previous bottom sheet, kept so existing screens keep working.
 *
 * It sized itself to its content; this wraps the detent-based sheet at the smallest detent,
 * which is the closest equivalent. Migrate callers to [TfSheet] and pick a detent for the task.
 */
@Composable
fun BoxScope.TfBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    dismissLabel: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    TfSheet(
        visible = visible,
        onDismiss = onDismiss,
        dismissLabel = dismissLabel,
        detent = TfDetent.Small,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = TfLayout.rowInset, end = TfLayout.rowInset, bottom = TfLayout.rowInset),
            content = content,
        )
    }
}
