package com.example.tafakkurai.surfaces

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.core.content.ContextCompat
import com.example.tafakkurai.R
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The balance radar for Android home-screen widgets.
 *
 * `RemoteViews` cannot host a custom `View`, so the figure is drawn into a bitmap and set with
 * `setImageViewBitmap`. The bitmap is bounded on purpose: an oversized one blows the binder
 * transaction and the launcher drops the provider.
 *
 * Geometry is identical to `RadarChart` in `Draw.kt` and to `SurfaceRadar` on iOS — first axis
 * at −90°, the rest clockwise, radius 0.82 of the half-size, four grid rings — so the same
 * person sees the same shape on either platform.
 *
 * Two rules come from the balance domain and are not styling choices:
 *
 *  1. An axis with no tracked value is `null`, never `0`. It contributes no vertex and no area;
 *     its spoke ends in a hollow tick at the outer ring.
 *  2. The value is a fan of wedges between **adjacent tracked** axes, not one closed polygon.
 *     A closed polygon draws an edge across each untracked spoke at whatever middle radius its
 *     neighbours happen to meet, which reads as a measured value where none exists.
 */
internal object SurfaceRadarPainter {

    /** Below this many tracked axes there is no shape to draw — two points are a line. */
    const val MIN_TRACKED_AXES = 3

    private const val MIN_DP = 96
    private const val MAX_DP = 220
    private const val MAX_PX = 480
    private const val GRID_RINGS = 4
    private const val RADIUS_FRACTION = 0.82f

    /**
     * Axis tint, matching `balanceColor` in Today.kt. Productivity and Spiritual take the label
     * colour deliberately: the figure reads as one reading, and the per-axis tints are
     * identifiers rather than a second accent.
     */
    fun axisColor(context: Context, key: String, tracked: Boolean): Int =
        ContextCompat.getColor(context, when {
            !tracked -> R.color.surface_separator
            key == "physical" -> R.color.surface_data_green
            key == "social" -> R.color.surface_data_cyan
            key == "financial" -> R.color.surface_data_gold
            key == "educational" -> R.color.surface_data_purple
            else -> R.color.surface_text
        })

    /** Edge length of the bitmap, in pixels, bounded at both ends. */
    fun sizePx(context: Context, availableDp: Int): Int {
        val density = context.resources.displayMetrics.density
        val dp = availableDp.coerceIn(MIN_DP, MAX_DP)
        return min((dp * density).roundToInt(), MAX_PX)
    }

    /**
     * Draws the figure, or returns null when there is nothing honest to draw — fewer than
     * [MIN_TRACKED_AXES] tracked axes, or no axes at all. A caller that gets null shows the
     * value rows and no chart; it never substitutes an empty circle for a missing reading.
     */
    fun draw(context: Context, axes: List<SurfaceAxis>, accent: Int, availableDp: Int): Bitmap? {
        if (axes.size < MIN_TRACKED_AXES) return null
        if (axes.count { it.value != null } < MIN_TRACKED_AXES) return null

        val size = sizePx(context, availableDp)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val centre = size / 2f
        val radius = centre * RADIUS_FRACTION
        val hairline = max(1f, context.resources.displayMetrics.density)

        val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = hairline
            color = ContextCompat.getColor(context, R.color.surface_separator)
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(71, Color.red(accent), Color.green(accent), Color.blue(accent)) // 28%
        }
        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * hairline
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = accent
        }
        val dot = Paint(Paint.ANTI_ALIAS_FLAG)

        fun pointX(index: Int, fraction: Float) =
            centre + cos(angleOf(index, axes.size)) * radius * fraction
        fun pointY(index: Int, fraction: Float) =
            centre + sin(angleOf(index, axes.size)) * radius * fraction

        for (ring in 1..GRID_RINGS) {
            val fraction = ring.toFloat() / GRID_RINGS
            val path = Path()
            axes.indices.forEach { i ->
                val x = pointX(i, fraction); val y = pointY(i, fraction)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            canvas.drawPath(path, grid)
        }
        axes.indices.forEach { i ->
            canvas.drawLine(centre, centre, pointX(i, 1f), pointY(i, 1f), grid)
        }

        // One wedge per adjacent tracked pair. An untracked axis leaves its wedges out entirely.
        axes.indices.forEach { i ->
            val a = axes[i].value ?: return@forEach
            val next = (i + 1) % axes.size
            val b = axes[next].value ?: return@forEach
            val wedge = Path().apply {
                moveTo(centre, centre)
                lineTo(pointX(i, a), pointY(i, a))
                lineTo(pointX(next, b), pointY(next, b))
                close()
            }
            canvas.drawPath(wedge, fill)
            canvas.drawLine(pointX(i, a), pointY(i, a), pointX(next, b), pointY(next, b), edge)
        }

        val dotRadius = 2.6f * hairline
        axes.forEachIndexed { i, axis ->
            val value = axis.value
            if (value != null) {
                dot.style = Paint.Style.FILL
                dot.color = axisColor(context, axis.key, tracked = true)
                canvas.drawCircle(pointX(i, value), pointY(i, value), dotRadius, dot)
            } else {
                dot.style = Paint.Style.STROKE
                dot.strokeWidth = hairline
                dot.color = ContextCompat.getColor(context, R.color.surface_separator)
                canvas.drawCircle(pointX(i, 1f), pointY(i, 1f), dotRadius, dot)
            }
        }
        return bitmap
    }

    /** First axis at −90°, the rest clockwise. Pure, so the geometry is unit-testable. */
    fun angleOf(index: Int, count: Int): Float =
        ((-90f + index * 360f / count) * (Math.PI.toFloat() / 180f))
}

/** One radar axis: its stable key and its typed 0..1 value, or null when nothing is tracked. */
internal data class SurfaceAxis(val key: String, val value: Float?)
