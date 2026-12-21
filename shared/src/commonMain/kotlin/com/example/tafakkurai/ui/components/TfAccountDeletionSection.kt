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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.example.tafakkurai.i18n.LocalStrings
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.settings.domain.AccountDeletionState
import com.example.tafakkurai.settings.domain.AccountDeletionStatus
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.TfText

/**
 * Deleting the account, including the recovery screen a cold launch can land on.
 *
 * The group's footer carries the current state of the request in plain words, and it is a polite
 * live region so a reader using VoiceOver hears the state change without re-reading the screen.
 * The deletion itself is one destructive row that asks first; while a request is in flight or
 * waiting on a provider the row becomes the status, so there is never a moment where the only
 * thing on screen is a disabled control with no explanation.
 */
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

    Column(Modifier.fillMaxWidth()) {
        TfSection(
            header = tr("settings.deletion.title"),
            footer = tr(accountDeletionMessageKey(state)),
            separatorInset = TfLayout.separatorInsetWithIcon,
        ) {
            if (state.busy) {
                item {
                    TfActionRow(
                        title = tr("settings.deletion.progress"),
                        onClick = {},
                        enabled = false,
                        icon = "trash",
                    )
                }
            } else if (!state.storageUnavailable) {
                when {
                    receipt != null -> {
                        if (receipt.status == AccountDeletionStatus.PENDING_EXTERNAL_CLEANUP) {
                            item {
                                TfSettingsLinkRow(
                                    icon = "refresh",
                                    title = tr("settings.deletion.check_status"),
                                    onClick = onRefresh,
                                )
                            }
                        }
                        item {
                            TfActionRow(
                                title = tr("settings.deletion.acknowledge"),
                                onClick = onAcknowledge,
                                destructive = true,
                                icon = "check",
                            )
                        }
                    }
                    state.pendingRequest -> item {
                        TfActionRow(
                            title = tr("settings.deletion.retry"),
                            onClick = onRequest,
                            destructive = true,
                            icon = "trash",
                        )
                    }
                    else -> item {
                        TfSettingsLinkRow(
                            icon = "trash",
                            title = tr("settings.deletion.action"),
                            detail = tr("settings.deletion.detail"),
                            onClick = { confirm = true },
                            destructive = true,
                        )
                    }
                }
            }
        }

        // Details that belong to a request in progress, below the group: the request's own
        // identifier, the provider step that is still outstanding, and any failure.
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = TfLayout.screenMargin)
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            if (receipt != null) {
                TfText(
                    strings.format("settings.deletion.receipt", receipt.requestId),
                    T.footnote,
                    c.labelTertiary,
                    Modifier.padding(top = TfSpace.sm),
                )
                if (receipt.appleRevocationRequired) {
                    TfText(
                        tr("settings.deletion.apple_pending"),
                        T.footnote,
                        c.warning,
                        Modifier.padding(top = TfSpace.xs),
                    )
                }
                TfText(
                    tr("settings.deletion.acknowledge_detail"),
                    T.footnote,
                    c.labelTertiary,
                    Modifier.padding(top = TfSpace.xs),
                )
            }
            if (state.failed && !state.storageUnavailable) {
                TfInlineError(
                    message = tr("settings.deletion.failed"),
                    modifier = Modifier.padding(top = TfSpace.sm),
                )
            }
        }
    }

    if (confirm) {
        TfConfirmationDialog(
            title = tr("settings.deletion.confirm_title"),
            message = tr("settings.deletion.confirm_message"),
            confirmLabel = tr("settings.deletion.action"),
            cancelLabel = tr("common.cancel"),
            onConfirm = { confirm = false; onRequest() },
            onCancel = { confirm = false },
            destructive = true,
        )
    }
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
