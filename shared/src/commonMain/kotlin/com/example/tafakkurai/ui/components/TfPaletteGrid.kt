package com.example.tafakkurai.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfColors
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfRadius
import com.example.tafakkurai.ui.TfShapes
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.TfStroke
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.TfThemes
import com.example.tafakkurai.ui.ThemeMetaList
import com.example.tafakkurai.ui.drawHairline
import com.example.tafakkurai.ui.hairlineThickness
import com.example.tafakkurai.ui.tfPressable

/**
 * The palettes available for one brightness [mode], two per row.
 *
 * Each tile is painted in its own palette, so choosing is a matter of looking rather than of
 * reading a name. The preview shows the construction the palette will actually be used in — a
 * grouped surface with two rows and a separator — instead of three coloured bars, because what
 * matters is how labels sit on a surface and how far the separator recedes, not which accents
 * exist.
 */
@Composable
fun TfPaletteGrid(mode: String, selected: String, onSelect: (String) -> Unit) {
    val themes = ThemeMetaList.filter { it.mode == mode }
    Column(verticalArrangement = Arrangement.spacedBy(TfSpace.md)) {
        themes.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TfSpace.md)) {
                row.forEach { meta ->
                    PaletteTile(
                        name = tr(meta.nameKey),
                        palette = TfThemes.getValue(meta.key),
                        selected = selected == meta.key,
                        onClick = { onSelect(meta.key) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PaletteTile(
    name: String,
    palette: TfColors,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val c = LocalTf.current
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .clip(shape)
            .background(palette.groupedBackground)
            .border(
                width = if (selected) TfStroke.focus else hairlineThickness,
                color = if (selected) c.accent else palette.separator,
                shape = shape,
            )
            .tfPressable(onClick, contentDescription = name)
            .semantics(mergeDescendants = true) {
                role = Role.RadioButton
                this.selected = selected
            }
            .padding(TfSpace.md),
        verticalArrangement = Arrangement.spacedBy(TfSpace.md),
    ) {
        PalettePreview(palette)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TfText(name, T.subheadlineEmphasized, palette.label, modifier = Modifier.weight(1f), maxLines = 1)
            if (selected) {
                TfIcon("check", size = 16, color = c.accent)
            }
        }
    }
}

/** Two rows on a grouped surface: the shape every list in the product takes. */
@Composable
private fun PalettePreview(p: TfColors) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(TfShapes.group)
            .background(p.surface),
    ) {
        PreviewRow(p, titleWidth = 0.62f, accent = true)
        Box(
            Modifier
                .fillMaxWidth()
                .padding(start = 34.dp)
                .height(hairlineThickness)
                .drawHairline(p.separator),
        )
        PreviewRow(p, titleWidth = 0.44f, accent = false)
    }
}

@Composable
private fun PreviewRow(p: TfColors, titleWidth: Float, accent: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .size(14.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (accent) p.accent else p.fill),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Bar(widthFraction = titleWidth, color = p.label.copy(alpha = 0.85f))
            Bar(widthFraction = titleWidth * 0.72f, color = p.labelTertiary)
        }
        if (accent) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(p.accent))
        }
    }
}

@Composable
private fun Bar(widthFraction: Float, color: androidx.compose.ui.graphics.Color, height: Dp = 5.dp) {
    Box(
        Modifier
            .fillMaxWidth(widthFraction)
            .height(height)
            .clip(RoundedCornerShape(TfRadius.control / 3))
            .background(color),
    )
}
