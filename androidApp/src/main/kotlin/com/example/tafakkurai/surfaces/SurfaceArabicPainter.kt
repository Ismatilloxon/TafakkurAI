package com.example.tafakkurai.surfaces

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.example.tafakkurai.R
import kotlin.math.roundToInt

/**
 * Arabic scripture for Android home-screen widgets, drawn into a bitmap.
 *
 * Two constraints meet here. `RemoteViews` cannot be given a custom `Typeface` — a `TextView`
 * in a widget renders in the launcher's process with the system face — and the system Arabic
 * face drops harakat, which turns a vowelled ayah into an unpointed approximation. So the
 * verse is typeset here, in this process, with the bundled Amiri Quran face, and handed over
 * as an image. It is the same reason [SurfaceRadarPainter] exists.
 *
 * The bitmap is bounded deliberately: an oversized one blows the binder transaction and the
 * launcher silently drops the provider.
 *
 * Nothing about the text is altered. No truncation, no normalisation, no stripping of marks —
 * the string arrives from the shared snapshot verbatim and is laid out as given. When it does
 * not fit, the type size steps down; it is never cut, because a verse cut mid-sentence is
 * worse than a small verse.
 */
internal object SurfaceArabicPainter {

    /** Widest bitmap worth producing. Beyond this the transaction, not the layout, is the limit. */
    private const val MAX_WIDTH_DP = 420

    /** Tallest bitmap worth producing, for the same reason. */
    private const val MAX_HEIGHT_DP = 320

    /** Steps the type walks down while looking for a size that fits the given height. */
    private val SIZES_SP = listOf(22f, 20f, 18f, 16f, 14f, 12f, 11f)

    /**
     * Typesets [text] right-to-left into a transparent bitmap at most [widthDp] × [maxHeightDp].
     *
     * Returns null when there is no room to draw anything legible, which the caller renders as
     * absence — a 2×1 widget shows the citation and the meaning rather than an illegible smear.
     */
    fun draw(
        context: Context,
        text: String,
        widthDp: Int,
        maxHeightDp: Int,
        largestSp: Float = SIZES_SP.first(),
    ): Bitmap? {
        if (text.isBlank()) return null
        val density = context.resources.displayMetrics.density
        val width = (widthDp.coerceAtMost(MAX_WIDTH_DP) * density).roundToInt()
        val maxHeight = (maxHeightDp.coerceAtMost(MAX_HEIGHT_DP) * density).roundToInt()
        if (width < 64 || maxHeight < 32) return null

        val typeface = ResourcesCompat.getFont(context, R.font.amiri_quran)
        val paint = TextPaint().apply {
            isAntiAlias = true
            color = ContextCompat.getColor(context, R.color.surface_text)
            // A missing font is not fatal: the verse still reads in the platform face, it
            // just loses its marks. Failing to draw at all would be worse.
            if (typeface != null) this.typeface = typeface
        }

        // The largest size whose layout fits. Arabic ascenders and the marks above them need
        // room Latin copy does not, so the extra leading matches the 2.0 line-height multiplier
        // the in-app reader uses.
        var layout: StaticLayout? = null
        for (sizeSp in SIZES_SP.filter { it <= largestSp }) {
            paint.textSize = sizeSp * context.resources.displayMetrics.scaledDensity
            val candidate = build(text, paint, width, sizeSp * density)
            if (candidate.height <= maxHeight) { layout = candidate; break }
            layout = candidate
        }
        val typeset = layout ?: return null
        val height = typeset.height.coerceAtMost(maxHeight)
        if (height < 16) return null

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).let(typeset::draw)
        return bitmap
    }

    private fun build(text: String, paint: TextPaint, width: Int, extraLeading: Float): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            // ALIGN_NORMAL with an RTL paragraph direction sets the verse flush right and lets
            // the shaper join and order the letters itself. Forcing ALIGN_OPPOSITE instead would
            // right-align the glyphs while leaving them in logical order.
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(android.text.TextDirectionHeuristics.RTL)
            .setLineSpacing(extraLeading * 0.5f, 1f)
            .setIncludePad(true)
            .build()
}
