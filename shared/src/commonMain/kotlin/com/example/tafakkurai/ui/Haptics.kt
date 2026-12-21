package com.example.tafakkurai.ui

import androidx.compose.runtime.Composable

/**
 * The kinds of touch feedback the product uses.
 *
 * Each one maps to the platform's own generator, so a success in this app feels like a success
 * anywhere else on the phone. Haptics confirm something that happened; they never decorate a
 * tap that had a visible result of its own.
 */
enum class TfHaptic {
    /** Moving between options: a segment, a picker value, a tab. */
    Selection,

    /** A small confirmation — a habit ticked, a counter advanced. */
    Light,

    /** A heavier confirmation — a session finished, a page turned. */
    Medium,

    /** Something completed: saved, recorded, synced. */
    Success,

    /** Something is off but recoverable — a value out of range, a near-miss. */
    Warning,

    /** Something failed. */
    Error,
}

/**
 * Plays touch feedback.
 *
 * Returned from composition so the generator can be prepared once rather than at the moment of
 * the tap, which is what keeps the response immediate.
 */
@Composable
expect fun rememberHaptics(): TfHapticFeedback

/** Plays one of the [TfHaptic] kinds. */
interface TfHapticFeedback {
    fun play(kind: TfHaptic)
}
