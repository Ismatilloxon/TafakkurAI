package com.example.tafakkurai.flashcards.importing

import androidx.compose.runtime.Composable

/** Outcome of taking a photo with the camera or choosing one from the photo library. */
sealed interface PhotoPickResult {
    data class Picked(val name: String, val bytes: ByteArray) : PhotoPickResult
    data object Cancelled : PhotoPickResult
    data object Failed : PhotoPickResult
    data class TooLarge(val name: String) : PhotoPickResult
    /** The user declined (or a policy restricts) camera access; only Settings can change it. */
    data object CameraDenied : PhotoPickResult
    /** No usable camera, e.g. the iOS Simulator. */
    data object CameraUnavailable : PhotoPickResult
}

/**
 * Launchers for the native photo sources. The gallery uses the system photo picker, which runs
 * out of process and needs no library permission; the camera asks for access first.
 */
class PhotoSourceLauncher(
    val cameraAvailable: Boolean,
    val openGallery: () -> Unit,
    val openCamera: () -> Unit,
    /** Opens this app's page in system Settings; false when the platform cannot. */
    val openSettings: () -> Boolean,
)

@Composable
expect fun rememberPhotoSource(onResult: (PhotoPickResult) -> Unit): PhotoSourceLauncher
