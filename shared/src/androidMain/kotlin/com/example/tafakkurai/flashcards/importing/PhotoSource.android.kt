package com.example.tafakkurai.flashcards.importing

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/**
 * Gallery uses the system Photo Picker. Photo text reading is not available on Android yet
 * (see FlashcardSourceReader.android.kt), so camera capture is not offered here.
 */
@Composable
actual fun rememberPhotoSource(onResult: (PhotoPickResult) -> Unit): PhotoSourceLauncher {
    val context = LocalContext.current
    val latest = rememberUpdatedState(onResult)
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri == null) {
            latest.value(PhotoPickResult.Cancelled)
            return@rememberLauncherForActivityResult
        }
        val resolver = context.contentResolver
        val name = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0).orEmpty() else ""
            }
        }.getOrNull().orEmpty()
        val bytes = runCatching { resolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
        latest.value(
            when {
                bytes == null || bytes.isEmpty() -> PhotoPickResult.Failed
                bytes.size > MAX_IMPORT_BYTES -> PhotoPickResult.TooLarge(name)
                else -> PhotoPickResult.Picked(name, bytes)
            },
        )
    }
    return PhotoSourceLauncher(
        cameraAvailable = false,
        openGallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        openCamera = { latest.value(PhotoPickResult.CameraUnavailable) },
        openSettings = {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.isSuccess
        },
    )
}
