package com.example.tafakkurai.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType
import platform.UIKit.UISelectionFeedbackGenerator

/**
 * The system's own Taptic Engine patterns.
 *
 * Each generator is created once and primed with `prepare()`, because an unprepared generator
 * spins the engine up on first use and the feedback lands noticeably after the tap. The
 * generators are released when the composition leaves.
 */
private class IosHaptics : TfHapticFeedback {
    private val selection = UISelectionFeedbackGenerator()
    private val light = UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleLight)
    private val medium = UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleMedium)
    private val notification = UINotificationFeedbackGenerator()

    fun prepare() {
        selection.prepare()
        light.prepare()
        medium.prepare()
        notification.prepare()
    }

    override fun play(kind: TfHaptic) {
        when (kind) {
            TfHaptic.Selection -> {
                selection.selectionChanged()
                selection.prepare()
            }
            TfHaptic.Light -> {
                light.impactOccurred()
                light.prepare()
            }
            TfHaptic.Medium -> {
                medium.impactOccurred()
                medium.prepare()
            }
            TfHaptic.Success -> notify(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
            TfHaptic.Warning -> notify(UINotificationFeedbackType.UINotificationFeedbackTypeWarning)
            TfHaptic.Error -> notify(UINotificationFeedbackType.UINotificationFeedbackTypeError)
        }
    }

    private fun notify(type: UINotificationFeedbackType) {
        notification.notificationOccurred(type)
        notification.prepare()
    }
}

@Composable
actual fun rememberHaptics(): TfHapticFeedback {
    val haptics = remember { IosHaptics() }
    DisposableEffect(haptics) {
        haptics.prepare()
        onDispose { }
    }
    return haptics
}
