package com.example.tafakkurai.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.tafakkurai.ui.LocalTf

// ─────────────────────────────────────────────────────────────────────────────
// The settings rows the product already uses, now expressed in terms of the
// grouped-list system in TfList.kt.
//
// They are kept as named wrappers so existing settings and preference screens
// render the new rows without being rewritten first. Each one is a thin mapping
// onto the typed row it corresponds to; new code should use that row directly,
// inside a TfSection, so the group's shared surface and separators come with it.
// ─────────────────────────────────────────────────────────────────────────────

/** @see TfToggleRow */
@Composable
fun TfSettingsToggleRow(
    title: String,
    detail: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    TfToggleRow(
        title = title,
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        detail = detail.takeIf { it.isNotBlank() },
    )
}

/** @see TfNavigationRow */
@Composable
fun TfSettingsLinkRow(
    icon: String,
    title: String,
    detail: String? = null,
    value: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
) {
    val c = LocalTf.current
    if (destructive) {
        TfActionRow(title = title, onClick = onClick, modifier = modifier, destructive = true, icon = icon)
    } else {
        TfNavigationRow(
            title = title,
            onClick = onClick,
            modifier = modifier,
            detail = detail?.takeIf { it.isNotBlank() },
            value = value,
            icon = icon,
            iconTint = c.accent,
        )
    }
}

/** @see TfChoiceRow */
@Composable
fun TfSettingsChoiceRow(
    title: String,
    detail: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    TfChoiceRow(
        title = title,
        selected = selected,
        onClick = onClick,
        detail = detail.takeIf { it.isNotBlank() },
    )
}
