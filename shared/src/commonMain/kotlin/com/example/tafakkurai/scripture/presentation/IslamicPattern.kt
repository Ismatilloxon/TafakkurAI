package com.example.tafakkurai.scripture.presentation

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The eight-point star (khātam sulaymānī) drawn as a quiet field behind scripture.
 *
 * It is two squares, one rotated 45°, repeated on a square lattice: the simplest girih figure
 * and the one most widely cut into mushaf covers and mosque screens, so it reads as the right
 * tradition rather than as generic ornament.
 *
 * Three rules keep it from becoming decoration that competes with the text it sits behind:
 *
 *  1. Stroke only, never fill. A filled pattern changes the effective background luminance and
 *     breaks the contrast the text was checked against.
 *  2. Alpha in the low hundredths, so it is visible as texture at arm's length and invisible as
 *     shapes. Arabic with harakat is dense; anything stronger reads as noise behind the marks.
 *  3. Clipped to its own bounds and drawn behind content, so it never affects layout, line
 *     breaking or the measured height of a verse.
 */
fun Modifier.islamicStarField(
    color: Color,
    cell: Dp = 34.dp,
    alpha: Float = 0.055f,
    strokeWidth: Dp = 0.8.dp,
): Modifier = drawBehind {
    val step = cell.toPx()
    if (step <= 0f) return@drawBehind
    val tint = color.copy(alpha = alpha)
    val stroke = Stroke(width = strokeWidth.toPx())
    val side = step * 0.56f
    val square = Path().apply {
        moveTo(-side / 2f, -side / 2f)
        lineTo(side / 2f, -side / 2f)
        lineTo(side / 2f, side / 2f)
        lineTo(-side / 2f, side / 2f)
        close()
    }
    // One extra cell on every edge: a star whose centre sits outside the box still draws the
    // arms that fall inside it, so the field has no visible margin.
    val columns = (size.width / step).toInt() + 2
    val rows = (size.height / step).toInt() + 2
    clipRect {
        for (row in -1 until rows) {
            for (column in -1 until columns) {
                translate(left = column * step + step / 2f, top = row * step + step / 2f) {
                    drawPath(square, tint, style = stroke)
                    rotate(degrees = 45f, pivot = Offset.Zero) {
                        drawPath(square, tint, style = stroke)
                    }
                }
            }
        }
    }
}
