package com.example.tafakkurai.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.TfText

/** Stacked details keep long values readable at narrow widths and large text sizes. */
@Composable
fun TfInfoRow(label: String, value: String, modifier: Modifier = Modifier) {
    val c = LocalTf.current
    Column(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TfText(label, color = c.fg2, size = 12f)
        if (value.isNotBlank()) {
            TfText(value, color = c.fg, size = 14f, weight = FontWeight.SemiBold)
        }
    }
}
