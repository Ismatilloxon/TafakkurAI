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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfSpace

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
        // A screen the app can open cold, so it names itself in the large-title role and is
        // announced as the heading rather than as one more line of text.
        TfText(
            tr("settings.deletion.recovery_title"),
            T.largeTitle,
            LocalTf.current.label,
            Modifier
                .padding(horizontal = TfLayout.screenMargin, vertical = TfSpace.md)
                .semantics { heading() },
        )
        TfAccountDeletionSection(state, viewModel::deleteAccount, viewModel::refreshDeletionReceipt) {
            viewModel.acknowledgeDeletion(onLoggedOut)
        }
        TfPublicLegalLinks(publicLinks)
    }
}
