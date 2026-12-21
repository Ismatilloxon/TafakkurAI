package com.example.tafakkurai.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.settings.presentation.SettingsUiState
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfSpace

/**
 * Signing out, shared by Profile and Settings.
 *
 * Leaving the account is a destructive row in its own group, in the destructive tint, and it asks
 * before it acts. While the request is in flight the row states that in words rather than
 * disappearing, so a reader on a slow connection is not left wondering whether the tap registered.
 */
@Composable
fun TfSignOutSection(
    state: SettingsUiState,
    onSignOut: () -> Unit,
    onDismissError: () -> Unit,
) {
    var confirmSignOut by remember { mutableStateOf(false) }
    val localOnly = com.example.tafakkurai.LocalOnlyMode.enabled

    Column(Modifier.fillMaxWidth()) {
        if (state.signOutFailed) {
            TfInlineError(
                message = tr("settings.signout.failed"),
                modifier = Modifier.padding(
                    horizontal = TfLayout.screenMargin,
                    vertical = TfSpace.sm,
                ),
                retryLabel = tr("common.close"),
                onRetry = onDismissError,
            )
        }

        TfSection(
            header = tr("settings.account.section"),
            separatorInset = TfLayout.separatorInsetWithIcon,
        ) {
            item {
                if (state.signingOut) {
                    TfActionRow(
                        title = tr("settings.signout.progress"),
                        onClick = {},
                        destructive = true,
                        enabled = false,
                        icon = "user",
                    )
                } else {
                    TfSettingsLinkRow(
                        icon = "user",
                        title = tr(if (localOnly) "ai.account.title" else "settings.signout.title"),
                        detail = tr(if (localOnly) "ai.account.detail" else "settings.signout.detail"),
                        onClick = { confirmSignOut = true },
                        destructive = true,
                    )
                }
            }
        }
    }

    if (confirmSignOut) {
        TfConfirmationDialog(
            title = tr(if (localOnly) "ai.account.confirm" else "settings.signout.confirm_title"),
            message = tr(if (localOnly) "ai.account.warning" else "settings.signout.confirm_message"),
            confirmLabel = tr(if (localOnly) "ai.account.title" else "settings.signout.confirm"),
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
