package com.example.tafakkurai.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfActivityIndicator
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.TfText

// ─────────────────────────────────────────────────────────────────────────────
// States.
//
// Every state answers two questions: what is happening, and what can I do about
// it. A state with no answer to the second is only allowed when there genuinely
// is nothing to do — which is why loading has no action and empty always does.
// ─────────────────────────────────────────────────────────────────────────────

/**
 * The whole screen is waiting on its first load.
 *
 * Centred indicator and one line of copy. Nothing is laid out behind it, because guessing at a
 * layout that has not arrived leaves the content jumping when it does.
 */
@Composable
fun TfLoadingState(message: String, modifier: Modifier = Modifier) {
    val c = LocalTf.current
    Column(
        modifier.fillMaxSize().padding(TfSpace.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        TfActivityIndicator(size = 24)
        Spacer(Modifier.height(TfSpace.md))
        TfText(message, T.subheadline, c.labelSecondary, align = TextAlign.Center)
    }
}

/**
 * Something inside a loaded screen is still arriving.
 *
 * Sized to its row so the layout does not shift when the content replaces it.
 */
@Composable
fun TfInlineLoading(message: String? = null, modifier: Modifier = Modifier) {
    val c = LocalTf.current
    Row(
        modifier.fillMaxWidth().padding(vertical = TfSpace.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TfSpace.sm, Alignment.CenterHorizontally),
    ) {
        TfActivityIndicator(size = 16)
        if (message != null) TfText(message, T.footnote, c.labelSecondary, maxLines = 1)
    }
}

/**
 * A placeholder shaped like the content that is coming.
 *
 * Worth using only where the shape is known and stable — a list of rows, a header — because the
 * point is that nothing moves when the real content lands. Under Reduce Motion it holds a flat
 * tone instead of breathing.
 */
@Composable
fun TfSkeleton(
    modifier: Modifier = Modifier,
    height: Dp = 14.dp,
    widthFraction: Float = 1f,
    cornerRadius: Dp = 10.dp,
) {
    val c = LocalTf.current
    val reduced = rememberReducedMotion()
    val pulse by rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 0.5f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "skeleton-pulse",
    )
    Box(
        modifier
            .fillMaxWidth(widthFraction)
            .height(height)
            .clip(RoundedCornerShape(cornerRadius))
            .alpha(if (reduced) 0.7f else pulse)
            .background(c.fill),
    )
}

/**
 * There is nothing here yet.
 *
 * Says what belongs here and offers the one action that puts something here. The glyph is in the
 * tertiary label colour rather than a tinted tile, so the sentence is what the reader lands on.
 */
@Composable
fun TfEmptyState(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    icon: String = "bookOpen",
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = LocalTf.current
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = TfSpace.xxxl, vertical = TfSpace.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TfSpace.sm),
    ) {
        TfIcon(icon, size = 30, color = c.labelQuaternary)
        Spacer(Modifier.height(TfSpace.xs))
        TfText(title, T.headline, c.label, align = TextAlign.Center)
        if (!detail.isNullOrBlank()) {
            TfText(detail, T.subheadline, c.labelSecondary, align = TextAlign.Center)
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(TfSpace.sm))
            TfTintedButton(actionLabel, onAction)
        }
    }
}

/**
 * A search returned nothing.
 *
 * Names the term that found nothing, because "No results" alone leaves the reader unsure whether
 * the search ran at all.
 */
@Composable
fun TfNoResultsState(query: String, title: String, detail: String? = null, modifier: Modifier = Modifier) {
    val c = LocalTf.current
    Column(
        modifier.fillMaxWidth().padding(horizontal = TfSpace.xxxl, vertical = TfSpace.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TfSpace.xs),
    ) {
        TfText(title, T.headline, c.label, align = TextAlign.Center)
        TfText(
            text = detail ?: query,
            style = T.subheadline,
            color = c.labelSecondary,
            align = TextAlign.Center,
        )
    }
}

/**
 * Something recoverable went wrong.
 *
 * Retry is the action; [detail] carries the reason when there is one worth reading. Technical
 * text belongs in logs, not here.
 */
@Composable
fun TfErrorState(
    message: String,
    retryLabel: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
) {
    val c = LocalTf.current
    Column(
        modifier.fillMaxSize().padding(TfSpace.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        TfText(message, T.headline, c.label, align = TextAlign.Center)
        if (!detail.isNullOrBlank()) {
            Spacer(Modifier.height(TfSpace.xs))
            TfText(detail, T.subheadline, c.labelSecondary, align = TextAlign.Center)
        }
        Spacer(Modifier.height(TfSpace.xl))
        TfTintedButton(retryLabel, onRetry)
    }
}

/**
 * An inline problem, reported where it happened.
 *
 * This is the right shape for most failures: a save that did not go through, a section that
 * could not load. It leaves the rest of the screen usable, which an alert does not.
 */
@Composable
fun TfInlineError(
    message: String,
    modifier: Modifier = Modifier,
    retryLabel: String? = null,
    onRetry: (() -> Unit)? = null,
) {
    val c = LocalTf.current
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.destructive.copy(alpha = if (c.isLight) 0.08f else 0.14f))
            .padding(horizontal = TfSpace.md, vertical = TfSpace.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TfSpace.sm),
    ) {
        TfIcon("x", size = 15, color = c.destructive)
        TfText(message, T.footnote, c.label, modifier = Modifier.weight(1f))
        if (retryLabel != null && onRetry != null) {
            Spacer(Modifier.width(TfSpace.xs))
            TfPlainButton(retryLabel, onRetry, size = TfButtonSize.Small)
        }
    }
}

/**
 * The device is offline.
 *
 * States that saved work is kept and will go up later, because the product is offline-first and
 * the reader has no way to know that unless it is said.
 */
@Composable
fun TfOfflineState(title: String, detail: String, modifier: Modifier = Modifier) {
    val c = LocalTf.current
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.fillSecondary)
            .padding(horizontal = TfSpace.md, vertical = TfSpace.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TfSpace.md),
    ) {
        TfIcon("server", size = 17, color = c.labelTertiary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TfText(title, T.footnoteEmphasized, c.label)
            TfText(detail, T.caption1, c.labelSecondary)
        }
    }
}

/**
 * Work is syncing in the background.
 *
 * Quiet by design: the reader did not ask for this and does not need to act on it, so it
 * reports and gets out of the way.
 */
@Composable
fun TfSyncState(message: String, modifier: Modifier = Modifier) {
    val c = LocalTf.current
    Row(
        modifier.fillMaxWidth().padding(horizontal = TfSpace.lg, vertical = TfSpace.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TfSpace.sm),
    ) {
        TfActivityIndicator(size = 13)
        TfText(message, T.caption1, c.labelTertiary, maxLines = 1)
    }
}

/**
 * A permission the product needs was declined.
 *
 * Explains what the feature does with it and points at Settings, since the system will not ask
 * a second time.
 */
@Composable
fun TfPermissionState(
    title: String,
    detail: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalTf.current
    Column(
        modifier.fillMaxWidth().padding(horizontal = TfSpace.xxl, vertical = TfSpace.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TfSpace.sm),
    ) {
        TfIcon("lock", size = 26, color = c.labelQuaternary)
        Spacer(Modifier.height(TfSpace.xs))
        TfText(title, T.headline, c.label, align = TextAlign.Center)
        TfText(detail, T.subheadline, c.labelSecondary, align = TextAlign.Center)
        Spacer(Modifier.height(TfSpace.sm))
        TfTintedButton(actionLabel, onAction)
    }
}
