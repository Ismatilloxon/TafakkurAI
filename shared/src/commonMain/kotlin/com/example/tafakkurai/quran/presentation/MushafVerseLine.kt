package com.example.tafakkurai.quran.presentation

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.quran.MushafLine
import com.example.tafakkurai.quran.arabicIndic
import com.example.tafakkurai.ui.Fonts
import com.example.tafakkurai.ui.TfText
import kotlin.math.cos
import kotlin.math.sin
import com.example.tafakkurai.ui.components.TfArabic
import com.example.tafakkurai.ui.components.TfArabicOrnament

/** Reader colors are shared by the page, selection and verse ornaments. */
internal object MushafColors {
    val paper = Color(0xFF111E15)
    val header = Color(0xFF3D5942)
    val ink = Color(0xFFF5F7F2)
    val rule = Color(0xFF778278)
    val selection = Color(0xFF34543D)
}

/** Printed line order is retained; large accessibility text wraps without clipping marks. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MushafVerseLine(
    line: MushafLine.Verse,
    selectedAyah: Int?,
    playingAyah: Int?,
    onTapAyah: (Int, Int) -> Unit,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            line.words.forEach { word ->
                val selected = word.ayahNumber == selectedAyah || word.ayahNumber == playingAyah
                val tint by animateColorAsState(
                    if (selected) MushafColors.selection else Color.Transparent,
                    label = "mushaf-ayah-selection",
                )
                val label = tr("quran.reader.ayah_a11y", word.ayahNumber)
                Box(
                    Modifier.widthIn(min = 44.dp).heightIn(min = 66.dp)
                        .clip(RoundedCornerShape(14.dp)).background(tint)
                        .clickable(role = Role.Button, onClickLabel = label) {
                            onTapAyah(word.surahNumber, word.ayahNumber)
                        }
                        .semantics {
                            this.selected = selected
                            contentDescription = if (word.isEndMarker) label else "${word.text}. $label"
                        }
                        .padding(horizontal = 2.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (word.isEndMarker) {
                        AyahRosette(word.ayahNumber)
                    } else {
                        TfArabic(
                            text = word.text,
                            sizeSp = 29f,
                            color = MushafColors.ink,
                            align = TextAlign.Center,
                            lineHeightMultiplier = 1.85f,
                        )
                    }
                }
            }
        }
    }
}

/** Vector end marker keeps the verse number inside its ornament on both platforms. */
@Composable
private fun AyahRosette(number: Int) {
    Box(Modifier.size((44f * LocalDensity.current.fontScale.coerceAtLeast(1f)).dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f - 1.dp.toPx()
            val outer = Path().apply {
                repeat(32) { index ->
                    val angle = index * (2.0 * kotlin.math.PI / 32.0) - kotlin.math.PI / 2
                    val r = radius * if (index % 4 == 0) 1f else 0.88f
                    val x = center.x + cos(angle).toFloat() * r
                    val y = center.y + sin(angle).toFloat() * r
                    if (index == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            drawPath(outer, MushafColors.header)
            drawPath(outer, MushafColors.ink, style = Stroke(0.8.dp.toPx()))
            drawCircle(MushafColors.ink.copy(alpha = 0.85f), radius * 0.73f, style = Stroke(0.65.dp.toPx()))
        }
        TfArabicOrnament(arabicIndic(number), sizeSp = 15f, color = MushafColors.ink, align = TextAlign.Center)
    }
}
