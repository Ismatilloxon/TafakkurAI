package com.example.tafakkurai.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.LocalStrings
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.screens.InsetCard
import com.example.tafakkurai.settings.domain.AccountDeletionState
import com.example.tafakkurai.settings.domain.AccountDeletionStatus
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.Overline
import com.example.tafakkurai.ui.TfText

/** Shared destructive flow, including the app-level recovery screen after a cold launch. */
@Composable
fun TfAccountDeletionSection(
    state: AccountDeletionState,
    onRequest: () -> Unit,
    onRefresh: () -> Unit,
    onAcknowledge: () -> Unit,
) {
    val c = LocalTf.current
    val strings = LocalStrings.current
    var confirm by remember { mutableStateOf(false) }
    val receipt = state.receipt

    InsetCard {
        Overline(tr("settings.deletion.title"), c.danger)
        TfText(
            tr(accountDeletionMessageKey(state)), color = c.fg2, size = 13.5f, lineHeight = 1.5f,
            modifier = Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (receipt != null) {
            TfText(strings.format("settings.deletion.receipt", receipt.requestId), color = c.fg3, size = 12f,
                modifier = Modifier.padding(top = 8.dp))
            if (receipt.appleRevocationRequired) TfText(
                tr("settings.deletion.apple_pending"), color = c.warn, size = 13f, lineHeight = 1.45f,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (state.failed && !state.storageUnavailable) TfText(
            tr("settings.deletion.failed"), color = c.danger, size = 13f, lineHeight = 1.45f,
            modifier = Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (state.busy) {
            TfPrimaryButton(tr("settings.deletion.progress"), onRequest, Modifier.fillMaxWidth().padding(top = 12.dp), enabled = false)
        } else if (!state.storageUnavailable) {
            when {
                receipt != null -> {
                    if (receipt.status == AccountDeletionStatus.PENDING_EXTERNAL_CLEANUP) TfSecondaryButton(
                        tr("settings.deletion.check_status"), onRefresh, Modifier.fillMaxWidth().padding(top = 12.dp),
                    )
                    TfPrimaryButton(
                        tr("settings.deletion.acknowledge"), onAcknowledge,
                        Modifier.fillMaxWidth().padding(top = 12.dp), destructive = true,
                    )
                    TfText(tr("settings.deletion.acknowledge_detail"), color = c.fg3, size = 12f, lineHeight = 1.4f,
                        modifier = Modifier.padding(top = 8.dp))
                }
                state.pendingRequest -> TfPrimaryButton(
                    tr("settings.deletion.retry"), onRequest, Modifier.fillMaxWidth().padding(top = 12.dp), destructive = true,
                )
                else -> TfSettingsLinkRow(
                    icon = "trash", title = tr("settings.deletion.action"), detail = tr("settings.deletion.detail"),
                    onClick = { confirm = true }, modifier = Modifier.padding(top = 4.dp), destructive = true,
                )
            }
        }
    }

    if (confirm) TfConfirmationDialog(
        title = tr("settings.deletion.confirm_title"),
        message = tr("settings.deletion.confirm_message"),
        confirmLabel = tr("settings.deletion.action"), cancelLabel = tr("common.cancel"),
        onConfirm = { confirm = false; onRequest() }, onCancel = { confirm = false }, destructive = true,
    )
}

/** Central copy selection prevents pending provider cleanup from looking like complete erasure. */
fun accountDeletionMessageKey(state: AccountDeletionState): String = when {
    state.storageUnavailable -> "settings.deletion.storage_unavailable"
    state.receipt?.status == AccountDeletionStatus.PENDING_EXTERNAL_CLEANUP -> "settings.deletion.pending"
    state.receipt?.status == AccountDeletionStatus.DELETED -> "settings.deletion.deleted"
    state.cancelled -> "settings.deletion.cancelled"
    state.pendingRequest -> "settings.deletion.awaiting"
    else -> "settings.deletion.detail"
}
