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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.Fonts
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.RingGauge
import com.example.tafakkurai.ui.TfColors
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.TfThemes
import com.example.tafakkurai.ui.ThemeMetaList
import com.example.tafakkurai.ui.pressScale

/**
 * The palettes ("design systems") available for one brightness [mode], two per row.
 *
 * Each card is painted in its own palette so the pick is what-you-see. Shared by the
 * first-run theme step and Settings → Appearance.
 */
@Composable
fun TfPaletteGrid(mode: String, selected: String, onSelect: (String) -> Unit) {
    val themes = ThemeMetaList.filter { it.mode == mode }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        themes.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { meta ->
                    PaletteCard(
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
private fun PaletteCard(name: String, palette: TfColors, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val c = LocalTf.current
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.clip(shape)
            .background(palette.bg1)
            .border(if (selected) 2.dp else 0.5.dp, if (selected) c.accent else palette.line, shape)
            .then(pressScale(onClick, 0.97f))
            .semantics(mergeDescendants = true) {
                role = Role.RadioButton
                this.selected = selected
            }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PalettePreview(palette)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TfText(
                name, color = palette.fg, size = 15f, weight = FontWeight.SemiBold, family = Fonts.display,
                modifier = Modifier.weight(1f),
            )
            if (selected) Box(Modifier.size(22.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
                TfIcon("check", size = 13, color = Color.White)
            }
        }
    }
}

@Composable
private fun PalettePreview(col: TfColors) {
    Row(
        Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(12.dp)).background(col.card).padding(11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        RingGauge(0.7f, col.teal, col.card3, strokeWidth = 4f, size = 40) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(col.gold))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.fillMaxWidth(0.8f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(col.teal))
            Box(Modifier.fillMaxWidth(0.55f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(col.gold))
            Box(Modifier.fillMaxWidth(0.65f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(col.purple))
        }
    }
}
