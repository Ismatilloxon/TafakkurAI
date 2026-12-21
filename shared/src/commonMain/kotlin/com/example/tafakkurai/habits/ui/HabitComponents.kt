package com.example.tafakkurai.habits.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.composed
import com.example.tafakkurai.i18n.tr
import androidx.compose.ui.zIndex
import com.example.tafakkurai.habits.*
import com.example.tafakkurai.ui.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import com.example.tafakkurai.ui.TfShapes
import com.example.tafakkurai.ui.TfMotion
import com.example.tafakkurai.ui.TfHaptic
import com.example.tafakkurai.ui.rememberHaptics
import com.example.tafakkurai.ui.components.TfButtonSize
import com.example.tafakkurai.ui.components.TfPlainButton
import kotlinx.coroutines.delay
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.ui.semantics.semantics
import com.example.tafakkurai.ui.tfPressable

/**
 * The Habits component kit — the "Fajr" design language expressed in Compose.
 *
 * Every primitive here maps 1:1 to one in the prototype's `habits-kit.jsx`, and each takes
 * a palette *token* colour resolved by the caller from [LocalTf], never a hex value: the
 * same habit has to read as "gold" across all seven themes.
 *
 * Nothing here knows about the store. These take data and callbacks so the screens stay
 * the only place that talks to [com.example.tafakkurai.habits.HabitStore].
 */

/**
 * Honours the system "reduce motion" setting.
 *
 * Defaulted rather than detected because Compose Multiplatform has no common API for it;
 * the platform layer provides the real value (`UIAccessibility.isReduceMotionEnabled` on
 * iOS, `Settings.Global.ANIMATOR_DURATION_SCALE` on Android). Defaulting to false means
 * animations are on until somebody wires the flag, which is the right failure direction —
 * a missing provider must not silently strip the module's motion.
 */
val LocalReduceMotion = compositionLocalOf { false }

/** The prototype's `cubic-bezier(.16,1,.3,1)` — a long, soft settle. */
private val EaseOutExpo = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/** The overshoot on a completion morph. */
private val EaseBack = CubicBezierEasing(0.34f, 1.56f, 0.5f, 1f)

/** Heatmap "nothing here" cell. Neutral so it reads the same on light and dark themes. */
@Composable
fun heatTrack(): Color = Color(130 / 255f, 140 / 255f, 165 / 255f, 0.16f)

// ─────────────────────────────────────────────────────────────────────────────
// Ring
// ─────────────────────────────────────────────────────────────────────────────

/**
 * The progress ring behind every hero on this module.
 *
 * The arc is drawn with a sweep gradient rather than a flat colour because a flat ring at
 * this size reads as a loading spinner; the two-stop gradient is what makes it read as a
 * measurement. [glow] adds the soft outer bloom the prototype gets from `drop-shadow`.
 */
@Composable
fun HabitRing(
    value: Float,
    color: Color,
    modifier: Modifier = Modifier,
    gradientTo: Color? = null,
    size: Int = 132,
    stroke: Int = 11,
    glow: Boolean = true,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val c = LocalTf.current
    val reduce = LocalReduceMotion.current
    val target = value.coerceIn(0f, 1f)
    val swept by animateFloatAsState(
        targetValue = target,
        animationSpec = if (reduce) tween(0) else tween(1050, easing = EaseOutExpo),
        label = "ring",
    )
    val track = heatTrack()
    val end = gradientTo ?: c.purple

    Box(modifier.size(size.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size.dp)) {
            val sw = stroke.dp.toPx()
            val inset = sw / 2f
            val arc = Size(this.size.width - sw, this.size.height - sw)
            val topLeft = Offset(inset, inset)
            drawArc(track, -90f, 360f, false, topLeft, arc, style = Stroke(sw))
            if (glow && swept > 0.01f) {
                // Two wider, fainter passes stand in for a Gaussian drop-shadow, which
                // Compose has no cross-platform primitive for.
                drawArc(
                    color.copy(alpha = 0.18f), -90f, 360f * swept, false,
                    topLeft, arc, style = Stroke(sw * 2.1f, cap = StrokeCap.Round),
                )
                drawArc(
                    color.copy(alpha = 0.22f), -90f, 360f * swept, false,
                    topLeft, arc, style = Stroke(sw * 1.5f, cap = StrokeCap.Round),
                )
            }
            drawArc(
                color,
                -90f, 360f * swept, false, topLeft, arc, style = Stroke(sw, cap = StrokeCap.Round),
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            content = content,
        )
    }
}

/** A number that counts up on first appearance. Ease-out-cubic over 700ms. */
@Composable
fun CountUp(
    to: Float,
    color: Color,
    size: Float = 34f,
    weight: FontWeight = FontWeight.Bold,
    family: androidx.compose.ui.text.font.FontFamily = Fonts.display,
    format: (Float) -> String = { it.roundToInt().toString() },
) {
    val reduce = LocalReduceMotion.current
    val animated = remember { Animatable(if (reduce) to else 0f) }
    LaunchedEffect(to, reduce) {
        if (reduce) animated.snapTo(to) else animated.animateTo(to, tween(700, easing = EaseOutExpo))
    }
    TfText(format(animated.value), color = color, size = size, weight = weight, family = family)
}

// ─────────────────────────────────────────────────────────────────────────────
// Small badges
// ─────────────────────────────────────────────────────────────────────────────

/** Flame + count. [live] adds the slow breathing pulse used on the detail hero. */
@Composable
fun StreakBadge(count: Int, color: Color, size: Float = 11f, live: Boolean = false) {
    val reduce = LocalReduceMotion.current
    val scale = if (live && !reduce) {
        val t = rememberInfiniteTransition(label = "flame")
        t.animateFloat(1f, 1.12f, infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Reverse), label = "flameScale").value
    } else {
        1f
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TfIcon("flame", size = (size + 2).toInt(), color = color, modifier = Modifier.scale(scale))
        TfText("$count", color = color, size = size, weight = FontWeight.Bold, family = Fonts.mono)
    }
}

/** 1–3 filled dots. Reads at a glance where a word would not fit. */
@Composable
fun DifficultyDots(level: HabitDifficulty, color: Color) {
    val off = Color(130 / 255f, 140 / 255f, 165 / 255f, 0.28f)
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { i ->
            Box(Modifier.size(5.dp).clip(CircleShape).background(if (i < level.dots) color else off))
        }
    }
}

@Composable
fun CategoryChip(category: HabitCategory, active: Boolean, small: Boolean = false, onClick: () -> Unit) {
    val c = LocalTf.current
    val tint = c.named(category.color)
    Row(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) tint.soft(0.18f) else c.card)
            .border(1.dp, if (active) tint else c.sep, RoundedCornerShape(999.dp))
            .then(pressScale(onClick, 0.95f))
            .padding(horizontal = if (small) 10.dp else 12.dp, vertical = if (small) 6.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TfIcon(category.icon, size = if (small) 13 else 15, color = if (active) tint else c.fg2)
        TfText(
            tr(category.labelKey),
            color = if (active) c.fg else c.fg2,
            size = if (small) 12f else 13f,
            weight = if (active) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

/** Rounded pill filter, the one the home screen's slot row uses. */
@Composable
fun FilterPill(label: String, active: Boolean, accent: Color, onClick: () -> Unit) {
    val c = LocalTf.current
    // A filter chip: the chosen one is filled in the accent, the rest sit in the recessed fill.
    // No outline — an outline plus a fill draws the same edge twice — and it announces itself as
    // a tab so assistive technology says which filter is chosen.
    Box(
        Modifier
            .clip(TfShapes.full)
            .background(if (active) accent else c.fill)
            .tfPressable(
                onClick = onClick,
                role = Role.Tab,
                contentDescription = label,
            )
            .padding(horizontal = TfSpace.md, vertical = TfSpace.sm),
    ) {
        TfText(
            label,
            if (active) T.footnoteEmphasized else T.footnote,
            if (active) onAccent(accent) else c.labelSecondary,
            maxLines = 1,
        )
    }
}

/**
 * Readable foreground for a filled accent surface.
 *
 * The prototype hardcodes `#0B0F12`, which vanishes on the two light themes where the
 * accent itself is dark. Deriving it from perceived luminance keeps every filled button
 * legible in all seven palettes.
 */
fun onAccent(background: Color): Color {
    val l = 0.299f * background.red + 0.587f * background.green + 0.114f * background.blue
    return if (l > 0.6f) Color(0xFF0B0F12) else Color.White
}

// ─────────────────────────────────────────────────────────────────────────────
// Completion control
// ─────────────────────────────────────────────────────────────────────────────

/**
 * The morphing completion control: ring → filled disc with a check, plus an expanding
 * ripple on the tap that completed it.
 *
 * [partial] renders the current count inside the ring for a count/duration goal, which is
 * what makes "5 of 8 glasses" a single control instead of a separate editor.
 */
@Composable
fun CompletionButton(
    done: Boolean,
    color: Color,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    size: Int = 30,
    partial: Int? = null,
) {
    val c = LocalTf.current
    val reduce = LocalReduceMotion.current
    var ripple by remember { mutableStateOf(0) }

    val fill by animateFloatAsState(
        if (done) 1f else 0f,
        if (reduce) tween(0) else spring(dampingRatio = 0.55f, stiffness = 700f),
        label = "fill",
    )
    val check by animateFloatAsState(
        if (done) 1f else 0f,
        if (reduce) tween(0) else tween(300, delayMillis = 60, easing = EaseBack),
        label = "check",
    )

    Box(
        modifier
            .size(size.dp)
            .then(pressScale({ if (!done) ripple++; onToggle() }, 0.88f)),
        contentAlignment = Alignment.Center,
    ) {
        if (ripple > 0 && !reduce) key(ripple) { RippleRing(color, size) }
        Box(
            Modifier
                .size(size.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = fill))
                .border(
                    if (fill > 0.9f) 0.dp else 2.dp,
                    if (partial != null && partial > 0) color else c.fg3,
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            when {
                check > 0.02f -> Box(Modifier.scale(check)) {
                    TfIcon("check", size = (size * 0.56f).toInt(), color = onAccent(color))
                }
                partial != null && partial > 0 -> TfText(
                    "$partial", color = color, size = size * 0.34f,
                    weight = FontWeight.Bold, family = Fonts.mono,
                )
            }
        }
    }
}

@Composable
private fun RippleRing(color: Color, size: Int) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(600)) }
    Box(
        Modifier
            .size(size.dp)
            .scale(0.4f + progress.value * 2f)
            .alpha((1f - progress.value) * 0.55f)
            .border(2.dp, color, CircleShape),
    )
}

/**
 * Confetti burst. Re-fires whenever [token] changes, which is how the caller says
 * "a habit was just completed" without owning any animation state.
 */
@Composable
fun Burst(token: Int, color: Color, count: Int = 15) {
    val c = LocalTf.current
    val reduce = LocalReduceMotion.current
    if (reduce || token == 0) return

    val palette = listOf(color, c.gold, c.green, c.purple, c.rose)
    val particles = remember(token) {
        List(count) { i ->
            val angle = (2 * PI * i / count) + (Random.nextDouble() - 0.5)
            val distance = 26f + Random.nextFloat() * 40f
            BurstParticle(
                dx = (cos(angle) * distance).toFloat(),
                dy = (sin(angle) * distance).toFloat() - 8f,
                color = palette[i % palette.size],
                size = 11f + Random.nextFloat() * 5f,
                round = Random.nextBoolean(),
            )
        }
    }
    val progress = remember(token) { Animatable(0f) }
    LaunchedEffect(token) { progress.animateTo(1f, tween(740, easing = CubicBezierEasing(0.2f, 0.7f, 0.3f, 1f))) }
    if (progress.value >= 1f) return

    Box(Modifier.fillMaxSize().zIndex(5f), contentAlignment = Alignment.Center) {
        val t = progress.value
        particles.forEach { p ->
            Box(
                Modifier
                    .offset { IntOffset((p.dx * t).dp.roundToPx(), (p.dy * t).dp.roundToPx()) }
                    .size(p.size.dp)
                    .alpha(1f - t)
                    .clip(if (p.round) CircleShape else RoundedCornerShape(14.dp))
                    .background(p.color),
            )
        }
    }
}

private data class BurstParticle(
    val dx: Float, val dy: Float, val color: Color, val size: Float, val round: Boolean,
)

// ─────────────────────────────────────────────────────────────────────────────
// Charts
// ─────────────────────────────────────────────────────────────────────────────

/**
 * GitHub-style contribution grid. [levels] runs oldest → newest, seven rows per column.
 *
 * A level of -1 means "in the future": drawn as an outline, never as a miss. Without that
 * distinction the second half of the current week reads as five failures.
 */
@Composable
fun Heatmap(
    levels: List<Int>,
    color: Color,
    modifier: Modifier = Modifier,
    cell: Int = 12,
    gap: Int = 3,
    onCell: ((index: Int, level: Int) -> Unit)? = null,
) {
    val c = LocalTf.current
    val track = heatTrack()
    val alphas = listOf(0.10f, 0.34f, 0.55f, 0.78f, 1f)
    val weeks = (levels.size + 6) / 7

    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(gap.dp),
    ) {
        repeat(weeks) { w ->
            Column(verticalArrangement = Arrangement.spacedBy(gap.dp)) {
                repeat(7) { d ->
                    val index = w * 7 + d
                    if (index >= levels.size) {
                        Spacer(Modifier.size(cell.dp))
                        return@repeat
                    }
                    val level = levels[index]
                    val base = Modifier
                        .size(cell.dp)
                        .clip(RoundedCornerShape(max(3, (cell * 0.24f).toInt()).dp))
                    Box(
                        when {
                            level < 0 -> base.border(
                                1.dp, c.line, RoundedCornerShape(max(3, (cell * 0.24f).toInt()).dp),
                            )
                            level == 0 -> base.background(track)
                            else -> base.background(color.copy(alpha = alphas[level.coerceIn(0, 4)]))
                        }.then(
                            if (onCell != null && level >= 0) pressScale({ onCell(index, level) }, 0.85f)
                            else Modifier
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun HeatLegend(color: Color, modifier: Modifier = Modifier) {
    val c = LocalTf.current
    val track = heatTrack()
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TfText(tr("habits.heatmap.less"), color = c.fg3, size = 11f, family = Fonts.mono)
        listOf(0.10f, 0.34f, 0.55f, 0.78f, 1f).forEachIndexed { i, a ->
            Box(
                Modifier.size(11.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (i == 0) track else color.copy(alpha = a))
            )
        }
        TfText(tr("habits.heatmap.more"), color = c.fg3, size = 11f, family = Fonts.mono)
    }
}

/** Weekly / monthly bars. [values] are 0..1. */
@Composable
fun HabitBars(
    values: List<Float>,
    color: Color,
    modifier: Modifier = Modifier,
    labels: List<String>? = null,
    height: Int = 70,
    highlightLast: Boolean = false,
) {
    val c = LocalTf.current
    val reduce = LocalReduceMotion.current
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().height(height.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            values.forEachIndexed { i, v ->
                val on = highlightLast && i == values.lastIndex
                val grown by animateFloatAsState(
                    v.coerceIn(0f, 1f),
                    if (reduce) tween(0) else tween(600, easing = EaseOutExpo),
                    label = "bar$i",
                )
                Box(
                    Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(max(0.05f, grown))
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (on) color else color.copy(alpha = 0.4f))
                    )
                }
            }
        }
        if (labels != null) {
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                labels.forEachIndexed { i, l ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        TfText(
                            l,
                            color = if (highlightLast && i == labels.lastIndex) color else c.fg3,
                            size = 11f, family = Fonts.mono,
                        )
                    }
                }
            }
        }
    }
}

/** Smooth trend line with an area fill. [values] are 0..1. */
@Composable
fun TrendLine(
    values: List<Float>,
    color: Color,
    modifier: Modifier = Modifier,
    labels: List<String>? = null,
    height: Int = 90,
) {
    val c = LocalTf.current
    if (values.size < 2) return
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(height.dp)) {
            val pad = 6.dp.toPx()
            val n = values.size
            val innerW = size.width - pad * 2
            val innerH = size.height - 14.dp.toPx()
            fun x(i: Int) = pad + i * (innerW / (n - 1))
            fun y(v: Float) = innerH - v.coerceIn(0f, 1f) * (innerH - 8.dp.toPx()) + 4.dp.toPx()

            val line = Path().apply {
                moveTo(x(0), y(values[0]))
                for (i in 1 until n) {
                    val x0 = x(i - 1); val y0 = y(values[i - 1])
                    val x1 = x(i); val y1 = y(values[i])
                    val cx = (x0 + x1) / 2f
                    cubicTo(cx, y0, cx, y1, x1, y1)
                }
            }
            val area = Path().apply {
                addPath(line)
                lineTo(x(n - 1), size.height)
                lineTo(x(0), size.height)
                close()
            }
            drawPath(area, color.copy(alpha = 0.32f))
            drawPath(line, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
            for (i in 0 until n) {
                val last = i == n - 1
                if (last) drawCircle(c.card, 6.dp.toPx(), Offset(x(i), y(values[i])))
                drawCircle(color, if (last) 4.dp.toPx() else 2.5.dp.toPx(), Offset(x(i), y(values[i])))
            }
        }
        if (labels != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                labels.forEach { TfText(it, color = c.fg3, size = 11f, family = Fonts.mono) }
            }
        }
    }
}

/** Balance radar with the axis labels laid out around it. */
@Composable
fun HabitRadar(dims: List<LabelledRate>, color: Color, modifier: Modifier = Modifier, size: Int = 190) {
    val c = LocalTf.current
    if (dims.isEmpty()) return
    Box(modifier.size(size.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size.dp)) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val radius = min(cx, cy) - 26.dp.toPx()
            val n = dims.size
            fun point(i: Int, r: Float): Offset {
                val angle = (-PI / 2 + i * (2 * PI / n)).toFloat()
                return Offset(cx + r * cos(angle), cy + r * sin(angle))
            }
            val grid = Color(150 / 255f, 160 / 255f, 190 / 255f, 0.12f)
            listOf(0.25f, 0.5f, 0.75f, 1f).forEach { g ->
                val ring = Path()
                for (i in 0 until n) {
                    val p = point(i, radius * g)
                    if (i == 0) ring.moveTo(p.x, p.y) else ring.lineTo(p.x, p.y)
                }
                ring.close()
                drawPath(ring, grid, style = Stroke(1.dp.toPx()))
            }
            for (i in 0 until n) drawLine(grid, Offset(cx, cy), point(i, radius), 1.dp.toPx())

            val shape = Path()
            for (i in 0 until n) {
                val p = point(i, radius * dims[i].value.coerceIn(0f, 1f))
                if (i == 0) shape.moveTo(p.x, p.y) else shape.lineTo(p.x, p.y)
            }
            shape.close()
            drawPath(
                shape,
                color.copy(alpha = 0.18f),
            )
            drawPath(shape, color, style = Stroke(1.8.dp.toPx()))
            for (i in 0 until n) {
                val p = point(i, radius * dims[i].value.coerceIn(0f, 1f))
                drawCircle(c.card, 5.dp.toPx(), p)
                drawCircle(color, 3.5.dp.toPx(), p)
            }
        }
        // Labels are laid out as real text nodes rather than drawn into the canvas, so they
        // inherit the theme's font and scale with the system text size.
        dims.forEachIndexed { i, d ->
            val angle = (-PI / 2 + i * (2 * PI / dims.size)).toFloat()
            val r = size / 2f - 10f
            val dx = (r * cos(angle)).dp
            val dy = (r * sin(angle)).dp
            Box(Modifier.offset(x = dx, y = dy)) {
                TfText(tr(d.label), color = c.fg2, size = 11f, weight = FontWeight.SemiBold, family = Fonts.mono)
            }
        }
    }
}

/** The small labelled metric card used across Detail and Statistics. */
@Composable
fun HabitStatTile(
    icon: String,
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
    unit: String? = null,
    big: Boolean = false,
) {
    val c = LocalTf.current
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(c.card)
            
            .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TfIcon(icon, size = 15, color = color)
            TfText(label, color = c.fg3, size = 13f)
        }
        Row(
            Modifier.padding(top = 8.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TfText(value, color = c.fg, size = if (big) 27f else 23f, weight = FontWeight.Bold)
            if (unit != null) TfText(unit, color = c.fg3, size = 12f, family = Fonts.mono)
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Overlays
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Bottom sheet.
 *
 * Kept mounted and translated off-screen rather than added/removed, so the slide-out
 * actually plays — a sheet that is removed from composition on close vanishes instantly
 * and every dismissal feels like a crash.
 */
@Composable
fun HabitSheet(
    open: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalTf.current
    val reduce = LocalReduceMotion.current
    val offset by animateFloatAsState(
        if (open) 0f else 1f,
        if (reduce) tween(0) else tween(380, easing = EaseOutExpo),
        label = "sheet",
    )
    val scrim by animateFloatAsState(if (open) 1f else 0f, tween(300), label = "scrim")
    if (offset >= 0.999f) return

    Box(modifier.fillMaxSize().zIndex(70f)) {
        Box(
            Modifier.fillMaxSize()
                .background(Color(6 / 255f, 8 / 255f, 13 / 255f, 0.6f * scrim))
                .then(pressScale(onClose, 1f))
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .offset { IntOffset(0, (offset * 900).dp.roundToPx()) }
                .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .background(c.bg1)
                .border(
                    0.5.dp, c.line,
                    RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
                ),
        ) {
            Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(width = 38.dp, height = 5.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(150 / 255f, 160 / 255f, 185 / 255f, 0.35f))
                )
            }
            Column(
                Modifier.verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
                content = content,
            )
        }
    }
}

@Composable
fun SheetHeader(icon: String, color: Color, title: String, sub: String? = null) {
    val c = LocalTf.current
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(18.dp)).background(color.soft(0.16f)),
            contentAlignment = Alignment.Center,
        ) { TfIcon(icon, size = 20, color = color) }
        Column(Modifier.weight(1f)) {
            TfText(title, color = c.fg, size = 20f, weight = FontWeight.Bold)
            if (sub != null) TfText(sub, color = c.fg3, size = 12f, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

data class ContextAction(
    val label: String,
    val icon: String,
    val danger: Boolean = false,
    val onPress: () -> Unit,
)

/** iOS-style long-press menu: blurred-feeling scrim, centred card, scale-in. */
@Composable
fun HabitContextMenu(
    open: Boolean,
    onClose: () -> Unit,
    items: List<ContextAction>,
    header: @Composable (() -> Unit)? = null,
) {
    val c = LocalTf.current
    val reduce = LocalReduceMotion.current
    val progress by animateFloatAsState(
        if (open) 1f else 0f,
        if (reduce) tween(0) else tween(280, easing = EaseBack),
        label = "menu",
    )
    if (progress < 0.01f) return

    Box(Modifier.fillMaxSize().zIndex(80f), contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxSize()
                .background(Color(6 / 255f, 8 / 255f, 13 / 255f, 0.55f * progress))
                .then(pressScale(onClose, 1f))
        )
        Column(
            Modifier.width(260.dp).scale(0.9f + 0.1f * progress).alpha(progress),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (header != null) {
                Box(Modifier.padding(bottom = 8.dp)) { header() }
            }
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(c.card2)
                    
            ) {
                items.forEachIndexed { i, item ->
                    Row(
                        Modifier.fillMaxWidth()
                            .then(if (i > 0) Modifier.drawTopHairline(c.sep) else Modifier)
                            .then(pressScale({ onClose(); item.onPress() }, 0.98f))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TfText(
                            item.label,
                            color = if (item.danger) c.danger else c.fg,
                            size = 15f, weight = FontWeight.Medium,
                        )
                        TfIcon(item.icon, size = 18, color = if (item.danger) c.danger else c.fg2)
                    }
                }
            }
        }
    }
}

/** What the undo snackbar says, and what undoing it does. */
data class SnackData(
    val token: Int,
    val text: String,
    val icon: String,
    val color: Color,
    val undo: (() -> Unit)? = null,
)

/**
 * Undo snackbar with a draining progress line.
 *
 * The bar drains for exactly as long as the auto-dismiss, so the remaining time is legible
 * rather than a guess — the difference between "I still have a moment" and tapping into a
 * snackbar that has already gone.
 */
@Composable
fun HabitSnackbar(data: SnackData?, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalTf.current
    val reduce = LocalReduceMotion.current
    val haptics = rememberHaptics()
    val visible = data != null

    // Auto-dismiss after a few seconds. The old bar drew a draining progress rule to count the
    // time down; a reader watching a bar drain is watching the interface instead of their habits,
    // and the platform's own transient messages simply leave.
    LaunchedEffect(data?.token) {
        if (data == null) return@LaunchedEffect
        haptics.play(if (data.undo != null) TfHaptic.Success else TfHaptic.Selection)
        delay(3600)
        onDismiss()
    }

    AnimatedVisibility(
        visible = visible,
        enter = if (reduce) fadeIn(tween(TfMotion.quick)) else {
            fadeIn(tween(TfMotion.standard, easing = TfMotion.easeOut)) +
                slideInVertically(TfMotion.spring()) { it / 2 }
        },
        exit = fadeOut(tween(TfMotion.quick, easing = TfMotion.easeIn)),
        modifier = modifier,
    ) {
        val shown = data ?: return@AnimatedVisibility
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = TfLayout.screenMargin)
                .clip(TfShapes.full)
                .background(c.surfaceElevated)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                .padding(start = TfSpace.lg, end = TfSpace.sm, top = TfSpace.sm, bottom = TfSpace.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TfSpace.sm),
        ) {
            TfIcon(shown.icon, size = 16, color = c.accent)
            TfText(shown.text, T.footnoteEmphasized, c.label, Modifier.weight(1f), maxLines = 2)
            if (shown.undo != null) {
                TfPlainButton(
                    label = tr("habits.action.undo"),
                    onClick = { shown.undo.invoke(); onDismiss() },
                    emphasized = true,
                    size = TfButtonSize.Small,
                )
            }
        }
    }
}

/**
 * A row that reveals actions on a horizontal drag and opens a menu on long press.
 *
 * The drag threshold is checked against the vertical delta too: without that, a swipe row
 * inside a scrolling list steals every scroll that starts on a card.
 */
@Composable
fun SwipeRow(
    actions: List<SwipeAction>,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    radius: Int = 18,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val revealPx = with(density) { (actions.size * 76).dp.toPx() }
    var offsetPx by remember { mutableStateOf(0f) }
    var opened by remember { mutableStateOf(false) }
    val settled by animateFloatAsState(offsetPx, tween(240, easing = EaseOutExpo), label = "swipe")

    Box(modifier.clip(RoundedCornerShape(radius.dp))) {
        if (actions.isNotEmpty()) {
            Row(Modifier.matchParentSize(), horizontalArrangement = Arrangement.End) {
                actions.forEach { a ->
                    Column(
                        Modifier.width(76.dp).fillMaxHeight()
                            .background(a.background)
                            .then(pressScale({ offsetPx = 0f; opened = false; a.onPress() }, 0.96f)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        TfIcon(a.icon, size = 19, color = Color.White)
                        TfText(a.label, color = Color.White, size = 11f, weight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
        Box(
            Modifier
                .offset { IntOffset(settled.roundToInt(), 0) }
                .pointerInput(actions.size) {
                    detectTapGestures(onLongPress = { onLongPress() })
                }
                .pointerInput(actions.size) {
                    detectDragGestures(
                        onDragEnd = {
                            opened = offsetPx < -revealPx * 0.5f
                            offsetPx = if (opened) -revealPx else 0f
                        },
                        onDragCancel = { offsetPx = if (opened) -revealPx else 0f },
                    ) { change, drag ->
                        if (abs(drag.x) <= abs(drag.y)) return@detectDragGestures
                        change.consume()
                        offsetPx = (offsetPx + drag.x).coerceIn(-revealPx - 20f, 20f)
                    }
                },
        ) { content() }
    }
}

data class SwipeAction(
    val label: String,
    val icon: String,
    val background: Color,
    val onPress: () -> Unit,
)

/**
 * The shared switch, wired to this module's toggle callback.
 *
 * [color] is accepted for source compatibility and ignored: a switch is an interface control,
 * and tinting it per habit meant the same control appeared in six colours down one screen. The
 * palette's accent is the on state everywhere.
 */
@Composable
fun TfSwitch(checked: Boolean, color: Color, onChange: (Boolean) -> Unit) {
    Box(
        Modifier.toggleable(
            value = checked,
            role = Role.Switch,
            onValueChange = onChange,
        ),
    ) {
        com.example.tafakkurai.ui.components.TfSwitch(checked = checked)
    }
}

/**
 * The module's committing action, now the shared primary button.
 *
 * [color] is accepted for source compatibility and ignored, for the same reason the switch
 * ignores it: a per-habit tint on the one button that commits the form made the primary action
 * a different colour on every sheet.
 */
@Composable
fun HabitButton(
    label: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: String? = null,
) {
    com.example.tafakkurai.ui.components.TfActionButton(
        label = label,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
    )
}

/** Achievement badge tile. [shine] sweeps across an unlocked badge. */
@Composable
fun AchievementCard(view: HabitAchievementView, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalTf.current
    val tint = c.named(view.achievement.color)
    val locked = !view.unlocked
    Column(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(
                if (locked) c.card
                else tint.soft(0.2f)
            )
            .border(0.5.dp, if (locked) c.sep else tint.soft(0.5f), RoundedCornerShape(22.dp))
            .then(pressScale(onClick, 0.97f))
            .padding(16.dp)
            .heightIn(min = 150.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(22.dp))
                .background(if (locked) c.fill else tint),
            contentAlignment = Alignment.Center,
        ) {
            TfIcon(if (locked) "lock" else view.achievement.icon, size = 26, color = if (locked) c.fg3 else Color.White)
        }
        Column(Modifier.padding(top = 12.dp)) {
            TfText(
                tr(view.achievement.nameKey),
                color = if (locked) c.fg2 else c.fg,
                size = 17f, weight = FontWeight.Bold,
            )
            TfText(
                tr(view.achievement.subKey), color = c.fg3, size = 11f, lineHeight = 1.4f,
                modifier = Modifier.padding(top = 2.dp),
            )
            if (locked) {
                Row(
                    Modifier.padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ProgressBar(view.progress, c.fg3, height = 4, modifier = Modifier.weight(1f))
                    TfText("${(view.progress * 100).roundToInt()}%", color = c.fg3, size = 11f, family = Fonts.mono)
                }
            } else {
                Row(
                    Modifier.padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TfIcon("check", size = 11, color = tint)
                    TfText(tr("habits.achievement.unlocked"), color = tint, size = 11f, family = Fonts.mono)
                }
            }
        }
    }
}

/**
 * A section heading inside the habits screens, with an optional trailing action.
 *
 * The shared grouped-section header: sentence case at footnote size. It previously uppercased
 * its own title in a monospace face with wide tracking, so the same heading looked different
 * here than on every other screen.
 */
@Composable
fun HabitSection(
    title: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    val c = LocalTf.current
    Row(
        modifier.fillMaxWidth().padding(top = TfSpace.xxl, bottom = TfLayout.headerGap, start = TfSpace.xs, end = TfSpace.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        TfText(title, T.sectionHeader, c.labelSecondary, modifier = Modifier.weight(1f))
        if (action != null) {
            TfText(
                text = action,
                style = T.footnoteEmphasized,
                color = c.accent,
                modifier = Modifier.tfPressable(onAction, contentDescription = action),
            )
        }
    }
}

/**
 * The module's content surface, without the screens/ package's insets.
 *
 * Flat fill at the shared group radius. It used to draw a vertical gradient and a hairline
 * outline of its own, which is what made the habits screens read as a different product from
 * the rest of the app.
 */
@Composable
fun HabitCardSurface(
    modifier: Modifier = Modifier,
    pad: Int = 16,
    radius: Int = TfRadius.group.value.toInt(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalTf.current
    Column(
        modifier
            .clip(RoundedCornerShape(radius.dp))
            .background(c.surface)
            .padding(pad.dp),
        content = content,
    )
}

/**
 * Vertical drag reported in dp, for the reorder handle.
 *
 * Its own modifier rather than a raw `pointerInput` at the call site because the handle
 * needs the delta in dp — the caller divides by a fixed row height to get "how many rows
 * has this moved", and doing that in pixels would behave differently on every screen
 * density.
 */
fun Modifier.verticalDrag(
    onStart: () -> Unit,
    onDelta: (dyDp: Float) -> Unit,
    onEnd: () -> Unit,
): Modifier = composed {
    val density = LocalDensity.current
    pointerInput(Unit) {
        detectDragGestures(
            onDragStart = { onStart() },
            onDragEnd = onEnd,
            onDragCancel = onEnd,
        ) { change, drag ->
            change.consume()
            onDelta(with(density) { drag.y.toDp().value })
        }
    }
}
