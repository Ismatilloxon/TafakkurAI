package com.example.tafakkurai.ui.components

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Picks the largest font size, from [maxFontSize] down to [minFontSize], at which the text fits its
 * box and every line break falls between words.
 *
 * Localized words run long ("Воодушевление", a full name), and plain wrapping splits them mid-word
 * in a narrow column. Shrinking a little keeps the word whole. When even [minFontSize] cannot, the
 * text still renders at that size rather than disappearing.
 */
@Immutable
data class WordSafeAutoSize(
    val maxFontSize: TextUnit,
    val minFontSize: TextUnit,
    val stepSize: TextUnit = 0.5.sp,
) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        val min = minFontSize.value
        val step = stepSize.value.coerceAtLeast(0.25f)
        var size = maxFontSize.value
        while (size > min) {
            if (performLayout(constraints, text, size.sp).fitsWholeWords(text)) return size.sp
            size -= step
        }
        return min.sp
    }
}

/** True when nothing is cut off and no line ends between two letters of one word. */
internal fun TextLayoutResult.fitsWholeWords(text: CharSequence): Boolean {
    if (hasVisualOverflow) return false
    for (line in 0 until lineCount - 1) {
        val end = getLineEnd(line, visibleEnd = false)
        if (end in 1 until text.length && text[end - 1].isWordPart() && text[end].isWordPart()) return false
    }
    return true
}

/** Letters include the Uzbek ʻ and ʼ (modifier letters), so "oʻrganish" counts as one word. */
private fun Char.isWordPart(): Boolean = isLetterOrDigit() || this == '\'' || this == '’'

private val DefaultFitSize = 17.sp

/**
 * Text that shrinks, to [minScale] of its role's size at most, instead of splitting a word or
 * running past [maxLines].
 *
 * For a localized label or a person's name in a column that cannot grow: a greeting beside a
 * control, a label under an icon, a bar title. Text that can reflow should use [TfText].
 */
@Composable
fun TfFitText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    minScale: Float = 0.75f,
) {
    val max = if (style.fontSize.isSp) style.fontSize else DefaultFitSize
    val autoSize = remember(max, minScale) { WordSafeAutoSize(max, max * minScale) }
    // Keep the leading proportional, or a shrunk line keeps the full-size gaps.
    val lineHeight = if (style.lineHeight.isSp) (style.lineHeight.value / max.value).em else style.lineHeight
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = color, lineHeight = lineHeight, textAlign = align ?: style.textAlign),
        overflow = TextOverflow.Ellipsis,
        maxLines = maxLines,
        autoSize = autoSize,
    )
}
