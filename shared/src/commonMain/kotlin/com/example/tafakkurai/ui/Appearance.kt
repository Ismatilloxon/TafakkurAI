package com.example.tafakkurai.ui

import androidx.compose.runtime.Composable

/**
 * Interface brightness preference, stored as one of these strings.
 *
 * [SYSTEM] follows the phone's light/dark setting and keeps following it while the app is
 * open; [LIGHT] and [DARK] pin the palette regardless of the phone.
 */
object AppearanceMode {
    const val SYSTEM = "system"
    const val LIGHT = "light"
    const val DARK = "dark"

    val all: Set<String> = setOf(SYSTEM, LIGHT, DARK)

    /** Whether [mode] renders the light palette while the platform reports [systemDark]. */
    fun isLight(mode: String, systemDark: Boolean): Boolean =
        mode == LIGHT || (mode == SYSTEM && !systemDark)
}

/**
 * Keeps platform chrome — status bar, keyboard, system sheets — in step with the palette.
 *
 * Without it a pinned dark palette on a phone in light mode draws dark status-bar text on a
 * dark background. [followSystem] hands control back to the phone so its setting changes
 * reach the app live.
 */
@Composable
expect fun PlatformAppearance(followSystem: Boolean, light: Boolean)
