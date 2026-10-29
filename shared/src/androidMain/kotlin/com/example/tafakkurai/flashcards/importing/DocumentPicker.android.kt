package com.example.tafakkurai.flashcards.importing

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberDocumentPicker(kind: DocumentKind, onResult: (DocumentPickResult) -> Unit): () -> Unit {
    val context = LocalContext.current
    val latest = rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) {
            latest.value(DocumentPickResult.Cancelled)
            return@rememberLauncherForActivityResult
        }
        val resolver = context.contentResolver
        val (name, size) = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0).orEmpty() to c.getLong(1) else "" to -1L
            }
        }.getOrNull() ?: ("" to -1L)
        val result = when {
            size > MAX_IMPORT_BYTES -> DocumentPickResult.TooLarge(name)
            else -> runCatching { resolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
                ?.let { bytes ->
                    if (bytes.size > MAX_IMPORT_BYTES) DocumentPickResult.TooLarge(name)
                    else DocumentPickResult.Picked(name, bytes)
                } ?: DocumentPickResult.Failed
        }
        latest.value(result)
    }
    return {
        launcher.launch(
            when (kind) {
                DocumentKind.SPREADSHEET -> arrayOf(
                    "text/csv", "text/comma-separated-values", "text/tab-separated-values", "text/plain",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                )
                DocumentKind.PDF -> arrayOf("application/pdf")
                DocumentKind.IMAGE -> arrayOf("image/*")
            },
        )
    }
}
