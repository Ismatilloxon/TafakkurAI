package com.example.tafakkurai.flashcards.importing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.requestAccessForMediaType
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.posix.memcpy

private const val CAMERA_JPEG_QUALITY = 0.9

@OptIn(ExperimentalForeignApi::class)
private fun NSData.photoBytes(): ByteArray {
    val size = length.toInt()
    val out = ByteArray(size)
    if (size > 0) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

private fun checked(name: String, data: NSData?): PhotoPickResult = when {
    data == null || data.length.toLong() == 0L -> PhotoPickResult.Failed
    data.length.toLong() > MAX_IMPORT_BYTES -> PhotoPickResult.TooLarge(name)
    else -> PhotoPickResult.Picked(name, data.photoBytes())
}

/** Presents above whatever is already on screen (sheets, alerts). */
private fun presentFromTop(controller: UIViewController) {
    var host = UIApplication.sharedApplication.keyWindow?.rootViewController ?: return
    while (host.presentedViewController != null) host = host.presentedViewController ?: break
    host.presentViewController(controller, animated = true, completion = null)
}

/** System photo picker: out of process, so the app never gets library-wide access. */
private class GalleryDelegate(
    private val onResult: (PhotoPickResult) -> Unit,
) : NSObject(), PHPickerViewControllerDelegateProtocol {

    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        val provider = (didFinishPicking.firstOrNull() as? PHPickerResult)?.itemProvider
        if (provider == null) {
            onResult(PhotoPickResult.Cancelled)
            return
        }
        val name = provider.suggestedName.orEmpty()
        val type = UTTypeImage.identifier
        if (!provider.hasItemConformingToTypeIdentifier(type)) {
            onResult(PhotoPickResult.Failed)
            return
        }
        // HEIC, JPEG and PNG all decode later through UIImage(data:).
        provider.loadDataRepresentationForTypeIdentifier(type) { data, error ->
            val result = if (error != null) PhotoPickResult.Failed else checked(name, data)
            dispatch_async(dispatch_get_main_queue()) { onResult(result) }
        }
    }
}

private class CameraDelegate(
    private val onResult: (PhotoPickResult) -> Unit,
) : NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {

    override fun imagePickerController(picker: UIImagePickerController, didFinishPickingMediaWithInfo: Map<Any?, *>) {
        val image = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
        val data = image?.let { UIImageJPEGRepresentation(it, CAMERA_JPEG_QUALITY) }
        picker.dismissViewControllerAnimated(true) { onResult(checked("", data)) }
    }

    override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
        picker.dismissViewControllerAnimated(true) { onResult(PhotoPickResult.Cancelled) }
    }
}

private val cameraSource = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera

private fun presentCamera(delegate: CameraDelegate) {
    val picker = UIImagePickerController()
    picker.sourceType = cameraSource
    picker.delegate = delegate
    presentFromTop(picker)
}

@Composable
actual fun rememberPhotoSource(onResult: (PhotoPickResult) -> Unit): PhotoSourceLauncher {
    val latest = rememberUpdatedState(onResult)
    // UIKit holds delegates weakly, so they live as long as this composable.
    val gallery = remember { GalleryDelegate { latest.value(it) } }
    val camera = remember { CameraDelegate { latest.value(it) } }
    return remember(gallery, camera) {
        val hasCamera = UIImagePickerController.isSourceTypeAvailable(cameraSource)
        PhotoSourceLauncher(
            cameraAvailable = hasCamera,
            openGallery = {
                val configuration = PHPickerConfiguration()
                configuration.filter = PHPickerFilter.imagesFilter
                configuration.selectionLimit = 1
                val picker = PHPickerViewController(configuration)
                picker.delegate = gallery
                presentFromTop(picker)
            },
            openCamera = {
                if (!hasCamera) {
                    latest.value(PhotoPickResult.CameraUnavailable)
                } else when (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)) {
                    AVAuthorizationStatusAuthorized -> presentCamera(camera)
                    AVAuthorizationStatusNotDetermined -> AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { granted ->
                        dispatch_async(dispatch_get_main_queue()) {
                            if (granted) presentCamera(camera) else latest.value(PhotoPickResult.CameraDenied)
                        }
                    }
                    // Denied or restricted: iOS will not ask again.
                    else -> latest.value(PhotoPickResult.CameraDenied)
                }
            },
            openSettings = {
                val url = NSURL.URLWithString(UIApplicationOpenSettingsURLString)
                if (url == null) false else {
                    UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any>(), completionHandler = null)
                    true
                }
            },
        )
    }
}
