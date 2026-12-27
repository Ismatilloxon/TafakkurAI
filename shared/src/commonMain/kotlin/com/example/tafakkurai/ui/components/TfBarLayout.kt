package com.example.tafakkurai.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfSpace
import kotlin.math.roundToInt

/**
 * The three slots of a bar: a leading action, a title, a trailing action.
 *
 * The title sits on the bar's centre line when it fits between the wider action and its mirror
 * image; otherwise it takes the room left between the two actions. Each action keeps its natural
 * width, up to [maxActionFraction] of the bar, so a long translated "Cancel" cannot push the title
 * off the bar or squeeze it to an ellipsis while space is free.
 */
@Composable
fun TfBarLayout(
    modifier: Modifier = Modifier,
    leading: @Composable () -> Unit = {},
    trailing: @Composable () -> Unit = {},
    gap: Dp = TfSpace.xs,
    maxActionFraction: Float = 0.4f,
    title: @Composable () -> Unit,
) {
    // Each action slot is one box, so a slot holding two controls measures as one.
    val slotContents = listOf<@Composable () -> Unit>(
        { Box(contentAlignment = Alignment.CenterStart) { leading() } },
        title,
        { Box(contentAlignment = Alignment.CenterEnd) { trailing() } },
    )
    Layout(contents = slotContents, modifier = modifier) { slots, constraints ->
        val gapPx = gap.roundToPx()
        val bounded = constraints.hasBoundedWidth
        val actionCap = if (bounded) (constraints.maxWidth * maxActionFraction).roundToInt() else Constraints.Infinity
        val actionConstraints = Constraints(maxWidth = actionCap, maxHeight = constraints.maxHeight)
        val lead = slots[0].firstOrNull()?.measure(actionConstraints)
        val trail = slots[2].firstOrNull()?.measure(actionConstraints)
        val titleMeasurable = slots[1].firstOrNull()
        val leadWidth = lead?.width ?: 0
        val trailWidth = trail?.width ?: 0
        val natural = titleMeasurable?.maxIntrinsicWidth(constraints.maxHeight) ?: 0
        val width = if (bounded) constraints.maxWidth else leadWidth + trailWidth + natural + 2 * gapPx
        val placement = barTitlePlacement(width, leadWidth, trailWidth, natural, gapPx)
        val titlePlaceable = titleMeasurable?.measure(
            Constraints(maxWidth = placement.slotWidth, maxHeight = constraints.maxHeight),
        )
        val height = maxOf(constraints.minHeight, lead?.height ?: 0, titlePlaceable?.height ?: 0, trail?.height ?: 0)
        layout(width, height) {
            lead?.placeRelative(0, (height - lead.height) / 2)
            trail?.placeRelative(width - trail.width, (height - trail.height) / 2)
            titlePlaceable?.let {
                val x = placement.slotStart + (placement.slotWidth - it.width) / 2
                it.placeRelative(x, (height - it.height) / 2)
            }
        }
    }
}

/** Where a bar's title goes: [slotStart] and [slotWidth] in pixels; the title centres in the slot. */
internal data class BarTitlePlacement(val slotStart: Int, val slotWidth: Int, val centredOnBar: Boolean)

internal fun barTitlePlacement(width: Int, leadWidth: Int, trailWidth: Int, titleWidth: Int, gap: Int): BarTitlePlacement {
    val side = maxOf(leadWidth, trailWidth) + gap
    val centred = (width - 2 * side).coerceAtLeast(0)
    if (titleWidth <= centred) return BarTitlePlacement(side, centred, centredOnBar = true)
    val start = if (leadWidth > 0) leadWidth + gap else 0
    val end = if (trailWidth > 0) width - trailWidth - gap else width
    return BarTitlePlacement(start, (end - start).coerceAtLeast(0), centredOnBar = false)
}

/**
 * A bar's title: one line, a heading for assistive technology, shrinking a little before it
 * ever truncates.
 */
@Composable
fun TfBarTitle(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = T.headline,
    color: Color = LocalTf.current.label,
) {
    TfFitText(
        text = text,
        style = style,
        color = color,
        modifier = modifier.semantics { heading() },
        align = TextAlign.Center,
        maxLines = 1,
        minScale = 0.8f,
    )
}
