package com.example.tafakkurai.surfaces.presentation

import androidx.compose.runtime.*
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.surfaces.NativeSurfaceBridge
import com.example.tafakkurai.ui.Overline
import com.example.tafakkurai.screens.InsetCard
import com.example.tafakkurai.ui.components.TfSettingsToggleRow

/** The one privacy choice shared by every native widget and Live Activity. */
@Composable
fun NativeSurfacePrivacyCard() {
    var privateDetails by remember { mutableStateOf(NativeSurfaceBridge.showPrivateDetails()) }
    InsetCard {
        Overline(tr("surfaces.title"))
        TfSettingsToggleRow(tr("surfaces.privacy.title"), tr("surfaces.privacy.detail"), privateDetails, {
            privateDetails = it
            NativeSurfaceBridge.setPrivateDetails(it)
        })
    }
}
