package com.example.tafakkurai.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.heading

// ─────────────────────────────────────────────────────────────────────────────
// Primitives. Everything a screen draws goes through one of these, so a change
// to press feedback, text rendering or surface treatment reaches the whole
// product at once.
// ─────────────────────────────────────────────────────────────────────────────

// ── Text ─────────────────────────────────────────────────────────────────────

/**
 * Renders a string in one of the system's text roles.
 *
 * This is the form new code uses: pick the role from [TfType] and let it carry size, line
 * height, weight and tracking together, so a heading cannot drift a point away from its
 * neighbour on another screen.
 */
@Composable
fun TfText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Ellipsis,
) {
    BasicText(
        text = text,
        modifier = modifier,
        maxLines = maxLines,
        overflow = overflow,
        style = if (align != null) style.copy(color = color, textAlign = align) else style.copy(color = color),
    )
}

/**
 * The point-and-weight form kept for screens that have not yet moved to a text role.
 *
 * Takes the same arguments the previous kit did so existing call sites keep compiling and keep
 * their intended size. New code should prefer the [TextStyle] overload above; this one cannot
 * guarantee that two screens asking for "15f, Medium" mean the same thing.
 *
 * @param lineHeight a multiple of [size]; 0 leaves the font's own leading.
 */
@Composable
fun TfText(
    text: String,
    color: Color,
    size: Float = 14f,
    weight: FontWeight = FontWeight.Normal,
    family: FontFamily = TfFonts.sans,
    lineHeight: Float = 0f,
    letterSpacing: Float = 0f,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = text,
        modifier = modifier,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            color = color,
            fontSize = size.sp,
            fontWeight = weight,
            fontFamily = family,
            lineHeight = if (lineHeight > 0f) (size * lineHeight).sp else TextUnit.Unspecified,
            letterSpacing = letterSpacing.sp,
            textAlign = align,
        ),
    )
}

// ── Press feedback ───────────────────────────────────────────────────────────

/**
 * Press feedback for a control that has no fill of its own — a bar button, an inline link, a
 * glyph. The platform's signal here is opacity, not movement.
 */
@Composable
fun Modifier.tfPressable(
    onClick: () -> Unit,
    enabled: Boolean = true,
    role: Role = Role.Button,
    contentDescription: String? = null,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduced = rememberReducedMotionState()
    val alpha by animateFloatAsState(
        targetValue = if (pressed && enabled) TfPress.dimAlpha else 1f,
        animationSpec = tween(if (reduced) 0 else TfMotion.quick, easing = TfMotion.easeOut),
        label = "press-dim",
    )
    return this
        .alpha(if (enabled) alpha else TfPress.dimAlpha)
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = onClick,
        )
        .semantics {
            this.role = role
            if (contentDescription != null) this.contentDescription = contentDescription
        }
}

/**
 * Press feedback for a row or card: the surface takes the palette's [TfColors.selection] tint
 * while the finger is down and releases it on lift, which is how a list reports a tap on iOS.
 *
 * Draws its own background, so the caller should not also set one.
 */
@Composable
fun Modifier.tfPressableSurface(
    onClick: () -> Unit,
    resting: Color,
    enabled: Boolean = true,
    contentDescription: String? = null,
): Modifier {
    val c = LocalTf.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduced = rememberReducedMotionState()
    val fill by animateColorAsState(
        targetValue = if (pressed && enabled) c.selection.compositeOver(resting) else resting,
        animationSpec = tween(if (reduced) 0 else TfMotion.quick, easing = TfMotion.easeOut),
        label = "press-fill",
    )
    return this
        .background(fill)
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = onClick,
        )
        .semantics {
            role = Role.Button
            if (contentDescription != null) this.contentDescription = contentDescription
        }
}

/** Flattens a translucent tint onto an opaque base so no surface shows what is behind it. */
private fun Color.compositeOver(base: Color): Color {
    if (alpha >= 1f) return this
    val a = alpha
    return Color(
        red = red * a + base.red * (1 - a),
        green = green * a + base.green * (1 - a),
        blue = blue * a + base.blue * (1 - a),
        alpha = 1f,
    )
}

/**
 * The previous kit's press modifier, retained because several hundred call sites pass it.
 *
 * It no longer honours the scale it is handed. Callers asked for dips as deep as 0.9, which
 * reads as a web button rather than an iOS control, so the system floors every press at
 * [TfPress.subtle] and adds the opacity change the platform actually uses. Remove the argument
 * as screens migrate; new code should call [tfPressable] or [tfPressableSurface].
 */
@Composable
fun pressScale(onClick: () -> Unit, scaleTo: Float = TfPress.subtle): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduced = rememberReducedMotionState()
    val floored = scaleTo.coerceAtLeast(TfPress.subtle)
    val duration = if (reduced) 0 else TfMotion.quick
    val scale by animateFloatAsState(
        targetValue = if (pressed) floored else 1f,
        animationSpec = tween(duration, easing = TfMotion.easeOut),
        label = "press-scale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (pressed) 0.72f else 1f,
        animationSpec = tween(duration, easing = TfMotion.easeOut),
        label = "press-alpha",
    )
    return Modifier
        .scale(scale)
        .alpha(alpha)
        .clickable(
            interactionSource = interaction,
            indication = null,
            onClick = onClick,
        )
}

// ── Surfaces ─────────────────────────────────────────────────────────────────

/**
 * A content surface.
 *
 * One flat fill, one radius, no border and no gradient. The previous card drew a vertical
 * gradient and a hairline outline, which made every piece of content look like a separate
 * floating object; grouping is the job of space and a section heading, and a card is for
 * content that genuinely is one object.
 *
 * Prefer a grouped list ([com.example.tafakkurai.ui.components.TfSection]) when the content is
 * a set of rows. Reach for a card only when it is a single composed thing — a summary, an
 * entry, a chart.
 */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    pad: Int = 16,
    radius: Int = TfRadius.group.value.toInt(),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalTf.current
    val shape = RoundedCornerShape(radius.dp)
    val base = Modifier.clip(shape)
    Column(
        modifier = if (onClick != null) {
            modifier.then(base).tfPressableSurface(onClick, resting = c.surface)
        } else {
            modifier.then(base).background(c.surface)
        }.padding(pad.dp),
        content = content,
    )
}

// ── Headings ─────────────────────────────────────────────────────────────────

/**
 * A screen's large title, matching the platform's own.
 *
 * [serif] sets the title in the reading face, which belongs on scripture and reflection and
 * nowhere else.
 */
@Composable
fun LargeTitle(
    title: String,
    subtitle: String? = null,
    serif: Boolean = false,
    right: @Composable (() -> Unit)? = null,
) {
    val c = LocalTf.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = TfLayout.screenMargin, end = TfLayout.screenMargin, top = TfSpace.sm, bottom = TfSpace.md),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f)) {
            // Title first, then the line that explains it. The explanation used to sit above the
            // title as an eyebrow, so the smallest, palest text on the screen was the first thing
            // read and the screen's own name came second.
            TfText(
                text = title,
                style = if (serif) T.readingTitle.copy(fontSize = T.largeTitle.fontSize) else T.largeTitle,
                color = c.label,
                modifier = Modifier.semantics { heading() },
            )
            if (subtitle != null) {
                TfText(subtitle, T.subheadline, c.labelSecondary, Modifier.padding(top = TfSpace.xxs))
            }
        }
        right?.let {
            Box(Modifier.padding(start = TfSpace.md, bottom = TfSpace.xs)) { it() }
        }
    }
}

/**
 * A heading above a group of content.
 *
 * Sentence case at footnote size in the secondary label colour — the platform's grouped section
 * header. The previous version set it at 21–27pt bold, which competed with the screen title.
 */
@Composable
fun SectionTitle(
    title: String,
    action: String? = null,
    onAction: () -> Unit = {},
    serif: Boolean = false,
) {
    val c = LocalTf.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = TfLayout.screenMargin, end = TfLayout.screenMargin, bottom = TfLayout.headerGap),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        TfText(
            text = title,
            style = if (serif) T.readingTitle else T.title3,
            color = c.label,
            modifier = Modifier.weight(1f),
        )
        if (action != null) {
            TfText(
                text = action,
                style = T.subheadline,
                color = c.accent,
                modifier = Modifier
                    .padding(start = TfSpace.md)
                    .tfPressable(onAction, contentDescription = action),
            )
        }
    }
}

/**
 * A minor heading inside a section.
 *
 * Previously an uppercase monospace eyebrow. Capitals and letter-spacing were doing decorative
 * work rather than carrying meaning, and they read as a template, so this is now the platform's
 * grouped-section header: sentence case, footnote, secondary.
 */
@Composable
fun Overline(text: String, color: Color? = null, modifier: Modifier = Modifier) {
    val c = LocalTf.current
    TfText(
        text = text,
        style = T.sectionHeader,
        color = color ?: c.labelSecondary,
        modifier = modifier,
    )
}

// ── Indicators ───────────────────────────────────────────────────────────────

/**
 * A determinate progress track.
 *
 * Reports its value to assistive technology, so progress is never conveyed by the fill alone.
 */
@Composable
fun ProgressBar(
    value: Float,
    color: Color,
    height: Int = 4,
    modifier: Modifier = Modifier,
    track: Color? = null,
) {
    val c = LocalTf.current
    val bounded = value.coerceIn(0f, 1f)
    Box(
        modifier
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(bounded, 0f..1f) }
            .height(height.dp)
            .clip(TfShapes.full)
            .background(track ?: c.fill),
    ) {
        Box(
            Modifier
                .fillMaxWidth(bounded)
                .fillMaxHeight()
                .clip(TfShapes.full)
                .background(color),
        )
    }
}

/**
 * A small status capsule.
 *
 * Sentence case at footnote size. The previous version uppercased its label in a monospace
 * face, which turned every status into a badge competing for attention.
 */
@Composable
fun Pill(
    text: String,
    color: Color,
    soft: Color,
    modifier: Modifier = Modifier,
    leading: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier
            .clip(TfShapes.full)
            .background(soft)
            .padding(horizontal = TfSpace.sm, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TfSpace.xs),
    ) {
        leading?.invoke()
        TfText(text, T.caption1, color, maxLines = 1)
    }
}

/**
 * A tinted glyph that identifies a piece of content.
 *
 * Draws the glyph alone. The previous version wrapped every icon in a coloured rounded square,
 * which scattered unrelated colour blocks across each screen; where that tile is genuinely the
 * platform pattern — a Settings navigation row — [com.example.tafakkurai.ui.components.TfRowIcon]
 * draws it systematically instead.
 */
@Composable
fun IconBadge(
    name: String,
    color: Color,
    size: Int = 40,
    iconSize: Int = 20,
    soft: Color? = null,
) {
    Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
        TfIcon(name, size = iconSize, color = color)
    }
}

/**
 * A segmented control.
 *
 * The selected segment is a raised surface inside a recessed track, which is the platform's
 * own construction and reads correctly in every palette.
 */
@Composable
fun Segmented(
    tabs: List<Pair<String, String>>,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalTf.current
    Row(
        modifier
            .fillMaxWidth()
            .height(32.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(c.fillSecondary)
            .padding(2.dp),
    ) {
        tabs.forEach { (key, label) ->
            val on = value == key
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .then(
                        if (on) Modifier.background(c.surfaceElevated) else Modifier,
                    )
                    .tfPressable(
                        onClick = { onChange(key) },
                        role = Role.Tab,
                        contentDescription = label,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                TfText(
                    text = label,
                    style = if (on) T.footnoteEmphasized else T.footnote,
                    color = if (on) c.label else c.labelSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * An assistant suggestion, shown inline where it applies.
 *
 * Reads as a quiet note rather than a promoted banner: a flat surface, a leading accent rule to
 * mark where it came from, and a plain text action. It previously used a purple-to-accent
 * gradient with a glowing circular sparkle, which announced "generated" rather than saying
 * anything useful, and looked identical on every screen it appeared on.
 */
@Composable
fun ProactiveCard(
    text: String,
    action: String? = null,
    onAction: () -> Unit = {},
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val c = LocalTf.current
    if (LocalProactivity.current == "ambient" && compact) return
    Row(
        modifier
            .fillMaxWidth()
            .clip(TfShapes.group)
            .background(c.surface)
            .height(IntrinsicSize.Min),
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(c.accent))
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = TfLayout.rowInset, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(TfSpace.sm),
        ) {
            TfText(text, T.subheadline, c.label)
            if (action != null) {
                TfText(
                    text = action,
                    style = T.subheadlineEmphasized,
                    color = c.accent,
                    modifier = Modifier.tfPressable(onAction, contentDescription = action),
                )
            }
        }
    }
}

// ── Dividers ─────────────────────────────────────────────────────────────────

/**
 * A separator between rows.
 *
 * [inset] aligns the rule with the row's text rather than its leading glyph, which is how the
 * platform keeps a list's left edge reading as a single column.
 */
@Composable
fun TfSeparator(inset: Dp = TfLayout.rowInset, modifier: Modifier = Modifier) {
    val c = LocalTf.current
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = inset)
            .height(hairlineThickness)
            .drawHairline(c.separator),
    )
}

/**
 * Reduce Motion, readable from the `ui` package.
 *
 * Delegates to the platform implementation in `ui.components`; the alias exists so primitives
 * here do not have to reach across packages at every call site.
 */
@Composable
fun rememberReducedMotionState(): Boolean =
    com.example.tafakkurai.ui.components.rememberReducedMotion()
