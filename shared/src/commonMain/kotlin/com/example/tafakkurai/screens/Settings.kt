package com.example.tafakkurai.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.Tweaks
import com.example.tafakkurai.i18n.Language
import com.example.tafakkurai.i18n.LanguageStore
import com.example.tafakkurai.i18n.LocalStrings
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.settings.domain.SettingsSyncStatus
import com.example.tafakkurai.settings.presentation.SettingsViewModel
import com.example.tafakkurai.ui.BackBar
import com.example.tafakkurai.ui.Fonts
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.Overline
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.components.TfSignOutSection
import com.example.tafakkurai.ui.components.TfPrimaryButton
import com.example.tafakkurai.ui.components.TfSecondaryButton
import com.example.tafakkurai.ui.components.TfSettingsChoiceRow
import com.example.tafakkurai.ui.components.TfSettingsLinkRow
import com.example.tafakkurai.ui.components.TfSettingsToggleRow

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    languages: LanguageStore,
    tweaks: Tweaks,
    onBack: () -> Unit,
    onOpenAppearance: () -> Unit,
    onLoggedOut: () -> Unit,
    aiSettings: com.example.tafakkurai.ai.presentation.LocalAiSettingsViewModel,
    publicLinks: com.example.tafakkurai.settings.domain.SettingsPublicLinks = com.example.tafakkurai.settings.domain.SettingsPublicLinks(),
) {
    val c = LocalTf.current
    val state = viewModel.state
    val sync by viewModel.syncStatus.collectAsState()
    val deletion by viewModel.deletionState.collectAsState()

    if (deletion.pendingRequest) {
        com.example.tafakkurai.settings.presentation.SettingsDeletionRecoveryScreen(viewModel, onLoggedOut, publicLinks)
        return
    }

    Column(Modifier.fillMaxSize()) {
        BackBar(tr("settings.title"), onBack)
        ScrollBody {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TfText(
                    tr("settings.heading"),
                    color = c.fg,
                    size = 26f,
                    weight = FontWeight.Bold,
                    family = Fonts.display,
                )
                TfText(tr(if (com.example.tafakkurai.LocalOnlyMode.enabled) "ai.settings.subtitle" else "settings.subtitle"), color = c.fg2, size = 13.5f, lineHeight = 1.5f)
            }

            com.example.tafakkurai.ai.presentation.LocalAiSettingsCard(aiSettings)

            com.example.tafakkurai.surfaces.presentation.NativeSurfacePrivacyCard()

            InsetCard {
                Overline(tr("settings.interface.section"))
                TfSettingsLinkRow(
                    icon = "sliders",
                    title = tr("settings.appearance"),
                    detail = tr("settings.appearance_detail"),
                    value = tr(
                        when (tweaks.mode) {
                            com.example.tafakkurai.ui.AppearanceMode.LIGHT -> "appearance.light"
                            com.example.tafakkurai.ui.AppearanceMode.DARK -> "appearance.dark"
                            else -> "appearance.system"
                        },
                    ),
                    onClick = onOpenAppearance,
                    modifier = Modifier.padding(top = 4.dp),
                )
                TfText(
                    tr("settings.language"),
                    color = c.fg,
                    size = 14.5f,
                    weight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                )
                Language.entries.forEach { language ->
                    TfSettingsChoiceRow(
                        title = language.nativeName,
                        detail = tr(language.detailKey),
                        selected = language == languages.current,
                        onClick = { languages.choose(language) },
                    )
                }
            }

            if (!com.example.tafakkurai.LocalOnlyMode.enabled) InsetCard {
                Overline(tr("settings.sync.section"), c.teal)
                Row(
                    Modifier.fillMaxWidth().padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        TfText(tr("settings.sync.title"), color = c.fg, size = 14.5f, weight = FontWeight.Medium)
                        TfText(syncStatusText(sync), color = syncStatusColor(sync), size = 11.5f, lineHeight = 1.4f)
                    }
                    if (sync is SettingsSyncStatus.Syncing) {
                        TfPrimaryButton(
                            label = tr("settings.sync.syncing"),
                            onClick = viewModel::syncNow,
                            enabled = false,
                        )
                    } else {
                        TfSecondaryButton(
                            label = tr("settings.sync.now"),
                            onClick = viewModel::syncNow,
                        )
                    }
                }
                TfText(
                    tr("settings.sync.detail"),
                    color = c.fg3,
                    size = 11.5f,
                    lineHeight = 1.45f,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

            TfSignOutSection(
                state = state,
                onSignOut = { viewModel.signOut(onLoggedOut) },
                onDismissError = viewModel::dismissSignOutError,
            )

            if (!com.example.tafakkurai.LocalOnlyMode.enabled) com.example.tafakkurai.ui.components.TfAccountDeletionSection(
                deletion, viewModel::deleteAccount, viewModel::refreshDeletionReceipt,
                onAcknowledge = { viewModel.acknowledgeDeletion(onLoggedOut) },
            )
            com.example.tafakkurai.ui.components.TfPublicLegalLinks(publicLinks)

            PrivacyFooter(tr(if (com.example.tafakkurai.LocalOnlyMode.enabled) "ai.settings.footer" else "settings.privacy.footer"))
        }
    }

}

@Composable
private fun syncStatusText(status: SettingsSyncStatus): String {
    val strings = LocalStrings.current
    return when (status) {
        is SettingsSyncStatus.Idle -> if (status.pending == 0L) {
            strings["settings.sync.ready"]
        } else {
            strings.format("settings.sync.pending", status.pending)
        }
        is SettingsSyncStatus.Syncing -> strings.format("settings.sync.in_progress", status.pending)
        is SettingsSyncStatus.Synced -> if (status.pending == 0L) {
            strings.format("settings.sync.complete", status.pushed, status.pulled)
        } else {
            strings.format("settings.sync.complete_pending", status.pushed, status.pulled, status.pending)
        }
        is SettingsSyncStatus.Failed -> strings.format("settings.sync.failed", status.pending)
        SettingsSyncStatus.SignedOut -> strings["settings.sync.signed_out"]
    }
}

@Composable
private fun syncStatusColor(status: SettingsSyncStatus) = when (status) {
    is SettingsSyncStatus.Failed -> LocalTf.current.warn
    is SettingsSyncStatus.Synced -> LocalTf.current.green
    else -> LocalTf.current.fg3
}
