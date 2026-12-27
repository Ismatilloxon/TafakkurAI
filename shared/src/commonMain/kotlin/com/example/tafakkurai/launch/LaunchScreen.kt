package com.example.tafakkurai.launch

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.onboarding.onAccent
import com.example.tafakkurai.ui.LocalSerifHead
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfMotion
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.components.rememberReducedMotion
import com.example.tafakkurai.ui.soft
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// ─────────────────────────────────────────────────────────────────────────────
//  Launch screen.
//
//  A wheel of the five activities spins and settles on today's one, then a line
//  encouraging it rises underneath. The app composes behind this overlay while
//  it plays, so it covers start-up work instead of adding to it, and a tap
//  anywhere skips straight in. Under Reduce Motion nothing travels: the wheel
//  is already at rest and everything fades in.
// ─────────────────────────────────────────────────────────────────────────────

/** How long the screen stays before it lets the app through on its own. */
private const val HOLD_MS = 3_600

/** The wheel's spin, from first frame to rest. */
private const val SPIN_MS = 1_250

/** Fast start, long settle — a wheel coming to rest on today's activity. */
private val WheelEasing = CubicBezierEasing(0.12f, 0.62f, 0.18f, 1f)

private val WheelSize = 248.dp
private val OrbitRadius = 98.dp
private val InnerRingRadius = 56.dp
private val CoreSize = 76.dp
private val SpokeSize = 44.dp
private val RiseDistance = 14.dp

/**
 * Covers the app while [visible], then lifts away. Mount it last so it draws above every
 * other stage; [onFinished] fires once the line has been shown or the reader tapped through.
 */
@Composable
fun LaunchOverlay(visible: Boolean, motivation: LaunchMotivation, onFinished: () -> Unit) {
    val reduced = rememberReducedMotion()
    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = if (reduced) {
            fadeOut(TfMotion.fade(TfMotion.standard))
        } else {
            fadeOut(TfMotion.exit(TfMotion.emphasized)) +
                scaleOut(TfMotion.exit(TfMotion.emphasized), targetScale = 1.06f)
        },
    ) {
        LaunchScreen(motivation = motivation, onFinished = onFinished)
    }
}

@Composable
fun LaunchScreen(
    motivation: LaunchMotivation,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalTf.current
    val reduced = rememberReducedMotion()
    val finish by rememberUpdatedState(onFinished)

    val activities = LaunchActivity.entries
    val step = 360f / activities.size
    val chosenIndex = activities.indexOf(motivation.activity)
    // Spoke i sits at -90° + i·step + spin; rest puts the chosen spoke at the top.
    val restAngle = -chosenIndex * step
    val accent = c.named(motivation.activity.colorName)

    val draw = remember { Animatable(if (reduced) 1f else 0f) }
    val spin = remember { Animatable(if (reduced) restAngle else restAngle - 360f) }
    val settle = remember { Animatable(0f) }
    val brand = remember { Animatable(0f) }
    val copy = remember { Animatable(0f) }
    val countdown = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        coroutineScope {
            launch { countdown.animateTo(1f, tween(HOLD_MS, easing = LinearEasing)) }
            if (reduced) {
                launch { brand.animateTo(1f, TfMotion.fade(TfMotion.standard)) }
                settle.snapTo(1f)
                copy.animateTo(1f, TfMotion.fade(TfMotion.standard))
            } else {
                launch { draw.animateTo(1f, tween(700, easing = TfMotion.easeOut)) }
                launch { brand.animateTo(1f, tween(500, delayMillis = 350, easing = TfMotion.easeOut)) }
                spin.animateTo(restAngle, tween(SPIN_MS, delayMillis = 120, easing = WheelEasing))
                launch {
                    settle.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow))
                }
                copy.animateTo(1f, tween(450, delayMillis = 80, easing = TfMotion.easeOut))
            }
        }
        finish()
    }

    Box(
        modifier
            .fillMaxSize()
            // The app shell and onboarding sit on the grouped background; matching it makes the hand-off seamless.
            .background(c.groupedBackground)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = tr("launch.continue_a11y"),
                role = Role.Button,
                onClick = { finish() },
            ),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = TfSpace.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            ActivityWheel(
                chosenIndex = chosenIndex,
                accent = accent,
                draw = { draw.value },
                spin = { spin.value },
                settle = { settle.value },
            )
            Spacer(Modifier.height(TfSpace.xxxl))
            TfText(
                text = tr("launch.overline"),
                style = T.footnoteEmphasized,
                color = c.labelSecondary,
                modifier = Modifier.rise({ brand.value }, reduced),
            )
            Spacer(Modifier.height(TfSpace.xs))
            TfText(
                text = tr("launch.brand"),
                style = T.title1,
                color = c.label,
                modifier = Modifier.rise({ brand.value }, reduced),
            )
            Spacer(Modifier.height(TfSpace.xxl))
            ActivityChip(motivation.activity, accent, Modifier.rise({ copy.value }, reduced))
            Spacer(Modifier.height(TfSpace.md))
            TfText(
                text = tr(motivation.messageKey),
                style = if (LocalSerifHead.current) T.readingTitle else T.title2,
                color = c.label,
                align = TextAlign.Center,
                modifier = Modifier
                    .widthIn(max = 340.dp)
                    .rise({ copy.value }, reduced, RiseDistance * 1.5f),
            )
        }
        Countdown(
            progress = { countdown.value },
            accent = accent,
            track = c.fill,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(bottom = TfSpace.xxl),
        )
    }
}

/**
 * Five spokes on an orbit around the core. Values are read through lambdas so the spin and
 * settle animate in the layout and draw phases without recomposing the wheel every frame.
 */
@Composable
private fun ActivityWheel(
    chosenIndex: Int,
    accent: Color,
    draw: () -> Float,
    spin: () -> Float,
    settle: () -> Float,
) {
    val c = LocalTf.current
    val activities = LaunchActivity.entries
    val step = 360f / activities.size
    val brandAccent = c.accent
    val track = c.separator

    Box(Modifier.size(WheelSize), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val d = draw()
            val s = settle()
            // A soft light in today's colour, gathering as the wheel comes to rest.
            val glowRadius = size.minDimension * 0.62f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.10f * d + 0.20f * s), Color.Transparent),
                    center = center,
                    radius = glowRadius,
                ),
                radius = glowRadius,
                center = center,
            )
            val orbit = OrbitRadius.toPx()
            drawArc(
                color = track,
                startAngle = -90f,
                sweepAngle = 360f * d,
                useCenter = false,
                topLeft = Offset(center.x - orbit, center.y - orbit),
                size = Size(orbit * 2, orbit * 2),
                style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round),
            )
            val inner = InnerRingRadius.toPx()
            drawArc(
                color = lerp(brandAccent, accent, s.coerceIn(0f, 1f)).copy(alpha = 0.35f),
                startAngle = 90f,
                sweepAngle = 360f * d,
                useCenter = false,
                topLeft = Offset(center.x - inner, center.y - inner),
                size = Size(inner * 2, inner * 2),
                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
            )
        }

        // Core: the brand mark, taking today's colour once the wheel stops.
        Box(
            Modifier
                .size(CoreSize)
                .graphicsLayer {
                    val d = draw()
                    scaleX = 0.6f + 0.4f * d
                    scaleY = 0.6f + 0.4f * d
                    alpha = d
                }
                .drawBehind { drawCircle(lerp(brandAccent, accent, settle().coerceIn(0f, 1f))) },
            contentAlignment = Alignment.Center,
        ) {
            // Two glyphs cross-fade so the mark keeps its contrast on either fill.
            Box(Modifier.graphicsLayer { alpha = 1f - settle().coerceIn(0f, 1f) }) {
                TfIcon("sparkles", size = 30, color = onAccent(brandAccent))
            }
            Box(Modifier.graphicsLayer { alpha = settle().coerceIn(0f, 1f) }) {
                TfIcon("sparkles", size = 30, color = onAccent(accent))
            }
        }

        activities.forEachIndexed { index, activity ->
            val color = c.named(activity.colorName)
            val chosen = index == chosenIndex
            Box(
                Modifier
                    .offset {
                        val radians = (-90f + index * step + spin()) * (PI / 180.0)
                        val r = OrbitRadius.toPx()
                        IntOffset((cos(radians) * r).roundToInt(), (sin(radians) * r).roundToInt())
                    }
                    .size(SpokeSize)
                    .graphicsLayer {
                        val d = draw()
                        val s = settle()
                        val scale = d * if (chosen) 1f + 0.3f * s else 1f - 0.12f * s
                        scaleX = scale
                        scaleY = scale
                        alpha = d * if (chosen) 1f else 1f - 0.5f * s
                    }
                    .drawBehind {
                        val fill = if (chosen) lerp(color.soft(0.18f), color, settle().coerceIn(0f, 1f)) else color.soft(0.18f)
                        drawCircle(fill)
                    },
                contentAlignment = Alignment.Center,
            ) {
                // Swap to the on-colour as the chosen spoke fills; others keep their own tint.
                Box(Modifier.graphicsLayer { alpha = if (chosen) 1f - settle().coerceIn(0f, 1f) else 1f }) {
                    TfIcon(activity.icon, size = 20, color = color)
                }
                if (chosen) {
                    Box(Modifier.graphicsLayer { alpha = settle().coerceIn(0f, 1f) }) {
                        TfIcon(activity.icon, size = 20, color = onAccent(color))
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityChip(activity: LaunchActivity, accent: Color, modifier: Modifier = Modifier) {
    val c = LocalTf.current
    Row(
        modifier
            .clip(CircleShape)
            .background(accent.soft(0.16f))
            .padding(horizontal = TfSpace.md, vertical = TfSpace.xs + TfSpace.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TfIcon(activity.icon, size = 14, color = accent)
        Spacer(Modifier.width(TfSpace.xs + TfSpace.xxs))
        TfText(text = tr(activity.labelKey), style = T.footnoteEmphasized, color = c.label)
    }
}

/** How long until the app opens on its own. Decorative: the tap action carries the meaning. */
@Composable
private fun Countdown(progress: () -> Float, accent: Color, track: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(width = TfLayout.grabberWidth * 1.5f, height = 3.dp)
            .drawBehind {
                val radius = CornerRadius(size.height / 2f)
                drawRoundRect(track, cornerRadius = radius)
                drawRoundRect(accent, size = Size(size.width * progress(), size.height), cornerRadius = radius)
            },
    )
}

/** Fades in and, unless motion is reduced, rises [distance] into place. */
private fun Modifier.rise(progress: () -> Float, reduced: Boolean, distance: Dp = RiseDistance): Modifier =
    graphicsLayer {
        val p = progress()
        alpha = p.coerceIn(0f, 1f)
        translationY = if (reduced) 0f else (1f - p) * distance.toPx()
    }
