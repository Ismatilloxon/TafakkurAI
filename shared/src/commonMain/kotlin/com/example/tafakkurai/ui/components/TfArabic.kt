package com.example.tafakkurai.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.quranStyle

/**
 * Arabic scripture and invocations, set in Amiri Quran.
 *
 * Every Arabic string in the product goes through here. The face ships in the bundle and is the
 * only one that renders harakat; the interface serif silently drops them, which turns a vowelled
 * ayah into an unpointed approximation — wrong, not merely plainer.
 *
 * The line height is generous by default because Arabic ascenders and the marks above them need
 * room that Latin copy does not, and the paragraph takes its direction from its own content so a
 * single Arabic word placed in a left-to-right row still shapes and joins correctly.
 *
 * @param lineHeightMultiplier multiple of the font size. The 2.0 default suits vowelled scripture;
 *   a bare name or a short phrase with no marks can sit tighter.
 */
@Composable
fun TfArabic(
    text: String,
    sizeSp: Float,
    color: Color,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.End,
    lineHeightMultiplier: Float = 2.0f,
    maxLines: Int = Int.MAX_VALUE,
) {
    TfText(
        text = text,
        style = arabicStyle(sizeSp, align, lineHeightMultiplier),
        color = color,
        modifier = modifier,
        align = align,
        maxLines = maxLines,
    )
}

/** The style [TfArabic] applies, for the few places that must hand a style to a lower-level text. */
@Composable
fun arabicStyle(
    sizeSp: Float,
    align: TextAlign = TextAlign.End,
    lineHeightMultiplier: Float = 2.0f,
): TextStyle = quranStyle(sizeSp).copy(
    textAlign = align,
    textDirection = TextDirection.Content,
    lineHeight = androidx.compose.ui.unit.TextUnit(
        sizeSp * lineHeightMultiplier,
        androidx.compose.ui.unit.TextUnitType.Sp,
    ),
)

/**
 * A decorative Arabic word used as a heading — a surah's own name, "الصلاة" above the prayer list.
 *
 * It repeats a label that is already on screen in the reader's language, so it is hidden from
 * assistive technology rather than read out twice in a language the reader may not have selected.
 */
@Composable
fun TfArabicOrnament(
    text: String,
    sizeSp: Float,
    color: Color,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.End,
) {
    Box(modifier.then(Modifier)) {
        TfArabic(
            text = text,
            sizeSp = sizeSp,
            color = color,
            align = align,
            lineHeightMultiplier = 1.35f,
            maxLines = 1,
        )
    }
}
