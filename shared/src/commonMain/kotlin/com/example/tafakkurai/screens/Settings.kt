package com.example.tafakkurai.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.example.tafakkurai.LocalOnlyMode
import com.example.tafakkurai.Tweaks
import com.example.tafakkurai.i18n.Language
import com.example.tafakkurai.i18n.LanguageStore
import com.example.tafakkurai.i18n.LocalStrings
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.settings.domain.SettingsSyncStatus
import com.example.tafakkurai.settings.presentation.SettingsViewModel
import com.example.tafakkurai.ui.AppearanceMode
import com.example.tafakkurai.ui.BackBar
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.components.TfAccountDeletionSection
import com.example.tafakkurai.ui.components.TfButtonSize
import com.example.tafakkurai.ui.components.TfChoiceRow
import com.example.tafakkurai.ui.components.TfCustomRow
import com.example.tafakkurai.ui.components.TfNavigationRow
import com.example.tafakkurai.ui.components.TfPlainButton
import com.example.tafakkurai.ui.components.TfPublicLegalLinks
import com.example.tafakkurai.ui.components.TfSection
import com.example.tafakkurai.ui.components.TfSignOutSection

/**
 * Settings.
 *
 * Laid out the way an iPhone owner expects to find it: grouped sections with sentence-case
 * headers, the current value of each setting shown on its own row, and explanations in section
 * footers rather than as a second line under every title. Appearance has its own screen, so this
 * row reports what it is set to and leads there.
 */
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
    val localOnly = LocalOnlyMode.enabled

    if (deletion.pendingRequest) {
        com.example.tafakkurai.settings.presentation.SettingsDeletionRecoveryScreen(viewModel, onLoggedOut, publicLinks)
        return
    }

    Column(Modifier.fillMaxSize()) {
        BackBar(tr("settings.title"), onBack)
        ScrollBody(gap = TfLayout.sectionGap.value.toInt()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TfLayout.screenMargin),
                verticalArrangement = Arrangement.spacedBy(TfSpace.xs),
            ) {
                TfText(tr("settings.heading"), T.title1, c.label)
                TfText(
                    text = tr(if (localOnly) "ai.settings.subtitle" else "settings.subtitle"),
                    style = T.subheadline,
                    color = c.labelSecondary,
                )
            }

            com.example.tafakkurai.ai.presentation.LocalAiSettingsCard(aiSettings)

            com.example.tafakkurai.surfaces.presentation.NativeSurfacePrivacyCard()

            com.example.tafakkurai.surfaces.presentation.NativeSurfaceHijriCard()

            TfSection(
                header = tr("settings.interface.section"),
                separatorInset = TfLayout.separatorInsetWithIcon,
            ) {
                item {
                    TfNavigationRow(
                        title = tr("settings.appearance"),
                        icon = "sliders",
                        value = tr(
                            when (tweaks.mode) {
                                AppearanceMode.LIGHT -> "appearance.light"
                                AppearanceMode.DARK -> "appearance.dark"
                                else -> "appearance.system"
                            },
                        ),
                        onClick = onOpenAppearance,
                    )
                }
            }

            TfSection(header = tr("settings.language")) {
                items(Language.entries.toList()) { language ->
                    TfChoiceRow(
                        title = language.nativeName,
                        detail = tr(language.detailKey),
                        selected = language == languages.current,
                        onClick = { languages.choose(language) },
                    )
                }
            }

            if (!localOnly) {
                TfSection(
                    header = tr("settings.sync.section"),
                    footer = tr("settings.sync.detail"),
                ) {
                    item {
                        TfCustomRow(minHeight = TfLayout.rowHeightSubtitle) {
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(TfSpace.xxs),
                            ) {
                                TfText(tr("settings.sync.title"), T.body, c.label)
                                TfText(syncStatusText(sync), T.footnote, syncStatusColor(sync))
                            }
                            TfPlainButton(
                                label = tr(
                                    if (sync is SettingsSyncStatus.Syncing) "settings.sync.syncing" else "settings.sync.now",
                                ),
                                onClick = viewModel::syncNow,
                                enabled = sync !is SettingsSyncStatus.Syncing,
                                size = TfButtonSize.Small,
                            )
                        }
                    }
                }
            }

            TfSignOutSection(
                state = state,
                onSignOut = { viewModel.signOut(onLoggedOut) },
                onDismissError = viewModel::dismissSignOutError,
            )

            if (!localOnly) {
                TfAccountDeletionSection(
                    deletion, viewModel::deleteAccount, viewModel::refreshDeletionReceipt,
                    onAcknowledge = { viewModel.acknowledgeDeletion(onLoggedOut) },
                )
            }

            TfPublicLegalLinks(publicLinks)

            PrivacyFooter(tr(if (localOnly) "ai.settings.footer" else "settings.privacy.footer"))
        }
    }
}

/** Reads the sync state as a sentence rather than as a status code. */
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

/**
 * Colour is a second signal here, never the only one: the sentence above already says what
 * happened, so a reader who cannot distinguish the tints loses nothing.
 */
@Composable
private fun syncStatusColor(status: SettingsSyncStatus) = when (status) {
    is SettingsSyncStatus.Failed -> LocalTf.current.warning
    is SettingsSyncStatus.Synced -> LocalTf.current.success
    else -> LocalTf.current.labelSecondary
}
