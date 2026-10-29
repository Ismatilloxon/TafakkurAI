package com.example.tafakkurai.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import platform.UIKit.UIApplication
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene

/**
 * Overrides the window's interface style instead of the status bar alone, so the keyboard and
 * system sheets match too. Unspecified restores inheritance from the phone setting, which is
 * also what lets `isSystemInDarkTheme()` report the real value again.
 */
@Composable
actual fun PlatformAppearance(followSystem: Boolean, light: Boolean) {
    DisposableEffect(followSystem, light) {
        val style = when {
            followSystem -> UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
            light -> UIUserInterfaceStyle.UIUserInterfaceStyleLight
            else -> UIUserInterfaceStyle.UIUserInterfaceStyleDark
        }
        UIApplication.sharedApplication.connectedScenes.forEach { scene ->
            (scene as? UIWindowScene)?.windows?.forEach { window ->
                (window as? UIWindow)?.overrideUserInterfaceStyle = style
            }
        }
        onDispose { }
    }
}
