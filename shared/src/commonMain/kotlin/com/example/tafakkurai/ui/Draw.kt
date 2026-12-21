package com.example.tafakkurai.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.ui.components.rememberReducedMotion
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// ─────────────────────────────────────────────────────────────────────────────
// Drawn elements: rules, indicators and the small set of charts the product
// actually reads data into. Nothing here is decorative.
// ─────────────────────────────────────────────────────────────────────────────

// ── Rules ────────────────────────────────────────────────────────────────────

/**
 * Draws a separator exactly one device pixel thick, at the bottom edge.
 *
 * A pixel rather than [androidx.compose.ui.unit.Dp]: `0.5.dp` renders 1.5 physical pixels on a
 * 3x iPhone and reads as a grey band, which is why the previous bars looked heavier than the
 * system's. This matches what the platform draws at any scale factor.
 */
fun Modifier.drawBottomHairline(color: Color): Modifier = drawBehind {
    val y = size.height - TfStroke.hairlinePx / 2f
    drawLine(color, Offset(0f, y), Offset(size.width, y), TfStroke.hairlinePx)
}

/** The same rule at the top edge, for a bar sitting below content. */
fun Modifier.drawTopHairline(color: Color): Modifier = drawBehind {
    val y = TfStroke.hairlinePx / 2f
    drawLine(color, Offset(0f, y), Offset(size.width, y), TfStroke.hairlinePx)
}

/** Fills the element with a separator colour; pair it with [hairlineThickness]. */
fun Modifier.drawHairline(color: Color): Modifier = drawBehind { drawRect(color) }

/**
 * One device pixel expressed as a [Dp].
 *
 * Converting at the current density is the only way to ask for a true hairline: a literal
 * `0.5.dp` is 1.5 pixels on a 3x screen and 1 on a 2x one, so the same rule would look
 * different on two phones.
 */
val hairlineThickness: Dp
    @Composable get() = with(LocalDensity.current) { TfStroke.hairlinePx.toDp() }

// ── Activity ─────────────────────────────────────────────────────────────────

/**
 * The platform's indeterminate spinner: a ring of tapering spokes rotating in steps.
 *
 * Replaces the pulsing gradient orb that stood in for progress before. That orb looped forever
 * whether or not anything was happening, carried a sparkle in the middle and a purple gradient
 * around it; none of that told the reader how long to wait.
 *
 * Under Reduce Motion the spokes hold still rather than rotate, so the shape still reads as a
 * busy indicator without anything moving.
 */
@Composable
fun TfActivityIndicator(
    size: Int = 20,
    color: Color? = null,
    modifier: Modifier = Modifier,
) {
    val c = LocalTf.current
    val tint = color ?: c.labelTertiary
    val reduced = rememberReducedMotion()
    val spokes = 8
    val step = 360f / spokes

    val sweep by rememberInfiniteTransition(label = "activity").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing)),
        label = "activity-rotation",
    )
    // Snap to whole spokes rather than sweeping continuously: the platform's spinner steps.
    val rotation = if (reduced) 0f else (sweep / step).toInt() * step

    Canvas(modifier.size(size.dp).rotate(rotation)) {
        val radius = this.size.minDimension / 2f
        val spokeWidth = radius * 0.22f
        val inner = radius * 0.46f
        repeat(spokes) { i ->
            val angle = (i * step - 90f) * (3.14159265f / 180f)
            val fade = 0.18f + 0.82f * (i.toFloat() / (spokes - 1))
            drawLine(
                color = tint.copy(alpha = tint.alpha * fade),
                start = Offset(radius + inner * cos(angle), radius + inner * sin(angle)),
                end = Offset(radius + radius * 0.92f * cos(angle), radius + radius * 0.92f * sin(angle)),
                strokeWidth = spokeWidth,
                cap = StrokeCap.Round,
            )
        }
    }
}

/**
 * A quiet concentric mark used as the visual anchor of an empty or resting state.
 *
 * Kept under its original name because several screens place it, but it no longer breathes: the
 * old version ran a 2.4-second pulse forever, filled itself with an accent-to-purple gradient
 * and put a sparkle at its centre. A state that is waiting for the reader should not be the
 * most animated thing on screen, so this draws two still rings in the palette's own accent.
 */
@Composable
fun BreathOrb(size: Int = 120, color: Color, purple: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(size.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size.dp)) {
            val r = this.size.minDimension / 2f
            drawCircle(color.copy(alpha = 0.10f), radius = r * 0.92f)
            drawCircle(
                color.copy(alpha = 0.32f),
                radius = r * 0.92f,
                style = Stroke(TfStroke.hairlinePx * 1.5f),
            )
            drawCircle(color.copy(alpha = 0.18f), radius = r * 0.54f)
        }
    }
}

// ── Charts ───────────────────────────────────────────────────────────────────

/**
 * A ring gauge for a single bounded value, sweeping clockwise from twelve o'clock.
 *
 * Reports its value to assistive technology, so the arc is never the only way to read it.
 */
@Composable
fun RingGauge(
    value: Float,
    color: Color,
    track: Color,
    strokeWidth: Float = 6f,
    size: Int = 120,
    modifier: Modifier = Modifier,
    content: @Composable (() -> Unit)? = null,
) {
    val bounded = value.coerceIn(0f, 1f)
    Box(
        modifier
            .size(size.dp)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(bounded, 0f..1f) },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size.dp)) {
            val sw = strokeWidth.dp.toPx()
            val inset = sw / 2f
            val arcSize = Size(this.size.width - sw, this.size.height - sw)
            drawArc(track, -90f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(sw))
            if (bounded > 0f) {
                drawArc(
                    color, -90f, 360f * bounded, false, Offset(inset, inset), arcSize,
                    style = Stroke(sw, cap = StrokeCap.Round),
                )
            }
        }
        content?.invoke()
    }
}

/**
 * The balance radar: one axis per life dimension, each value 0..1.
 *
 * A single accent draws the shape so the figure reads as one reading rather than as five
 * competing colours; the per-axis dots keep their own tints only as identifiers.
 */
@Composable
fun RadarChart(
    values: List<Float>,
    colors: List<Color>,
    grid: Color,
    size: Int = 220,
    modifier: Modifier = Modifier,
) {
    if (values.isEmpty()) return
    Canvas(modifier.size(size.dp)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val r = min(cx, cy) * 0.82f
        val n = values.size
        fun pt(i: Int, rad: Float): Offset {
            val ang = (-90f + i * 360f / n) * (3.14159265f / 180f)
            return Offset(cx + rad * cos(ang), cy + rad * sin(ang))
        }
        for (ring in 1..4) {
            val rr = r * ring / 4f
            val path = Path()
            for (i in 0 until n) {
                val p = pt(i, rr)
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            path.close()
            drawPath(path, grid, style = Stroke(TfStroke.hairlinePx))
        }
        for (i in 0 until n) drawLine(grid, Offset(cx, cy), pt(i, r), TfStroke.hairlinePx)

        val shape = Path()
        for (i in 0 until n) {
            val p = pt(i, r * values[i].coerceIn(0f, 1f))
            if (i == 0) shape.moveTo(p.x, p.y) else shape.lineTo(p.x, p.y)
        }
        shape.close()
        val lead = colors.firstOrNull() ?: grid
        drawPath(shape, lead.copy(alpha = 0.14f))
        drawPath(shape, lead, style = Stroke(1.5.dp.toPx()))
        for (i in 0 until n) {
            drawCircle(colors[i % colors.size], 3.dp.toPx(), pt(i, r * values[i].coerceIn(0f, 1f)))
        }
    }
}

/**
 * A short bar series — a week of minutes, hours or counts.
 *
 * The most recent bar carries the full accent and the rest are held back, so the shape of the
 * week reads before any single day does.
 */
@Composable
fun MiniBars(
    data: List<Float>,
    color: Color,
    track: Color,
    modifier: Modifier = Modifier,
    highlightLast: Boolean = true,
) {
    if (data.isEmpty()) return
    Canvas(modifier) {
        val maxV = (data.maxOrNull() ?: 1f).coerceAtLeast(0.0001f)
        val gap = size.width * 0.05f
        val bw = (size.width - gap * (data.size - 1)) / data.size
        val radius = (bw / 2.5f).coerceAtMost(3.dp.toPx())
        data.forEachIndexed { i, v ->
            val h = (v / maxV) * size.height
            val x = i * (bw + gap)
            val fill = if (highlightLast && i == data.lastIndex) color else color.copy(alpha = 0.38f)
            drawBar(track, x, 0f, bw, size.height, radius)
            if (h > 0f) drawBar(fill, x, size.height - h, bw, h, radius)
        }
    }
}

private fun DrawScope.drawBar(color: Color, x: Float, y: Float, w: Float, h: Float, radius: Float) {
    drawRoundRect(
        color = color,
        topLeft = Offset(x, y),
        size = Size(w, h.coerceAtLeast(0f)),
        cornerRadius = CornerRadius(radius, radius),
    )
}
