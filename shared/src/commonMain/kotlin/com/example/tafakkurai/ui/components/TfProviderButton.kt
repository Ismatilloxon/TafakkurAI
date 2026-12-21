package com.example.tafakkurai.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfShapes
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.hairlineThickness
import com.example.tafakkurai.ui.tfPressable

/**
 * A sign-in button for an identity provider.
 *
 * The colours come from the provider, not from this app: Apple and Google both publish exact
 * marks and button treatments, and a theme accent applied to them would breach their guidelines.
 * So this is the one button here that takes its fill and label colour from the caller.
 *
 * Everything else follows the system — the button's height, radius, label role and press
 * behaviour are the same as any other large button, so a column of them reads as one control
 * group rather than as three borrowed widgets. The icon slot is a fixed width and is mirrored by
 * an equal spacer on the trailing side, which keeps the label optically centred as it grows with
 * Dynamic Type or a longer translation instead of drifting into the mark.
 */
@Composable
fun TfProviderButton(
    label: String,
    bg: Color,
    border: Color?,
    labelColor: Color,
    enabled: Boolean,
    leading: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(TfShapes.button)
            .background(bg)
            .then(
                if (border != null) Modifier.border(hairlineThickness, border, TfShapes.button)
                else Modifier,
            )
            .tfPressable(
                onClick = onClick,
                enabled = enabled,
                role = Role.Button,
                contentDescription = label,
            )
            .padding(horizontal = TfSpace.lg, vertical = TfSpace.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) { leading() }
        Spacer(Modifier.width(TfSpace.md))
        TfText(
            text = label,
            style = T.bodyEmphasized,
            color = labelColor,
            align = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(TfLayout.rowInset + TfSpace.lg))
    }
}
