package com.example.tafakkurai

import androidx.compose.runtime.Composable

/**
 * Hands plain text to whatever the platform uses to pass it on — the iOS share sheet, the
 * Android chooser.
 *
 * Text only, and only text the reader is looking at. Sharing scripture is the one place this
 * product deliberately sends its content outward, so the payload is built in shared code
 * ([com.example.tafakkurai.scripture.presentation.shareTextFor]) where its wording and its
 * citation are covered by tests, and the platform layer only delivers it.
 */
@Composable
expect fun rememberTextSharer(): (String) -> Unit

/**
 * Copies plain text to the system clipboard.
 *
 * Separate from [rememberTextSharer] because copying stays on the device and sharing does not;
 * a reader who wants a verse in their notes should not have to open a share sheet to get it.
 */
@Composable
expect fun rememberTextCopier(): (String) -> Unit
