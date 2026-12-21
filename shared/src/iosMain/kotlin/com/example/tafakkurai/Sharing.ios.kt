package com.example.tafakkurai

import androidx.compose.runtime.Composable
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIPasteboard
import platform.UIKit.UIViewController
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController

@Composable
actual fun rememberTextSharer(): (String) -> Unit = { text ->
    if (text.isNotBlank()) {
        topViewController()?.let { host ->
            val controller = UIActivityViewController(
                activityItems = listOf(text),
                applicationActivities = null,
            )
            // An iPad presents this as a popover and crashes without an anchor. The host view
            // is the honest anchor here: the control that was tapped lives in Compose's own
            // canvas, which has no UIView of its own to point at.
            controller.popoverPresentationController?.sourceView = host.view
            host.presentViewController(controller, animated = true, completion = null)
        }
    }
}

@Composable
actual fun rememberTextCopier(): (String) -> Unit = { text ->
    if (text.isNotBlank()) UIPasteboard.generalPasteboard.string = text
}

/**
 * The controller a sheet can be presented from.
 *
 * Walks down from the key window's root rather than holding a reference: Compose Multiplatform
 * hosts the whole app in one controller, but a sheet or a full-screen cover presented above it
 * would otherwise receive the share sheet behind itself.
 */
private fun topViewController(): UIViewController? {
    val scene = UIApplication.sharedApplication.connectedScenes
        .filterIsInstance<UIWindowScene>()
        .firstOrNull()
    val window = scene?.windows?.filterIsInstance<platform.UIKit.UIWindow>()
        ?.firstOrNull { it.isKeyWindow() }
        ?: UIApplication.sharedApplication.keyWindow
    var controller = window?.rootViewController ?: return null
    while (true) controller = controller.presentedViewController ?: return controller
}
