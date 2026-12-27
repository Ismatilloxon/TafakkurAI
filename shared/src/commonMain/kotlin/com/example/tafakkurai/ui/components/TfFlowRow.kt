package com.example.tafakkurai.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.example.tafakkurai.ui.TfSpace

/**
 * Lays children out left to right at their natural width and wraps to a new row when the next one
 * does not fit. Items in a row share its centre line.
 *
 * Chips belong here rather than in a fixed number of columns: a long translation ("Воодушевление",
 * "Баракали") takes the room it needs instead of being squeezed into a third of the row.
 */
@Composable
fun TfFlowRow(
    modifier: Modifier = Modifier,
    horizontalSpacing: Dp = TfSpace.sm,
    verticalSpacing: Dp = TfSpace.sm,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val hGap = horizontalSpacing.roundToPx()
        val vGap = verticalSpacing.roundToPx()
        val maxWidth = constraints.maxWidth
        val placeables = measurables.map { it.measure(Constraints(maxWidth = maxWidth)) }
        val rows = flowRows(placeables.map { it.width }, maxWidth, hGap).map { row -> row.map { placeables[it] } }
        val rowHeights = rows.map { row -> row.maxOf { it.height } }
        val contentWidth = rows.maxOfOrNull { row -> row.sumOf { it.width } + hGap * (row.size - 1) } ?: 0
        val contentHeight = rowHeights.sum() + vGap * (rows.size - 1).coerceAtLeast(0)
        val width = contentWidth.coerceIn(constraints.minWidth, maxWidth)
        val height = contentHeight.coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            var y = 0
            rows.forEachIndexed { index, row ->
                var x = 0
                row.forEach { placeable: Placeable ->
                    placeable.placeRelative(x, y + (rowHeights[index] - placeable.height) / 2)
                    x += placeable.width + hGap
                }
                y += rowHeights[index] + vGap
            }
        }
    }
}

/**
 * Groups item indices into rows: each row takes items while they fit [maxWidth] with [gap] between
 * them. An item wider than the row gets a row of its own.
 */
internal fun flowRows(widths: List<Int>, maxWidth: Int, gap: Int): List<List<Int>> {
    val rows = mutableListOf<MutableList<Int>>()
    var used = 0
    widths.forEachIndexed { index, width ->
        val row = rows.lastOrNull()
        if (row == null || used + gap + width > maxWidth) {
            rows += mutableListOf(index)
            used = width
        } else {
            row += index
            used += gap + width
        }
    }
    return rows
}
