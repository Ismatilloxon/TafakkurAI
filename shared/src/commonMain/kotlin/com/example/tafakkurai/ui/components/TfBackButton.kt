package com.example.tafakkurai.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.pressScale

/** Localized, accessible back control shared by full screens and the compact chat. */
@Composable
fun TfBackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val label = tr("common.back")
    val color = LocalTf.current.accent
    Row(
        modifier.widthIn(min = 64.dp).heightIn(min = 48.dp)
            .then(pressScale(onBack, 0.95f))
            .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = label }
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TfIcon("chevronLeft", size = 20, color = color)
        TfText(label, color = color, size = 16f)
    }
}
