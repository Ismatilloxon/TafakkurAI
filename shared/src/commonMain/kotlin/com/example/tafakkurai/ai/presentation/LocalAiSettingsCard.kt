package com.example.tafakkurai.ai.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.ai.data.describeLearning
import com.example.tafakkurai.i18n.LocalStrings
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.screens.InsetCard
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.Overline
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.components.TfSettingsToggleRow
import com.example.tafakkurai.ui.components.TfConfirmationDialog
import com.example.tafakkurai.ui.components.TfPrimaryButton
import com.example.tafakkurai.ui.components.TfSecondaryButton

@Composable
fun LocalAiSettingsCard(vm: LocalAiSettingsViewModel) {
    val state by vm.state.collectAsState()
    val strings = LocalStrings.current
    var clearChat by remember { mutableStateOf(false) }
    LaunchedEffect(strings.language) { vm.refresh(strings.language.code) }
    InsetCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Overline(tr("ai.settings.title"), LocalTf.current.accent)
            TfSettingsToggleRow(tr("ai.enabled.title"), tr("ai.private"), state.preferences.enabled, vm::setEnabled)
            TfSettingsToggleRow(tr("ai.personalization.title"), tr("ai.personalization.detail"), state.preferences.personalization, vm::setPersonalization)
            TfText(tr("ai.model.${state.modelStatus.name.lowercase()}"), color = LocalTf.current.fg2, size = 13f)
            TfText(tr("ai.storage", state.storedBytes), color = LocalTf.current.fg3, size = 12f)
            TfText(tr("ai.training.detail"), color = LocalTf.current.fg2, size = 12f)
            if (state.training) {
                TfSecondaryButton(tr("ai.training.cancel"), vm::cancelTraining)
            } else {
                TfPrimaryButton(tr("ai.training.start"), vm::train, Modifier.fillMaxWidth(),
                    enabled = state.preferences.enabled && state.preferences.personalization)
            }
            state.learning?.let { TfText(describeLearning(it, strings), color = LocalTf.current.fg2, size = 12f) }
            state.errorKey?.let { TfText(tr(it), color = LocalTf.current.warn, size = 12f) }
            TfSecondaryButton(tr("ai.memory.clear"), vm::clearMemory)
            TfSecondaryButton(tr("ai.chat.clear"), { clearChat = true })
            TfText(tr("ai.quran.note"), color = LocalTf.current.fg3, size = 12f)
        }
    }
    if (clearChat) TfConfirmationDialog(
        title = tr("ai.chat.clear"),
        message = tr("ai.chat.clear_detail"),
        confirmLabel = tr("ai.chat.clear"),
        cancelLabel = tr("common.cancel"),
        onConfirm = { vm.clearChat(); clearChat = false },
        onCancel = { clearChat = false },
        destructive = true,
    )
}
