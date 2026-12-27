package com.example.tafakkurai.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfText

/**
 * A month laid out as a seven-column grid: a weekday header, blank cells before the 1st, then
 * one cell per day. The caller draws each day — its colour, marker, selection and semantics —
 * inside the [cellModifier] it is handed, which already carries the cell's width and height.
 *
 * @param weekdayLabels seven short labels in display order (the order [leadingBlanks] assumes).
 * @param leadingBlanks empty cells before day 1, 0..6.
 */
@Composable
fun TfMonthGrid(
    weekdayLabels: List<String>,
    leadingBlanks: Int,
    dayCount: Int,
    modifier: Modifier = Modifier,
    cellHeight: Dp = 44.dp,
    spacing: Dp = 4.dp,
    cell: @Composable (day: Int, cellModifier: Modifier) -> Unit,
) {
    val c = LocalTf.current
    require(weekdayLabels.size == DAYS_IN_WEEK) { "a month grid needs seven weekday labels" }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing)) {
        // The weekday header is decoration for sighted readers; every day cell states its own
        // full date to assistive technology, so the header is hidden from it.
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(spacing)) {
            weekdayLabels.forEach { label ->
                TfText(
                    label,
                    T.caption1,
                    c.labelTertiary,
                    align = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f).padding(bottom = 2.dp),
                )
            }
        }
        val cells: List<Int?> = List(leadingBlanks.coerceIn(0, DAYS_IN_WEEK - 1)) { null } + (1..dayCount).toList()
        cells.chunked(DAYS_IN_WEEK).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                week.forEach { day ->
                    val cellModifier = Modifier.weight(1f).height(cellHeight)
                    if (day == null) Box(cellModifier) else cell(day, cellModifier)
                }
                repeat(DAYS_IN_WEEK - week.size) { Box(Modifier.weight(1f).height(cellHeight)) }
            }
        }
    }
}

private const val DAYS_IN_WEEK = 7
