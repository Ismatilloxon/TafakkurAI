package com.example.tafakkurai.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfActivityIndicator
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfShapes
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.TfStroke
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.tfPressable

// ─────────────────────────────────────────────────────────────────────────────
// Fields.
//
// One field component with the keyboard behaviour each kind of content needs,
// and one validation treatment used everywhere: the message sits directly under
// the field it belongs to, in the footnote role, and what the reader typed is
// never cleared because it failed a check.
//
// A field is presented one of two ways. [TfField] is the standalone form, for a
// composer or a sign-in screen. [TfFormField] is the grouped form, a row inside
// a [TfSection], which is where a settings-style form belongs.
// ─────────────────────────────────────────────────────────────────────────────

/**
 * What a field is for.
 *
 * The kind sets the keyboard, autocapitalisation, autocorrect and the return key together,
 * because getting one right and another wrong is what makes a form feel careless — an email
 * field that capitalises the first letter, a code field that offers a full alphabet.
 */
enum class TfFieldKind {
    Text,
    Sentence,
    Email,
    Password,
    Phone,
    /** A short numeric confirmation code. */
    Code,
    Number,
    Decimal,
    Currency,
    Search,
    /** Free-form writing: a journal entry, a reflection, a note. */
    Prose,
}

private val TfFieldKind.keyboardType: KeyboardType
    get() = when (this) {
        TfFieldKind.Email -> KeyboardType.Email
        TfFieldKind.Password -> KeyboardType.Password
        TfFieldKind.Phone -> KeyboardType.Phone
        TfFieldKind.Code, TfFieldKind.Number -> KeyboardType.Number
        TfFieldKind.Decimal, TfFieldKind.Currency -> KeyboardType.Decimal
        else -> KeyboardType.Text
    }

private val TfFieldKind.capitalization: KeyboardCapitalization
    get() = when (this) {
        TfFieldKind.Sentence, TfFieldKind.Prose -> KeyboardCapitalization.Sentences
        TfFieldKind.Text -> KeyboardCapitalization.Words
        else -> KeyboardCapitalization.None
    }

private val TfFieldKind.autoCorrect: Boolean
    get() = this == TfFieldKind.Sentence || this == TfFieldKind.Prose || this == TfFieldKind.Text

private val TfFieldKind.multiline: Boolean
    get() = this == TfFieldKind.Prose

/** The state a field is in. Only one can be true at a time, which is why this is an enum. */
enum class TfFieldState {
    Normal,
    /** A check is running — a code being verified, a name being looked up. */
    Validating,
    /** The value is wrong, and [TfField] shows why underneath. */
    Invalid,
    /** Shown, not editable. */
    ReadOnly,
    Disabled,
}

/**
 * A standalone field.
 *
 * @param label sits above the field. Omit it when the placeholder is enough on its own.
 * @param error the reason the value is wrong, shown under the field and announced to assistive
 *   technology. Supplying it puts the field in [TfFieldState.Invalid] whatever [state] says.
 * @param helper guidance shown under the field while it is valid — a format, a limit.
 */
@Composable
fun TfField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    kind: TfFieldKind = TfFieldKind.Text,
    state: TfFieldState = TfFieldState.Normal,
    error: String? = null,
    helper: String? = null,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: () -> Unit = {},
    leadingIcon: String? = null,
    showClear: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (kind.multiline) 10 else 1,
) {
    val c = LocalTf.current
    val resolved = if (error != null) TfFieldState.Invalid else state
    val editable = resolved != TfFieldState.Disabled && resolved != TfFieldState.ReadOnly
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    var revealed by remember { mutableStateOf(false) }

    val borderColor = when {
        resolved == TfFieldState.Invalid -> c.destructive
        focused -> c.accent
        else -> c.border
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TfSpace.xs)) {
        if (label != null) {
            TfText(label, T.footnote, c.labelSecondary, Modifier.padding(start = TfSpace.xs))
        }
        Row(
            Modifier
                .fillMaxWidth()
                .clip(TfShapes.button)
                .background(if (editable) c.fillSecondary else c.fill)
                .border(
                    width = if (focused || resolved == TfFieldState.Invalid) TfStroke.focus else androidx.compose.ui.unit.Dp.Hairline,
                    color = borderColor,
                    shape = TfShapes.button,
                )
                .defaultMinSize(minHeight = TfLayout.touchTarget)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = if (kind.multiline) Alignment.Top else Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TfSpace.sm),
        ) {
            if (leadingIcon != null) {
                TfIcon(leadingIcon, size = 17, color = c.labelTertiary)
            }
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    TfText(placeholder, T.body, c.placeholder, maxLines = 1)
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    enabled = editable,
                    readOnly = resolved == TfFieldState.ReadOnly,
                    singleLine = !kind.multiline,
                    minLines = minLines,
                    maxLines = maxLines,
                    interactionSource = interaction,
                    textStyle = (if (kind.multiline) T.readingBody else T.body)
                        .copy(color = if (editable) c.label else c.labelSecondary),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = kind.keyboardType,
                        imeAction = imeAction,
                        capitalization = kind.capitalization,
                        autoCorrectEnabled = kind.autoCorrect,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { onImeAction() },
                        onGo = { onImeAction() },
                        onSend = { onImeAction() },
                        onSearch = { onImeAction() },
                        onNext = { onImeAction() },
                    ),
                    visualTransformation = if (kind == TfFieldKind.Password && !revealed) {
                        PasswordVisualTransformation()
                    } else {
                        VisualTransformation.None
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { if (error != null) error(error) },
                )
            }
            TfFieldAccessory(
                kind = kind,
                state = resolved,
                hasValue = value.isNotEmpty(),
                revealed = revealed,
                showClear = showClear,
                onClear = { onValueChange("") },
                onToggleReveal = { revealed = !revealed },
            )
        }
        val message = error ?: helper
        if (message != null) {
            TfText(
                text = message,
                style = T.footnote,
                color = if (error != null) c.destructive else c.labelSecondary,
                modifier = Modifier.padding(start = TfSpace.xs),
            )
        }
    }
}

/**
 * The control at the trailing edge of a field.
 *
 * Password reveal, clear, and the indicator while a value is being checked — never two at once,
 * which is why this picks rather than stacking them.
 */
@Composable
private fun TfFieldAccessory(
    kind: TfFieldKind,
    state: TfFieldState,
    hasValue: Boolean,
    revealed: Boolean,
    showClear: Boolean,
    onClear: () -> Unit,
    onToggleReveal: () -> Unit,
) {
    val c = LocalTf.current
    when {
        state == TfFieldState.Validating -> TfActivityIndicator(size = 16)

        kind == TfFieldKind.Password && hasValue -> {
            val label = tr(if (revealed) "field.hide_password" else "field.show_password")
            Box(
                Modifier
                    .size(28.dp)
                    .tfPressable(onToggleReveal, contentDescription = label),
                contentAlignment = Alignment.Center,
            ) {
                TfIcon(if (revealed) "x" else "faceId", size = 17, color = c.labelTertiary)
            }
        }

        showClear && hasValue -> {
            val label = tr("field.clear")
            Box(
                Modifier
                    .size(28.dp)
                    .tfPressable(onClear, contentDescription = label),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(18.dp).clip(CircleShape).background(c.labelQuaternary),
                    contentAlignment = Alignment.Center,
                ) {
                    TfIcon("x", size = 11, color = c.surface)
                }
            }
        }
    }
}

/**
 * A field as a row inside a [TfSection]: label on the left, value on the right.
 *
 * This is how the platform sets a form. The field has no box of its own — the section already
 * provides the surface and the separators, and drawing a second outline inside a grouped row is
 * what made the old forms look like boxes inside boxes.
 *
 * @param transform shapes what the reader sees without changing what the field holds — phone
 *   grouping, a dial-code prefix. The stored value stays raw, so callers parse nothing back.
 */
@Composable
fun TfFormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    kind: TfFieldKind = TfFieldKind.Text,
    state: TfFieldState = TfFieldState.Normal,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: () -> Unit = {},
    transform: VisualTransformation? = null,
) {
    val c = LocalTf.current
    val editable = state != TfFieldState.Disabled && state != TfFieldState.ReadOnly
    Row(
        modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = TfLayout.rowHeight)
            .padding(horizontal = TfLayout.rowInset, vertical = TfSpace.md)
            .semantics(mergeDescendants = true) { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TfSpace.md),
    ) {
        TfText(label, T.body, c.label)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            if (value.isEmpty()) {
                TfText(placeholder, T.body, c.placeholder, align = androidx.compose.ui.text.style.TextAlign.End, maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = editable,
                readOnly = state == TfFieldState.ReadOnly,
                singleLine = true,
                textStyle = T.body.copy(
                    color = if (editable) c.label else c.labelSecondary,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                ),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(
                    keyboardType = kind.keyboardType,
                    imeAction = imeAction,
                    capitalization = kind.capitalization,
                    autoCorrectEnabled = kind.autoCorrect,
                ),
                keyboardActions = KeyboardActions(
                    onDone = { onImeAction() },
                    onNext = { onImeAction() },
                ),
                visualTransformation = when {
                    transform != null -> transform
                    kind == TfFieldKind.Password -> PasswordVisualTransformation()
                    else -> VisualTransformation.None
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (state == TfFieldState.Validating) TfActivityIndicator(size = 16)
    }
}

/**
 * A writing surface: journal entries, reflections, gratitude notes.
 *
 * No border and no fill. Long-form writing should look like a page, not like a form control, so
 * the only chrome is the placeholder and the reading face it is set in.
 */
@Composable
fun TfProseField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    minHeight: Dp = 140.dp,
    accessibilityLabel: String? = null,
) {
    val c = LocalTf.current
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = minHeight),
    ) {
        if (value.isEmpty()) {
            TfText(placeholder, T.readingBody, c.placeholder)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = T.readingBody.copy(color = c.label),
            cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Default,
                capitalization = KeyboardCapitalization.Sentences,
                autoCorrectEnabled = true,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .semantics { if (accessibilityLabel != null) contentDescription = accessibilityLabel },
        )
    }
}

/**
 * The previous field component, kept so existing screens keep compiling.
 *
 * Maps onto [TfField]. New code should state what the field is for with a [TfFieldKind] rather
 * than passing a [KeyboardType], so capitalisation and autocorrect come out right too.
 */
@Composable
fun TfTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    imeAction: ImeAction = ImeAction.Done,
    keyboardType: KeyboardType = KeyboardType.Text,
    obscured: Boolean = false,
    onImeAction: () -> Unit = {},
) {
    val kind = when {
        obscured -> TfFieldKind.Password
        !singleLine -> TfFieldKind.Prose
        keyboardType == KeyboardType.Email -> TfFieldKind.Email
        keyboardType == KeyboardType.Phone -> TfFieldKind.Phone
        keyboardType == KeyboardType.Number -> TfFieldKind.Number
        keyboardType == KeyboardType.Decimal -> TfFieldKind.Decimal
        else -> TfFieldKind.Sentence
    }
    TfField(
        value = value,
        onValueChange = onValueChange,
        placeholder = placeholder,
        modifier = modifier,
        kind = kind,
        imeAction = imeAction,
        onImeAction = onImeAction,
    )
}
