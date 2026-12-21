package com.example.tafakkurai.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfMotion
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.TfText
import androidx.compose.foundation.layout.size

/**
 * The frame shared by the first-run setup steps.
 *
 * Progress sits at the top as a row of filled segments with the step stated in words beside it —
 * the bar alone would leave the count to be inferred from a length, and a reader using VoiceOver
 * would get nothing at all. The question is the screen's title in the large-title role, its
 * explanation follows in body, and the one action that advances is pinned at the bottom within
 * thumb reach, where the platform keeps it.
 */
@Composable
fun TfSetupScaffold(
    step: Int,
    totalSteps: Int,
    title: String,
    subtitle: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalTf.current
    Column(
        Modifier
            .fillMaxSize()
            .background(c.groupedBackground)
            .windowInsetsPadding(WindowInsets.systemBars),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = TfLayout.screenMargin, end = TfLayout.screenMargin, top = TfSpace.md),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(TfSpace.xs)) {
                repeat(totalSteps) { index ->
                    val fill by animateColorAsState(
                        if (index < step) c.accent else c.fill,
                        TfMotion.enter(),
                        label = "setupStep",
                    )
                    Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(fill))
                }
            }
            TfText(
                tr("setup.step", step, totalSteps),
                T.footnote,
                c.labelSecondary,
                Modifier.padding(top = TfSpace.sm),
            )
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TfLayout.screenMargin),
        ) {
            Spacer(Modifier.height(TfSpace.xxxl))
            TfText(title, T.largeTitle, c.label, Modifier.semantics { heading() })
            TfText(
                subtitle,
                T.body,
                c.labelSecondary,
                Modifier.padding(top = TfSpace.sm).widthIn(max = 420.dp),
            )
            Spacer(Modifier.height(TfSpace.xxl))
            content()
            Spacer(Modifier.height(TfSpace.xxl))
        }

        TfPrimaryButton(
            label = primaryLabel,
            onClick = onPrimary,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = TfLayout.screenMargin,
                    end = TfLayout.screenMargin,
                    top = TfSpace.sm,
                    bottom = TfSpace.lg,
                ),
            size = TfButtonSize.Large,
        )
    }
}

/**
 * A group of mutually exclusive choices, on one grouped surface.
 *
 * Call it with [TfRadioRow]s. It carries no border: the surface already separates the group from
 * the page behind it, and an outline around a filled shape only thickens the edge.
 */
@Composable
fun TfChoiceGroup(content: @Composable ColumnScope.() -> Unit) {
    val c = LocalTf.current
    Column(
        Modifier.fillMaxWidth().clip(com.example.tafakkurai.ui.TfShapes.group).background(c.surface),
        content = content,
    )
}

/**
 * One choice in a [TfChoiceGroup].
 *
 * The platform marks the chosen item with a trailing checkmark in the accent rather than a radio
 * ring, so this delegates to the shared choice row and keeps the hairline between rows at the
 * text inset. [showDivider] is false on the last row, where the surface's own edge ends the list.
 */
@Composable
fun TfRadioRow(
    title: String,
    detail: String?,
    selected: Boolean,
    onClick: () -> Unit,
    showDivider: Boolean,
) {
    val c = LocalTf.current
    Column {
        TfChoiceRow(
            title = title,
            selected = selected,
            onClick = onClick,
            detail = detail?.takeIf { it.isNotBlank() },
        )
        if (showDivider) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = TfLayout.rowInset)
                    .height(com.example.tafakkurai.ui.hairlineThickness)
                    .background(c.separator),
            )
        }
    }
}

/**
 * The mark that says which choice is current, for the palette tiles that cannot host a row.
 *
 * It is a checkmark in the accent, not a radio ring: that is the platform's own answer to "which
 * one is chosen", and it reads at a glance against a coloured preview where a thin ring does not.
 * Purely visual — the selected state is announced by whatever control contains it.
 */
@Composable
fun TfRadioIndicator(selected: Boolean) {
    val c = LocalTf.current
    Box(Modifier.size(22.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
        if (selected) {
            com.example.tafakkurai.ui.TfIcon("check", size = 17, color = c.accent)
        }
    }
}
