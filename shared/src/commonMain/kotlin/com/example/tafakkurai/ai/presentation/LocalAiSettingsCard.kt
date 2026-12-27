package com.example.tafakkurai.ai.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import com.example.tafakkurai.ai.data.describeLearning
import com.example.tafakkurai.ai.domain.OnDeviceModelStatus
import androidx.compose.ui.Modifier
import com.example.tafakkurai.i18n.LocalStrings
import com.example.tafakkurai.i18n.Strings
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
import com.example.tafakkurai.ui.components.TfStatusRow
import com.example.tafakkurai.ui.components.TfStatusTone
import com.example.tafakkurai.ui.components.TfToggleRow
import com.example.tafakkurai.ui.components.TfValueRow

/**
 * The on-device assistant's settings, as the platform states settings: what the assistant can do
 * right now, the two switches that govern it, what it has stored, and the actions that remove it.
 *
 * Three groups, read top to bottom in the order a reader needs them:
 *
 * 1. **State, then controls.** The model's availability used to be a grey footnote underneath the
 *    switches, which is where small print goes, not where a state goes — a reader could switch
 *    local AI on and never learn that only retrieval is working. It is now the group's first row,
 *    with a tinted glyph and a short verdict, read before the switches rather than after them.
 * 2. **Data and training.** Stored size is a figure, so it reads as one — a rounded unit at the
 *    trailing edge, with the sentence that qualifies it under the title instead of inside the
 *    value, where it was long enough to squeeze the title into a one-character column.
 * 3. **Removal.** Clearing memory and clearing the conversation sit apart, in the destructive
 *    tint, and both now confirm first: each one destroys work that cannot be recovered, and the
 *    personal model is the more expensive of the two to rebuild.
 *
 * Personalization depends on local AI being on, so its row is disabled while the first switch is
 * off rather than silently doing nothing.
 *
 * Every row of the first group carries a glyph tile, including the status row, so the three text
 * columns start on one line — a single tile among plain rows is what puts a group out of
 * alignment.
 */
@Composable
fun LocalAiSettingsCard(vm: LocalAiSettingsViewModel) {
    val state by vm.state.collectAsState()
    val c = LocalTf.current
    val strings = LocalStrings.current
    var clearChat by remember { mutableStateOf(false) }
    var clearMemory by remember { mutableStateOf(false) }
    LaunchedEffect(strings.language) { vm.refresh(strings.language.code) }

    val enabled = state.preferences.enabled

    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(TfLayout.sectionGap),
    ) {
        TfSection(
            header = tr("ai.settings.title"),
            separatorInset = TfLayout.separatorInsetWithIcon,
        ) {
            item {
                TfStatusRow(
                    title = tr(state.modelStatus.stateKey),
                    detail = tr("ai.model.${state.modelStatus.name.lowercase()}"),
                    tone = state.modelStatus.tone,
                    icon = state.modelStatus.glyph,
                )
            }
            item {
                TfToggleRow(
                    title = tr("ai.enabled.title"),
                    checked = enabled,
                    onCheckedChange = vm::setEnabled,
                    detail = tr("ai.private"),
                    icon = "shieldCheck",
                )
            }
            item {
                TfToggleRow(
                    title = tr("ai.personalization.title"),
                    checked = state.preferences.personalization,
                    onCheckedChange = vm::setPersonalization,
                    detail = tr("ai.personalization.detail"),
                    enabled = enabled,
                    icon = "graduationCap",
                )
            }
        }

        Column(Modifier.fillMaxWidth()) {
            TfSection(
                header = tr("ai.storage.section"),
                footer = tr("ai.training.detail"),
            ) {
                item {
                    TfValueRow(
                        title = tr("ai.storage.title"),
                        detail = tr("ai.storage.detail"),
                        value = formatStoredBytes(state.storedBytes, strings),
                    )
                }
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
                            enabled = enabled && state.preferences.personalization,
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
                    Modifier.padding(
                        start = TfLayout.screenMargin + TfLayout.rowInset,
                        end = TfLayout.screenMargin + TfLayout.rowInset,
                        top = TfSpace.sm,
                    ),
                )
            }
            state.errorKey?.let { key ->
                TfInlineError(
                    message = tr(key),
                    modifier = Modifier.padding(
                        horizontal = TfLayout.screenMargin,
                        vertical = TfSpace.sm,
                    ),
                )
            }
        }

        TfSection(footer = tr("ai.quran.note")) {
            item {
                TfActionRow(
                    title = tr("ai.memory.clear"),
                    onClick = { clearMemory = true },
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

    if (clearMemory) TfConfirmationDialog(
        title = tr("ai.memory.clear"),
        message = tr("ai.memory.clear_detail"),
        confirmLabel = tr("ai.clear.confirm"),
        cancelLabel = tr("common.cancel"),
        onConfirm = { vm.clearMemory(); clearMemory = false },
        onCancel = { clearMemory = false },
        destructive = true,
    )

    if (clearChat) TfConfirmationDialog(
        title = tr("ai.chat.clear"),
        message = tr("ai.chat.clear_detail"),
        confirmLabel = tr("ai.clear.confirm"),
        cancelLabel = tr("common.cancel"),
        onConfirm = { vm.clearChat(); clearChat = false },
        onCancel = { clearChat = false },
        destructive = true,
    )
}

/**
 * The short verdict above the model's own sentence: ready, retrieval only, or not working.
 *
 * Seven statuses, three things a reader can do about them — so the row says which of the three
 * this is, and leaves the specific reason to the sentence underneath.
 */
private val OnDeviceModelStatus.stateKey: String
    get() = when (this) {
        OnDeviceModelStatus.READY -> "ai.model.state.ready"
        OnDeviceModelStatus.MODEL_INVALID,
        OnDeviceModelStatus.REQUEST_TOO_LARGE,
        OnDeviceModelStatus.FAILED,
        -> "ai.model.state.unavailable"
        else -> "ai.model.state.search"
    }

private val OnDeviceModelStatus.tone: TfStatusTone
    get() = when (this) {
        OnDeviceModelStatus.READY -> TfStatusTone.Positive
        OnDeviceModelStatus.MODEL_INVALID,
        OnDeviceModelStatus.REQUEST_TOO_LARGE,
        OnDeviceModelStatus.FAILED,
        -> TfStatusTone.Caution
        else -> TfStatusTone.Neutral
    }

private val OnDeviceModelStatus.glyph: String
    get() = when (tone) {
        TfStatusTone.Positive -> "sparkles"
        TfStatusTone.Caution -> "x"
        TfStatusTone.Neutral -> "search"
    }

/**
 * Stored size as a reader states it, not as the file system counts it.
 *
 * Rounded to a whole unit, because a decimal separator differs between these four languages and
 * no decision on this screen turns on the last hundred bytes.
 */
internal fun formatStoredBytes(bytes: Long, strings: Strings): String = when {
    bytes < 1_024 -> strings.format("ai.storage.bytes", bytes.coerceAtLeast(0))
    bytes < 1_048_576 -> strings.format("ai.storage.kilobytes", (bytes + 512) / 1_024)
    else -> strings.format("ai.storage.megabytes", (bytes + 524_288) / 1_048_576)
}
