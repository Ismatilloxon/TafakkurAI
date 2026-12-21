package com.example.tafakkurai.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.tfPressable

/**
 * The back control: a chevron and the word, in the accent, at the leading edge of a bar.
 *
 * It dims on press rather than shrinking — on this platform a bar button is a label, not an
 * object, and a label that recoils reads as a mis-tap. The whole control is one accessibility
 * node labelled "Back", and it keeps the platform's 44pt target even though the glyph is small.
 */
@Composable
fun TfBackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val label = tr("common.back")
    val color = LocalTf.current.accent
    Row(
        modifier
            .heightIn(min = TfLayout.touchTarget)
            .tfPressable(onClick = onBack, role = Role.Button, contentDescription = label)
            .padding(horizontal = TfSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TfIcon("chevronLeft", size = 19, color = color)
        Spacer(Modifier.width(TfSpace.xxs))
        TfText(label, T.body, color)
    }
}
