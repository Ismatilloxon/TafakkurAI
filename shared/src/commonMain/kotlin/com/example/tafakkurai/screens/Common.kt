package com.example.tafakkurai.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.ui.*
import com.example.tafakkurai.ui.components.LocalFloatingTabInset
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

// ─────────────────────────────────────────────────────────────────────────────
// Shared screen scaffolding for the screens/ package.
//
// App.kt hosts each screen inside a status-bar-inset Box; tab roots scroll the
// whole screen, detail screens pin a BackBar above a scrolling body.
// ─────────────────────────────────────────────────────────────────────────────

/** Horizontal inset for content a screen places itself, matching the grouped sections. */
val HPAD = TfLayout.screenMargin.value.toInt()

/**
 * Space left below a tab root's content.
 *
 * Covers the tab bar, the home indicator and the assistant button, so the last row of a list is
 * reachable rather than sitting under the bar.
 */
private const val TAB_ROOT_BOTTOM_PAD = 116

/** Scrolling region that fills the height left under a header row (tab-root screens). */
@Composable
fun ColumnScope.ScrollScreen(
    bottomPad: Int = TAB_ROOT_BOTTOM_PAD,
    gap: Int = TfSpace.lg.value.toInt(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(top = TfSpace.sm, bottom = bottomPad.dp + LocalFloatingTabInset.current),
        verticalArrangement = Arrangement.spacedBy(gap.dp),
        content = content,
    )
}

/** Scrolling body that fills the height left under a pinned BackBar. */
@Composable
fun ColumnScope.ScrollBody(
    bottomPad: Int = TAB_ROOT_BOTTOM_PAD,
    gap: Int = TfSpace.lg.value.toInt(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(top = TfSpace.lg, bottom = bottomPad.dp + LocalFloatingTabInset.current),
        verticalArrangement = Arrangement.spacedBy(gap.dp),
        content = content,
    )
}

/** A content surface already inset to the standard screen margin. */
@Composable
fun InsetCard(
    pad: Int = 16,
    radius: Int = TfRadius.group.value.toInt(),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = TfLayout.screenMargin),
        pad = pad,
        radius = radius,
        onClick = onClick,
        content = content,
    )
}

/**
 * The per-aspect block heading on Today.
 *
 * Plain text in the section-header role. Each block used to carry a coloured dot for its life
 * dimension, which put six unrelated hues down one scroll and said nothing the label did not
 * already say; the dimension colours stay where they carry data, in the balance chart.
 */
@Composable
fun AspectHeading(label: String) {
    val c = LocalTf.current
    TfText(
        label,
        T.sectionHeader,
        c.labelSecondary,
        Modifier
            .fillMaxWidth()
            .padding(
                start = TfLayout.screenMargin,
                end = TfLayout.screenMargin,
                top = TfSpace.xs,
                bottom = TfSpace.xxs,
            )
            .semantics { heading() },
    )
}

/**
 * One figure in a row of equal-width metrics.
 *
 * The figure is set in the numeric face so a row of them lines up on the decimal, and the label
 * sits under it in the footnote role. No card of its own: the row is the group.
 */
@Composable
fun RowScope.StatTile(value: String, label: String, color: Color? = null) {
    val c = LocalTf.current
    Column(
        Modifier.weight(1f).padding(vertical = TfSpace.sm),
        verticalArrangement = Arrangement.spacedBy(TfSpace.xxs),
    ) {
        TfText(value, T.numericLarge.copy(fontSize = T.title3.fontSize), color ?: c.label, maxLines = 1)
        TfText(label, T.footnote, c.labelSecondary, maxLines = 2)
    }
}

/** Privacy note reused on private and on-device screens. */
@Composable
fun PrivacyFooter(text: String) {
    val c = LocalTf.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = TfLayout.screenMargin + TfLayout.rowInset, vertical = TfSpace.xs),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(TfSpace.sm),
    ) {
        TfIcon("lock", size = 13, color = c.labelTertiary)
        TfText(text, T.footnote, c.labelSecondary)
    }
}
