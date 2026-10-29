package com.example.tafakkurai.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.screens.InsetCard
import com.example.tafakkurai.settings.presentation.SettingsUiState
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.Overline
import com.example.tafakkurai.ui.TfText

/** Shared account exit controls for Profile and Settings. */
@Composable
fun TfSignOutSection(
    state: SettingsUiState,
    onSignOut: () -> Unit,
    onDismissError: () -> Unit,
) {
    val c = LocalTf.current
    var confirmSignOut by remember { mutableStateOf(false) }

    if (state.signOutFailed) {
        InsetCard {
            TfText(tr("settings.signout.failed"), color = c.danger, size = 13f, lineHeight = 1.45f)
            TfSecondaryButton(
                label = tr("common.close"),
                onClick = onDismissError,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            )
        }
    }

    InsetCard {
        Overline(tr("settings.account.section"))
        if (state.signingOut) {
            TfPrimaryButton(
                label = tr("settings.signout.progress"),
                onClick = { onSignOut() },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                enabled = false,
                destructive = true,
            )
        } else {
            TfSettingsLinkRow(
                icon = "user",
                title = tr(if (com.example.tafakkurai.LocalOnlyMode.enabled) "ai.account.title" else "settings.signout.title"),
                detail = tr(if (com.example.tafakkurai.LocalOnlyMode.enabled) "ai.account.detail" else "settings.signout.detail"),
                onClick = { confirmSignOut = true },
                modifier = Modifier.padding(top = 4.dp),
                destructive = true,
            )
        }
    }

    if (confirmSignOut) {
        TfConfirmationDialog(
            title = tr(if (com.example.tafakkurai.LocalOnlyMode.enabled) "ai.account.confirm" else "settings.signout.confirm_title"),
            message = tr(if (com.example.tafakkurai.LocalOnlyMode.enabled) "ai.account.warning" else "settings.signout.confirm_message"),
            confirmLabel = tr(if (com.example.tafakkurai.LocalOnlyMode.enabled) "ai.account.title" else "settings.signout.confirm"),
            cancelLabel = tr("common.cancel"),
            onConfirm = {
                confirmSignOut = false
                onSignOut()
            },
            onCancel = { confirmSignOut = false },
            destructive = true,
        )
    }
}
