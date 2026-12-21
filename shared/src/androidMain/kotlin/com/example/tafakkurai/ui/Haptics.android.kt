package com.example.tafakkurai.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * Maps the product's feedback kinds onto Android's own constants.
 *
 * The richer constants arrived in API 30, so older devices fall back to the nearest equivalent
 * rather than going silent. Feedback is routed through the view so the system's own
 * touch-feedback setting is respected without the app having to read it.
 */
private class AndroidHaptics(private val view: View) : TfHapticFeedback {
    override fun play(kind: TfHaptic) {
        val constant = when (kind) {
            TfHaptic.Selection -> HapticFeedbackConstants.CLOCK_TICK
            TfHaptic.Light -> HapticFeedbackConstants.KEYBOARD_TAP
            TfHaptic.Medium -> HapticFeedbackConstants.LONG_PRESS
            TfHaptic.Success ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    HapticFeedbackConstants.CONFIRM
                } else {
                    HapticFeedbackConstants.LONG_PRESS
                }
            TfHaptic.Warning ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    HapticFeedbackConstants.GESTURE_END
                } else {
                    HapticFeedbackConstants.LONG_PRESS
                }
            TfHaptic.Error ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    HapticFeedbackConstants.REJECT
                } else {
                    HapticFeedbackConstants.LONG_PRESS
                }
        }
        view.performHapticFeedback(constant)
    }
}

@Composable
actual fun rememberHaptics(): TfHapticFeedback {
    val view = LocalView.current
    return remember(view) { AndroidHaptics(view) }
}
