package com.example.tafakkurai.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.example.tafakkurai.ui.*
import kotlin.math.abs
import kotlin.math.roundToInt

/** Keep the same position when rotation or larger type changes the measured title height. */
@OptIn(ExperimentalMaterial3Api::class)
internal fun TopAppBarState.titleHeight(expanded: Int, inline: Int): Int {
    val range = (expanded - inline).coerceAtLeast(0).toFloat()
    if (heightOffsetLimit != -range) {
        val fraction = collapsedFraction
        heightOffsetLimit = -range
        heightOffset = -range * fraction
    }
    return maxOf(expanded, inline) + heightOffset.roundToInt()
}

/** Measure both titles so wrapping and text scaling determine the scroll range. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TfCollapsingTitle(
    state: TopAppBarState,
    inlineTitle: String,
    trailing: @Composable () -> Unit,
    expanded: @Composable RowScope.() -> Unit,
) {
    val c = LocalTf.current
    val reduceMotion = rememberReducedMotionState()
    val compact by remember(state) { derivedStateOf { state.collapsedFraction >= 0.5f } }
    val chrome = if (compact) Modifier.background(c.chrome).drawBottomHairline(c.separator) else Modifier
    Row(
        Modifier.fillMaxWidth().then(chrome).padding(end = TfSpace.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Layout(
            modifier = Modifier.weight(1f).clipToBounds(),
            content = {
                Row(
                    Modifier.fillMaxWidth().padding(start = TfLayout.screenMargin)
                        .padding(vertical = TfSpace.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    content = expanded,
                )
                // Balance the trailing control to centre the name on the screen.
                Box(
                    Modifier.fillMaxWidth().heightIn(min = TfLayout.navBarHeight)
                        .padding(start = TfLayout.touchTarget + TfSpace.sm),
                    contentAlignment = Alignment.Center,
                ) {
                    TfText(
                        inlineTitle, T.headline, c.label, Modifier.semantics { heading() },
                        align = TextAlign.Center, maxLines = 1,
                    )
                }
            },
        ) { children, constraints ->
            val large = children[0].measure(constraints)
            val small = children[1].measure(constraints)
            val height = state.titleHeight(large.height, small.height)
            layout(constraints.maxWidth, height) {
                // Only place the active title so hidden actions cannot receive taps or focus.
                val title = if (compact) small else large
                title.placeRelativeWithLayer(0, (height - title.height) / 2) {
                    alpha = if (reduceMotion) 1f else abs(2f * state.collapsedFraction - 1f)
                }
            }
        }
        trailing()
    }
}
