package com.example.tafakkurai.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The measurement half of the design system: space, radius, hit targets and motion.
 *
 * Every number here is a decision, not a default. Screens and components read these instead of
 * writing literals, so density stays coherent when one value is tuned. The colour half lives in
 * [TfColors] and the text half in [TfType].
 */

// ── Space ────────────────────────────────────────────────────────────────────

/**
 * A 4pt scale. Related things sit one step apart, unrelated things two or more — the gap is
 * what does the grouping, so a container is rarely needed.
 */
object TfSpace {
    /** Hairline gaps: icon to its own label, a value to its unit. */
    val xxs: Dp = 2.dp

    /** Inside a single line of content. */
    val xs: Dp = 4.dp

    /** Title to its description. Stacked label pairs. */
    val sm: Dp = 8.dp

    /** Icon to label. Items inside one row. */
    val md: Dp = 12.dp

    /** The default gap between sibling elements. */
    val lg: Dp = 16.dp

    /** Content inset inside a grouped row. */
    val xl: Dp = 20.dp

    /** Between unrelated blocks inside a section. */
    val xxl: Dp = 24.dp

    /** Between sections of a screen. */
    val xxxl: Dp = 32.dp
}

/**
 * Layout rules that apply to a whole screen rather than to one element.
 *
 * iPhone grouped content is inset 20pt from the screen edge and its rows are inset a further
 * 16pt from the group, which puts row text 36pt in — the alignment every Apple list shares.
 */
object TfLayout {
    /** Leading and trailing margin for screen-level content. */
    val screenMargin: Dp = 20.dp

    /** Leading and trailing padding inside a grouped row. */
    val rowInset: Dp = 16.dp

    /** Where a separator starts when the row has leading content to align past. */
    val separatorInsetWithIcon: Dp = 52.dp

    /** Vertical gap between two grouped sections. */
    val sectionGap: Dp = 28.dp

    /** Gap from a section header to its first row. */
    val headerGap: Dp = 8.dp

    /** Gap from a section's last row to its footer. */
    val footerGap: Dp = 7.dp

    /** A plain single-line row. */
    val rowHeight: Dp = 44.dp

    /** A row carrying a title and a subtitle. */
    val rowHeightSubtitle: Dp = 58.dp

    /**
     * How much of a row a trailing value may take.
     *
     * Without a cap the value is measured before the weighted title column and a long one — a
     * formatted size, a long setting name — leaves the title a few points to wrap inside, one
     * character per line. The title owns the row; the value truncates.
     */
    val rowValueMaxWidth: Dp = 160.dp

    /** Smallest tappable square anywhere in the product. */
    val touchTarget: Dp = 44.dp

    /** Height of a navigation bar's content, excluding the status bar. */
    val navBarHeight: Dp = 44.dp

    /** Height of the tab bar's content, excluding the home indicator. */
    val tabBarHeight: Dp = 49.dp

    /** Space reserved below scrolling content so the tab bar never covers the last row. */
    val tabBarScrollPadding: Dp = 24.dp

    /** Width of the standard grabber on a sheet. */
    val grabberWidth: Dp = 36.dp

    /** Height of the standard grabber on a sheet. */
    val grabberHeight: Dp = 5.dp
}

// ── Shape ────────────────────────────────────────────────────────────────────

/**
 * Four radii, each with a job. A fifth would mean two surfaces disagree about what they are.
 */
object TfRadius {
    /** Segmented controls, small fills, inline chips. */
    val control: Dp = 14.dp

    /** Grouped list sections and content cards — the iOS inset-group radius. */
    val group: Dp = 16.dp

    /** Buttons and standalone fields. */
    val button: Dp = 18.dp

    /** Sheets and dialogs. */
    val sheet: Dp = 22.dp

    /** Capsules: avatars, dots, progress tracks, switch tracks. */
    val full: Dp = 999.dp
}

object TfShapes {
    val control: Shape = RoundedCornerShape(TfRadius.control)
    val group: Shape = RoundedCornerShape(TfRadius.group)
    val button: Shape = RoundedCornerShape(TfRadius.button)
    val full: Shape = RoundedCornerShape(TfRadius.full)
    val sheet: Shape = RoundedCornerShape(topStart = TfRadius.sheet, topEnd = TfRadius.sheet)

    /** First row of a grouped section: rounded on top, square where the next row joins. */
    val groupTop: Shape = RoundedCornerShape(topStart = TfRadius.group, topEnd = TfRadius.group)

    /** Last row of a grouped section. */
    val groupBottom: Shape = RoundedCornerShape(bottomStart = TfRadius.group, bottomEnd = TfRadius.group)
}

// ── Stroke ───────────────────────────────────────────────────────────────────

object TfStroke {
    /**
     * A true one-pixel rule at any screen scale. [drawBottomSeparator] converts this, so a
     * separator stays as thin on a 3x phone as the ones the system draws — 0.5.dp would render
     * 1.5px and read as a grey band.
     */
    const val hairlinePx: Float = 1f

    /** Focus ring and selected-border weight. */
    val focus: Dp = 2.dp
}

// ── Motion ───────────────────────────────────────────────────────────────────

/**
 * Motion exists to explain where something came from and what it did. Nothing here loops,
 * bounces for effect, or runs without a state change behind it.
 *
 * Durations match the platform: a control responds within [quick], a view transition settles
 * within [standard], and only a full-screen change earns [emphasized]. Honour Reduce Motion by
 * routing through [TfMotion.fade] via `rememberReducedMotion()`.
 */
object TfMotion {
    /** Press, selection, toggle — fast enough to feel like a direct response. */
    const val quick: Int = 150

    /** Expand, collapse, insert, remove. */
    const val standard: Int = 250

    /** Sheets, pushes, anything that replaces what is on screen. */
    const val emphasized: Int = 350

    /** Entering content decelerates into place. */
    val easeOut: Easing = CubicBezierEasing(0f, 0f, 0.2f, 1f)

    /** Leaving content accelerates away. */
    val easeIn: Easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)

    /** Content that moves within the screen. */
    val easeInOut: Easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

    /** The platform's own interface spring: settles without overshoot you can see. */
    fun <T> spring(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)

    /** A spring with a trace of give, for something the finger is dragging. */
    fun <T> springGentle(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow)

    fun <T> enter(durationMs: Int = standard): FiniteAnimationSpec<T> =
        tween(durationMs, easing = easeOut)

    fun <T> exit(durationMs: Int = quick): FiniteAnimationSpec<T> =
        tween(durationMs, easing = easeIn)

    /** The Reduce Motion substitute: state still changes, nothing travels. */
    fun <T> fade(durationMs: Int = quick): FiniteAnimationSpec<T> =
        tween(durationMs, easing = easeInOut)
}

/**
 * How far a control dips when pressed. iOS shrinks almost nothing and dims instead, so these
 * are deliberately near 1 — the old 0.94 read as a web button.
 */
object TfPress {
    /** A row or card: no scale at all, only the fill change the platform uses. */
    const val none: Float = 1f

    /** A button: barely perceptible, enough to confirm the finger landed. */
    const val subtle: Float = 0.98f

    /** A small icon control, where there is no fill to dim. */
    const val control: Float = 0.92f

    /** Opacity a pressed label or glyph falls to. */
    const val dimAlpha: Float = 0.4f
}
