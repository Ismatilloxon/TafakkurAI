package com.example.tafakkurai.ai.presentation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.example.tafakkurai.ai.data.describeLearning
import com.example.tafakkurai.i18n.LocalStrings
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.components.TfActionRow
import com.example.tafakkurai.ui.components.TfConfirmationDialog
import com.example.tafakkurai.ui.components.TfInlineError
import com.example.tafakkurai.ui.components.TfSection
import com.example.tafakkurai.ui.components.TfToggleRow
import com.example.tafakkurai.ui.components.TfValueRow

/**
 * The on-device assistant's settings, as the platform states settings: two switches, what the
 * model currently is, what it has stored, and the actions that remove it.
 *
 * The group's footer carries the model's status and what training does, because that is the
 * explanation the switches need and a reader should not have to infer it from a button. Clearing
 * memory and clearing the conversation sit in their own group in the destructive tint — they are
 * the irreversible half of this screen and should not be mistaken for another preference.
 */
@Composable
fun LocalAiSettingsCard(vm: LocalAiSettingsViewModel) {
    val state by vm.state.collectAsState()
    val c = LocalTf.current
    val strings = LocalStrings.current
    var clearChat by remember { mutableStateOf(false) }
    LaunchedEffect(strings.language) { vm.refresh(strings.language.code) }

    Column(Modifier.fillMaxWidth()) {
        TfSection(
            header = tr("ai.settings.title"),
            footer = tr("ai.model.${state.modelStatus.name.lowercase()}"),
        ) {
            item {
                TfToggleRow(
                    title = tr("ai.enabled.title"),
                    checked = state.preferences.enabled,
                    onCheckedChange = vm::setEnabled,
                    detail = tr("ai.private"),
                )
            }
            item {
                TfToggleRow(
                    title = tr("ai.personalization.title"),
                    checked = state.preferences.personalization,
                    onCheckedChange = vm::setPersonalization,
                    detail = tr("ai.personalization.detail"),
                )
            }
        }

        TfSection(footer = tr("ai.training.detail")) {
            item { TfValueRow(title = tr("ai.storage.title"), value = tr("ai.storage", state.storedBytes)) }
            item {
                if (state.training) {
                    TfActionRow(
                        title = tr("ai.training.cancel"),
                        onClick = vm::cancelTraining,
                        icon = "x",
                    )
                } else {
                    TfActionRow(
                        title = tr("ai.training.start"),
                        onClick = vm::train,
                        enabled = state.preferences.enabled && state.preferences.personalization,
                        icon = "brain",
                    )
                }
            }
        }

        state.learning?.let { learning ->
            TfText(
                describeLearning(learning, strings),
                T.footnote,
                c.labelSecondary,
                Modifier.padding(horizontal = TfLayout.screenMargin, vertical = TfSpace.xs),
            )
        }
        state.errorKey?.let { key ->
            TfInlineError(
                message = tr(key),
                modifier = Modifier.padding(horizontal = TfLayout.screenMargin, vertical = TfSpace.xs),
            )
        }

        TfSection(footer = tr("ai.quran.note")) {
            item {
                TfActionRow(
                    title = tr("ai.memory.clear"),
                    onClick = vm::clearMemory,
                    destructive = true,
                    icon = "trash",
                )
            }
            item {
                TfActionRow(
                    title = tr("ai.chat.clear"),
                    onClick = { clearChat = true },
                    destructive = true,
                    icon = "messageCircle",
                )
            }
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
