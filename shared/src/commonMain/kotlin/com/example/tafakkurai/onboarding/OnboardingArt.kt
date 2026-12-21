package com.example.tafakkurai.onboarding

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// ─────────────────────────────────────────────────────────────────────────────
//  Tafakkur onboarding — shared art + primitives.
//
//  Self-contained on purpose: everything here is drawn from the verified design
//  system (TfText / TfIcon / pressScale / LocalTf / Fonts / soft) plus Compose
//  Canvas. No dependency on inferred component signatures, so the module compiles
//  against only what is known-good.
// ─────────────────────────────────────────────────────────────────────────────

/** Accent-token → palette color for a slide. Mirrors §1 of the spec. */
fun accentOf(c: TfColors, key: String): Color = when (key) {
    "gold" -> c.gold
    "green" -> c.green
    "purple" -> c.purple
    "cyan" -> c.cyan
    "amber" -> c.warn
    else -> c.teal // "teal"
}

/** Auto-contrast label color for a filled CTA (dark text on light accents). */
fun onAccent(accent: Color): Color =
    if (accent.luminance() > 0.45f) Color(0xFF0B0E16) else Color.White

// ── Hero mark ───────────────────────────────────────────────────────────────
/**
 * The mark that stands above a welcome or sign-in screen: two concentric rings and a filled
 * centre, in the screen's own accent.
 *
 * It does not pulse. The three rings that used to expand forever, over a two-colour core, were
 * motion with nothing to say: nothing was loading, nothing was being waited for, and a reader who
 * has asked the system to reduce motion was given it anyway. [purple] is accepted for the call
 * sites that still pass it and is ignored — the mark takes one colour, the accent, like every
 * other accented thing in the product.
 */
@Composable
fun BreathingOrb(size: Int, accent: Color, purple: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(size.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            drawCircle(accent.copy(alpha = 0.18f), radius = r * 0.94f, center = center, style = Stroke(width = 1.5f))
            drawCircle(accent.copy(alpha = 0.30f), radius = r * 0.70f, center = center, style = Stroke(width = 1.5f))
            drawCircle(accent, radius = r * 0.44f, center = center)
        }
        TfIcon("moonStars", size = (size * 0.3f).toInt().coerceAtLeast(14), color = onAccent(accent))
    }
}

// ── Page dots (active dot elongates to a pill) ────────────────────────────────
@Composable
fun PageDots(count: Int, index: Int, accent: Color) {
    val c = LocalTf.current
    val description = tr("onb.page_indicator_a11y", index + 1, count)
    Row(
        modifier = Modifier.semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { i ->
            val on = i == index
            Box(
                Modifier
                    .height(6.dp)
                    .width(if (on) 22.dp else 6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (on) accent else c.fg4),
            )
        }
    }
}

// ── Full-width CTA (accent fill, auto-contrast label, press 0.94) ─────────────
@Composable
fun OnbCta(label: String, accent: Color, arrow: Boolean = true, onClick: () -> Unit) {
    val fg = onAccent(accent)
    Row(
        Modifier
            .fillMaxWidth()
            .then(pressScale(onClick, 0.94f))
            .clip(RoundedCornerShape(16.dp))
            .background(accent)
            .padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TfText(label, color = fg, size = 16f, weight = FontWeight.SemiBold)
        if (arrow) {
            Spacer(Modifier.width(7.dp))
            TfIcon("arrowRight", size = 17, color = fg)
        }
    }
}

/** Top-right "Oʻtkazish" (Skip). */
@Composable
fun SkipButton(onClick: () -> Unit) {
    val c = LocalTf.current
    Box(Modifier.then(pressScale(onClick, 0.92f)).padding(8.dp)) {
        TfText(tr("onb.skip"), color = c.fg3, size = 13f, weight = FontWeight.Medium)
    }
}

/** Rounded chip in the slide accent (accent @16% fill + soft accent border). */
@Composable
fun PillChip(text: String, accent: Color) {
    Row(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(accent.soft(0.14f))
            .border(0.5.dp, accent.soft(0.35f), RoundedCornerShape(999.dp))
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TfText(text, color = accent, size = 12f, weight = FontWeight.Medium)
    }
}

// ── Sub-feature tile ─────────────────────────────────────────────────────────
data class AspectTile(val icon: String, val titleKey: String, val subtitleKey: String)

@Composable
fun AspectTileView(tile: AspectTile, accent: Color, modifier: Modifier = Modifier) {
    val c = LocalTf.current
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(c.card2)
            .border(0.5.dp, accent.soft(0.28f), RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(accent.soft(0.16f)),
            contentAlignment = Alignment.Center,
        ) { TfIcon(tile.icon, size = 19, color = accent) }
        TfText(tr(tile.titleKey), color = c.fg, size = 13f, weight = FontWeight.SemiBold)
        TfText(tr(tile.subtitleKey), color = c.fg3, size = 13f)
    }
}

/** Tiles laid out in [columns]-wide rows. */
@Composable
fun AspectTileGrid(tiles: List<AspectTile>, accent: Color, columns: Int = 2) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { t -> AspectTileView(t, accent, Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// ── Balance radar (pentagon) ─────────────────────────────────────────────────
data class RadarAxis(val label: String, val value: Float, val color: Color)

@Composable
fun BalanceRadar(axes: List<RadarAxis>, fill: Color, size: Int = 220) {
    val c = LocalTf.current
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = c.fg3, fontSize = 10.sp, fontFamily = Fonts.mono, fontWeight = FontWeight.SemiBold)
    val description = tr("onb.balance_chart_a11y")
    Canvas(Modifier.size(size.dp).semantics { contentDescription = description }) {
        val n = axes.size
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val rMax = min(cx, cy) * 0.72f
        fun pt(i: Int, radius: Float): Offset {
            val a = (-PI / 2 + 2 * PI * i / n).toFloat()
            return Offset(cx + radius * cos(a), cy + radius * sin(a))
        }
        // grid rings
        for (ring in 1..3) {
            val rr = rMax * ring / 3f
            val grid = Path()
            for (i in 0 until n) {
                val o = pt(i, rr)
                if (i == 0) grid.moveTo(o.x, o.y) else grid.lineTo(o.x, o.y)
            }
            grid.close()
            drawPath(grid, color = c.sep, style = Stroke(width = 1f))
        }
        // spokes
        for (i in 0 until n) drawLine(c.sep, start = Offset(cx, cy), end = pt(i, rMax), strokeWidth = 1f)
        // value polygon
        val poly = Path()
        for (i in 0 until n) {
            val o = pt(i, rMax * axes[i].value.coerceIn(0f, 1f))
            if (i == 0) poly.moveTo(o.x, o.y) else poly.lineTo(o.x, o.y)
        }
        poly.close()
        drawPath(poly, color = fill.copy(alpha = 0.22f))
        drawPath(poly, color = fill, style = Stroke(width = 2f))
        // vertex dots + labels
        for (i in 0 until n) {
            val v = pt(i, rMax * axes[i].value.coerceIn(0f, 1f))
            drawCircle(axes[i].color, radius = 3.5f, center = v)
            val lp = pt(i, rMax + 14f)
            val layout = measurer.measure(AnnotatedString(axes[i].label), labelStyle)
            drawText(layout, topLeft = Offset(lp.x - layout.size.width / 2f, lp.y - layout.size.height / 2f))
        }
    }
}

// ── Prayer day-ring (24h) + times strip ──────────────────────────────────────
data class PrayerTime(val name: String, val time: String, val minutes: Int, val color: Color)

/**
 * A 24h ring: light daytime arc (Fajr→Maghrib), accent night arc, five prayer
 * dots and a "now" marker. Center shows NEXT · <name> and the countdown.
 */
@Composable
fun PrayerDayRing(
    prayers: List<PrayerTime>,
    fajrMin: Int,
    maghribMin: Int,
    nowMin: Int,
    nextName: String,
    countdown: String,
    accent: Color,
    size: Int = 210,
) {
    val c = LocalTf.current
    val nextLabel = tr("onb.prayer.next", nextName)
    val description = tr("onb.prayer_ring_a11y", nextName, countdown)
    fun sweep(fromMin: Int, toMin: Int): Pair<Float, Float> {
        val start = -90f + fromMin / 1440f * 360f
        val span = ((toMin - fromMin + 1440) % 1440) / 1440f * 360f
        return start to span
    }
    Box(
        Modifier.size(size.dp).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 8f
            val inset = stroke / 2f + 2f
            val topLeft = Offset(inset, inset)
            val arcSize = androidx.compose.ui.geometry.Size(this.size.width - inset * 2, this.size.height - inset * 2)
            // night ring (full), then day arc on top
            drawArc(accent.copy(alpha = 0.5f), -90f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
            val (ds, dspan) = sweep(fajrMin, maghribMin)
            drawArc(c.gold.copy(alpha = 0.85f), ds, dspan, false, topLeft, arcSize, style = Stroke(stroke))
            // prayer dots
            val r = this.size.minDimension / 2f - inset
            fun dot(min: Int, color: Color, rad: Float) {
                val a = (-PI / 2 + 2 * PI * (min / 1440f)).toFloat()
                drawCircle(color, radius = rad, center = Offset(center.x + r * cos(a), center.y + r * sin(a)))
            }
            prayers.forEach { dot(it.minutes, it.color, 4.5f) }
            // now marker
            val na = (-PI / 2 + 2 * PI * (nowMin / 1440f)).toFloat()
            val nowC = Offset(center.x + r * cos(na), center.y + r * sin(na))
            drawCircle(c.fg, radius = 5.5f, center = nowC)
            drawCircle(c.bg1, radius = 2.5f, center = nowC)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TfText(nextLabel, color = c.fg3, size = 11f, family = Fonts.mono, letterSpacing = 0.8f)
            TfText(countdown, color = c.fg, size = 28f, weight = FontWeight.Bold)
        }
    }
}

@Composable
fun PrayerTimesStrip(prayers: List<PrayerTime>, nextIndex: Int) {
    val c = LocalTf.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        prayers.forEachIndexed { i, p ->
            val next = i == nextIndex
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (next) c.gold.soft(0.16f) else Color.Transparent)
                    .border(0.5.dp, if (next) c.gold.soft(0.4f) else Color.Transparent, RoundedCornerShape(10.dp))
                    .padding(vertical = 8.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                TfText(p.name, color = if (next) c.gold else c.fg2, size = 11f, weight = FontWeight.Medium, maxLines = 1)
                TfText(p.time, color = if (next) c.gold else c.fg3, size = 11f, family = Fonts.mono, weight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}
