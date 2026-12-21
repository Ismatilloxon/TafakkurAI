package com.example.tafakkurai.surfaces.presentation

import androidx.compose.runtime.*
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.surfaces.NativeSurfaceBridge
import com.example.tafakkurai.ui.components.TfSection
import com.example.tafakkurai.ui.components.TfToggleRow

/**
 * The one privacy choice shared by every native widget and Live Activity.
 *
 * A widget shows on a locked screen, so what it may reveal is a decision of its own rather than a
 * detail of the appearance settings; it gets its own group, and the explanation sits in the
 * footer where the platform puts the consequence of a switch.
 */
@Composable
fun NativeSurfacePrivacyCard() {
    var privateDetails by remember { mutableStateOf(NativeSurfaceBridge.showPrivateDetails()) }
    TfSection(
        header = tr("surfaces.title"),
        footer = tr("surfaces.privacy.detail"),
    ) {
        item {
            TfToggleRow(
                title = tr("surfaces.privacy.title"),
                checked = privateDetails,
                onCheckedChange = {
                    privateDetails = it
                    NativeSurfaceBridge.setPrivateDetails(it)
                },
            )
        }
    }
}
