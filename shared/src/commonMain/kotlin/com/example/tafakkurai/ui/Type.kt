package com.example.tafakkurai.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import org.jetbrains.compose.resources.Font
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import tafakkurai.shared.generated.resources.Res
import tafakkurai.shared.generated.resources.amiri_quran

/**
 * The text half of the design system, built on Apple's eleven text styles.
 *
 * Sizes, line heights and tracking match the platform at the default Dynamic Type size, and
 * because every value is declared in `sp` they scale with the reader's own text-size setting.
 * A screen picks a role — [headline], [body], [footnote] — never a number.
 *
 * Two families do the work. [TfFonts.sans] is the interface: labels, controls, data. A reading
 * serif carries long-form reflection, and [quranFontFamily] carries Arabic scripture. Nothing
 * else is introduced, and no role uses a weight heavier than SemiBold apart from the two
 * largest titles, which are Bold on the platform too.
 */

object TfFonts {
    /** The interface face. Resolves to SF Pro on iOS and Roboto on Android. */
    val sans: FontFamily = FontFamily.Default

    /** Long-form reading: reflections, journal entries, translated scripture. */
    val reading: FontFamily = FontFamily.Serif

    /** Figures that must align in a column — amounts, timers, counts. */
    val numeric: FontFamily = FontFamily.Monospace
}

/**
 * Amiri Quran, shaped for Arabic with full diacritics.
 *
 * The face ships in the bundle and is the only one here that renders harakat correctly; the
 * interface serif drops them to approximate glyphs. Arabic scripture uses this and nothing else.
 */
@Composable
fun quranFontFamily(): FontFamily = FontFamily(Font(Res.font.amiri_quran))

/** Line height measured from the text's own baseline box, as the platform does it. */
private val TrimmedLineHeight = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
)

@Immutable
data class TfType(
    val largeTitle: TextStyle,
    val title1: TextStyle,
    val title2: TextStyle,
    val title3: TextStyle,
    val headline: TextStyle,
    val body: TextStyle,
    val bodyEmphasized: TextStyle,
    val callout: TextStyle,
    val subheadline: TextStyle,
    val subheadlineEmphasized: TextStyle,
    val footnote: TextStyle,
    val footnoteEmphasized: TextStyle,
    val caption1: TextStyle,
    val caption2: TextStyle,
    /** Grouped-list section header: sentence case, never decorative capitals. */
    val sectionHeader: TextStyle,
    /** Explanatory text under a grouped section. */
    val sectionFooter: TextStyle,
    /** A value shown at the trailing edge of a row. */
    val rowValue: TextStyle,
    /** Long-form reading, set in the reading serif at a comfortable measure. */
    val readingBody: TextStyle,
    /** A title above long-form reading. */
    val readingTitle: TextStyle,
    /** Translated scripture — slightly larger and airier than interface body. */
    val translation: TextStyle,
    /** Figures in a column: amounts, durations, streak counts. */
    val numeric: TextStyle,
    /** Large figures in a summary — a balance, a total, a score. */
    val numericLarge: TextStyle,
)

private fun style(
    size: Float,
    lineHeight: Float,
    weight: FontWeight = FontWeight.Normal,
    tracking: Float = 0f,
    family: FontFamily = TfFonts.sans,
    align: TextAlign = TextAlign.Unspecified,
) = TextStyle(
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    fontWeight = weight,
    fontFamily = family,
    letterSpacing = tracking.sp,
    textAlign = align,
    lineHeightStyle = TrimmedLineHeight,
)

/**
 * The default scale. Tracking follows Apple's optical corrections: large text is let out,
 * body text is tightened, so neither looks loose at size.
 */
val TfTypeDefault = TfType(
    largeTitle = style(34f, 41f, FontWeight.Bold, 0.37f),
    title1 = style(28f, 34f, FontWeight.Bold, 0.36f),
    title2 = style(22f, 28f, FontWeight.SemiBold, 0.35f),
    title3 = style(20f, 25f, FontWeight.SemiBold, 0.38f),
    headline = style(17f, 22f, FontWeight.SemiBold, -0.41f),
    body = style(17f, 22f, FontWeight.Normal, -0.41f),
    bodyEmphasized = style(17f, 22f, FontWeight.Medium, -0.41f),
    callout = style(16f, 21f, FontWeight.Normal, -0.32f),
    subheadline = style(15f, 20f, FontWeight.Normal, -0.24f),
    subheadlineEmphasized = style(15f, 20f, FontWeight.Medium, -0.24f),
    footnote = style(13f, 18f, FontWeight.Normal, -0.08f),
    footnoteEmphasized = style(13f, 18f, FontWeight.Medium, -0.08f),
    caption1 = style(12f, 16f, FontWeight.Normal, 0f),
    caption2 = style(11f, 13f, FontWeight.Normal, 0.06f),
    sectionHeader = style(13f, 18f, FontWeight.Normal, -0.08f),
    sectionFooter = style(13f, 18f, FontWeight.Normal, -0.08f),
    rowValue = style(17f, 22f, FontWeight.Normal, -0.41f),
    readingBody = style(17f, 28f, FontWeight.Normal, 0f, TfFonts.reading),
    readingTitle = style(24f, 31f, FontWeight.Normal, 0f, TfFonts.reading),
    translation = style(16f, 26f, FontWeight.Normal, 0f, TfFonts.reading),
    numeric = style(15f, 20f, FontWeight.Medium, 0f, TfFonts.numeric),
    numericLarge = style(28f, 34f, FontWeight.SemiBold, 0f, TfFonts.numeric),
)

/**
 * Arabic scripture.
 *
 * Needs the bundled face, so it is resolved in composition rather than declared as a constant.
 * The generous line height leaves room for harakat above and below the baseline, and the text
 * aligns to the trailing edge, which is the right edge under a right-to-left layout direction.
 */
@Composable
fun quranStyle(sizeSp: Float = 28f): TextStyle = TextStyle(
    fontSize = sizeSp.sp,
    lineHeight = (sizeSp * 2.0f).sp,
    fontFamily = quranFontFamily(),
    fontWeight = FontWeight.Normal,
    textAlign = TextAlign.End,
    lineHeightStyle = TrimmedLineHeight,
)

val LocalTfType: ProvidableCompositionLocal<TfType> = staticCompositionLocalOf { TfTypeDefault }

/** Shorthand for the active scale, matching [C] for colour. */
val T: TfType
    @Composable get() = LocalTfType.current

/**
 * Caps how far Dynamic Type may stretch a style whose container cannot grow — a tab bar label,
 * a fixed-height badge. Everything that can reflow should scale freely instead of calling this.
 */
fun TextStyle.limitScaling(maxScale: Float = 1.3f, fontScale: Float): TextStyle {
    if (fontScale <= maxScale) return this
    val factor = maxScale / fontScale
    return copy(
        fontSize = fontSize * factor,
        lineHeight = if (lineHeight.isSpecified) lineHeight * factor else lineHeight,
    )
}

/** Sets a line height as a multiple of the style's own size. */
fun TextStyle.withLineHeight(multiplier: Float): TextStyle =
    copy(lineHeight = (fontSize.value * multiplier).sp)
