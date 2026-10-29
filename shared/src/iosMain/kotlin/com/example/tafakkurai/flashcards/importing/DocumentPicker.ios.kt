package com.example.tafakkurai.flashcards.importing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypeCommaSeparatedText
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.UniformTypeIdentifiers.UTTypePDF
import platform.UniformTypeIdentifiers.UTTypePlainText
import platform.UniformTypeIdentifiers.UTTypeTabSeparatedText
import platform.darwin.NSObject
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class)
private fun NSData.bytesCopy(): ByteArray {
    val size = length.toInt()
    val out = ByteArray(size)
    if (size > 0) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

private class DocumentPickerDelegate(
    private val onResult: (DocumentPickResult) -> Unit,
) : NSObject(), UIDocumentPickerDelegateProtocol {

    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
        if (url == null) {
            onResult(DocumentPickResult.Failed)
            return
        }
        val scoped = url.startAccessingSecurityScopedResource()
        val name = url.lastPathComponent.orEmpty()
        val result = try {
            val data = NSData.dataWithContentsOfURL(url)
            when {
                data == null -> DocumentPickResult.Failed
                data.length.toLong() > MAX_IMPORT_BYTES -> DocumentPickResult.TooLarge(name)
                else -> DocumentPickResult.Picked(name, data.bytesCopy())
            }
        } finally {
            if (scoped) url.stopAccessingSecurityScopedResource()
        }
        onResult(result)
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        onResult(DocumentPickResult.Cancelled)
    }
}

private fun UIViewController.topmostPresenter(): UIViewController {
    var host = this
    while (host.presentedViewController != null) host = host.presentedViewController ?: break
    return host
}

@Composable
actual fun rememberDocumentPicker(kind: DocumentKind, onResult: (DocumentPickResult) -> Unit): () -> Unit {
    val latest = rememberUpdatedState(onResult)
    // The delegate is held weakly by UIKit, so it must live as long as this composable.
    val delegate = remember { DocumentPickerDelegate { latest.value(it) } }
    return remember(kind, delegate) {
        {
            val types = when (kind) {
                DocumentKind.SPREADSHEET -> listOfNotNull(
                    UTTypeCommaSeparatedText, UTTypeTabSeparatedText, UTTypePlainText,
                    UTType.typeWithFilenameExtension("xlsx"),
                )
                DocumentKind.PDF -> listOfNotNull(UTTypePDF)
                DocumentKind.IMAGE -> listOfNotNull(UTTypeImage)
            }
            val picker = UIDocumentPickerViewController(forOpeningContentTypes = types, asCopy = true)
            picker.delegate = delegate
            picker.allowsMultipleSelection = false
            UIApplication.sharedApplication.keyWindow?.rootViewController
                ?.topmostPresenter()
                ?.presentViewController(picker, animated = true, completion = null)
        }
    }
}
