package com.example.tafakkurai.flashcards.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tafakkurai.flashcards.domain.DECK_COLOR_COUNT
import com.example.tafakkurai.flashcards.domain.DeckAppearance
import com.example.tafakkurai.flashcards.domain.MAX_DECK_NAME
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.BackBar
import com.example.tafakkurai.ui.Fonts
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.pressScale
import com.example.tafakkurai.ui.soft
import com.example.tafakkurai.ui.components.TfConfirmationDialog
import com.example.tafakkurai.ui.components.TfLoadingState
import com.example.tafakkurai.ui.components.TfPrimaryButton
import com.example.tafakkurai.ui.components.TfSecondaryButton
import com.example.tafakkurai.ui.components.TfTextField
import org.koin.mp.KoinPlatform.getKoin

// ── Card editor ──────────────────────────────────────────────────────────────

@Composable
fun CardEditorScreen(deckId: String, cardId: String?, sessionKey: Int, onDone: () -> Unit) {
    val vm: CardEditorViewModel = viewModel(key = "fc-card:$sessionKey:$deckId:${cardId ?: "new"}") {
        CardEditorViewModel(deckId, cardId, getKoin().get(), getKoin().getOrNull())
    }
    val s = vm.state
    LaunchedEffect(s.finished) { if (s.finished) onDone() }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val c = LocalTf.current
    Column(Modifier.fillMaxSize()) {
        BackBar(tr(if (s.isNew) "flashcards.card.new_title" else "flashcards.card.edit_title"), onDone)
        if (s.loading) {
            TfLoadingState(tr("flashcards.loading"))
            return@Column
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (s.isNew && s.addedCount > 0) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.green.soft(0.10f)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TfIcon("checkCircle", size = 16, color = c.green)
                    TfText(tr("flashcards.card.added_count", s.addedCount), color = c.fg, size = 14f)
                }
            }
            EditorField(
                label = tr("flashcards.card.front"), value = s.front, onChange = { vm.onEvent(CardEditorEvent.Front(it)) },
                placeholder = tr("flashcards.card.front_placeholder"),
                error = if (s.showErrors && s.frontMissing) tr("flashcards.card.front_missing") else null,
                multiline = true,
            )
            EditorField(
                label = tr("flashcards.card.back"), value = s.back, onChange = { vm.onEvent(CardEditorEvent.Back(it)) },
                placeholder = tr("flashcards.card.back_placeholder"),
                error = if (s.showErrors && s.backMissing) tr("flashcards.card.back_missing") else null,
                multiline = true,
            )
            EditorField(
                label = tr("flashcards.card.note"), value = s.note, onChange = { vm.onEvent(CardEditorEvent.Note(it)) },
                placeholder = tr("flashcards.card.note_placeholder"), optional = true, multiline = true,
            )
            EditorField(
                label = tr("flashcards.card.tags"), value = s.tags, onChange = { vm.onEvent(CardEditorEvent.Tags(it)) },
                placeholder = tr("flashcards.card.tags_placeholder"), optional = true,
                hint = tr("flashcards.card.tags_hint"),
            )
        }
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TfPrimaryButton(
                tr(if (s.isNew) "flashcards.card.save_next" else "common.save"),
                { vm.onEvent(CardEditorEvent.Save) }, Modifier.fillMaxWidth(),
            )
            if (s.isNew) {
                TfSecondaryButton(tr("common.done"), onDone, Modifier.fillMaxWidth())
            } else {
                TfSecondaryButton(tr("flashcards.card.delete"), { confirmDelete = true }, Modifier.fillMaxWidth())
            }
        }
    }
    if (confirmDelete) {
        TfConfirmationDialog(
            title = tr("flashcards.card.delete_title"),
            message = tr("flashcards.card.delete_message"),
            confirmLabel = tr("flashcards.card.delete"),
            cancelLabel = tr("common.cancel"),
            onConfirm = { confirmDelete = false; vm.onEvent(CardEditorEvent.Delete) },
            onCancel = { confirmDelete = false },
            destructive = true,
        )
    }
}

@Composable
private fun EditorField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    error: String? = null,
    optional: Boolean = false,
    multiline: Boolean = false,
    hint: String? = null,
    counter: String? = null,
) {
    val c = LocalTf.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TfText(label.uppercase(), color = c.fg3, size = 11f, weight = FontWeight.Medium, family = Fonts.mono, letterSpacing = 1.2f, modifier = Modifier.weight(1f))
            if (optional) TfText(tr("flashcards.field.optional"), color = c.fg4, size = 11f)
            counter?.let { TfText(it, color = c.fg4, size = 11f, family = Fonts.mono) }
        }
        TfTextField(
            value = value,
            onValueChange = onChange,
            placeholder = placeholder,
            singleLine = !multiline,
            imeAction = if (multiline) ImeAction.Default else ImeAction.Done,
            modifier = (if (multiline) Modifier.heightIn(min = 84.dp) else Modifier)
                .then(if (error != null) Modifier.border(1.dp, c.danger, RoundedCornerShape(12.dp)) else Modifier),
        )
        when {
            error != null -> TfText(error, color = c.danger, size = 12.5f)
            hint != null -> TfText(hint, color = c.fg4, size = 12f)
        }
    }
}

// ── Deck editor ──────────────────────────────────────────────────────────────

@Composable
fun DeckEditorScreen(
    subjectId: String,
    deckId: String?,
    sessionKey: Int,
    onBack: () -> Unit,
    onSaved: (deckId: String, created: Boolean) -> Unit,
) {
    val vm: DeckEditorViewModel = viewModel(key = "fc-deck-edit:$sessionKey:$subjectId:${deckId ?: "new"}") {
        DeckEditorViewModel(subjectId, deckId, getKoin().get(), getKoin().get(), getKoin().getOrNull())
    }
    val s = vm.state
    LaunchedEffect(s.savedDeckId) { s.savedDeckId?.let { onSaved(it, s.isNew) } }
    val c = LocalTf.current
    Column(Modifier.fillMaxSize()) {
        BackBar(tr(if (s.isNew) "flashcards.deck.new" else "flashcards.deck.edit"), onBack)
        if (s.loading) {
            TfLoadingState(tr("flashcards.loading"))
            return@Column
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            DeckPreview(s.name, s.description, s.colorIndex)
            EditorField(
                label = tr("flashcards.deck.name"), value = s.name, onChange = { vm.onEvent(DeckEditorEvent.Name(it)) },
                placeholder = tr("flashcards.deck.name_placeholder"),
                error = if (s.showErrors && s.nameMissing) tr("flashcards.deck.name_missing") else null,
                counter = if (s.name.length > MAX_DECK_NAME - 20) "${s.name.length}/$MAX_DECK_NAME" else null,
            )
            EditorField(
                label = tr("flashcards.deck.description"), value = s.description, onChange = { vm.onEvent(DeckEditorEvent.Description(it)) },
                placeholder = tr("flashcards.deck.description_placeholder"), optional = true, multiline = true,
                counter = "${s.description.length}/${DeckAppearance.MAX_DESCRIPTION}",
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TfText(tr("flashcards.deck.color").uppercase(), color = c.fg3, size = 11f, weight = FontWeight.Medium, family = Fonts.mono, letterSpacing = 1.2f)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(DECK_COLOR_COUNT) { i ->
                        val color = deckColor(i, c)
                        val chosen = i == s.colorIndex
                        val label = tr("flashcards.deck.color_option", i + 1)
                        Box(
                            Modifier.size(40.dp).clip(CircleShape)
                                .border(2.dp, if (chosen) c.fg else color.soft(0f), CircleShape)
                                .padding(4.dp).clip(CircleShape).background(color)
                                .then(pressScale({ vm.onEvent(DeckEditorEvent.Color(i)) }, 0.9f))
                                .semantics { role = Role.RadioButton; selected = chosen; contentDescription = label },
                            contentAlignment = Alignment.Center,
                        ) { if (chosen) TfIcon("check", size = 16, color = c.bg0) }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            TfPrimaryButton(
                tr(if (s.isNew) "flashcards.deck.create" else "common.save"),
                { vm.onEvent(DeckEditorEvent.Save) }, Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun DeckPreview(name: String, description: String, colorIndex: Int) {
    val c = LocalTf.current
    val color = deckColor(colorIndex, c)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.card)
            .border(1.dp, c.hair, RoundedCornerShape(18.dp)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(13.dp)).background(color.soft(0.16f)), contentAlignment = Alignment.Center) {
            TfIcon("bookOpen", size = 21, color = color)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TfText(name.ifBlank { tr("flashcards.deck.name_placeholder") }, color = if (name.isBlank()) c.fg3 else c.fg, size = 17f, weight = FontWeight.SemiBold, maxLines = 1)
            if (description.isNotBlank()) TfText(description, color = c.fg2, size = 13f, maxLines = 2)
        }
    }
}
