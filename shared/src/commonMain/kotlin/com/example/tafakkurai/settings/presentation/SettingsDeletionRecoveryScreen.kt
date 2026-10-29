package com.example.tafakkurai.settings.presentation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.settings.domain.SettingsPublicLinks
import com.example.tafakkurai.ui.components.TfAccountDeletionSection
import com.example.tafakkurai.ui.components.TfPublicLegalLinks
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.LocalTf

/** App-level destination while any persisted deletion attempt awaits acknowledgement. */
@Composable
fun SettingsDeletionRecoveryScreen(
    viewModel: SettingsViewModel,
    onLoggedOut: () -> Unit,
    publicLinks: SettingsPublicLinks = SettingsPublicLinks(),
) {
    val state by viewModel.deletionState.collectAsState()
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)
            .verticalScroll(rememberScrollState()).padding(vertical = 24.dp),
    ) {
        TfText(tr("settings.deletion.recovery_title"), color = LocalTf.current.fg, size = 24f,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
        TfAccountDeletionSection(state, viewModel::deleteAccount, viewModel::refreshDeletionReceipt) {
            viewModel.acknowledgeDeletion(onLoggedOut)
        }
        TfPublicLegalLinks(publicLinks)
    }
}
