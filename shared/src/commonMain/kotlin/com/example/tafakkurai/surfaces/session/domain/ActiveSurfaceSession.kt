package com.example.tafakkurai.surfaces.session.domain

import kotlinx.serialization.Serializable

/** Immutable session fact. A timer is a deadline, never a counter owned by a screen. */
@Serializable
data class ActiveSurfaceSession(
    val id: String,
    val userId: String,
    val kind: String,
    val titleKey: String,
    val route: String,
    val startedAtMs: Long,
    val expiresAtMs: Long,
    val timezone: String,
    val status: String = RUNNING,
    val endsAtMs: Long? = null,
    val remainingMs: Long = 0,
    val durationSeconds: Int = 0,
    val completed: Int = 0,
    val total: Int = 0,
    /** Only IDs and session options; never copies of the underlying learning content. */
    val checkpoint: String = "",
    /** Durable generation for rejecting controls rendered before a later state change. */
    val revision: Long = 0,
) {
    val isTimer: Boolean get() = kind in setOf("focus", "break", "prayer")
    val isActive: Boolean get() = status == RUNNING || status == PAUSED
    val remainingSeconds: Int get() = ((remainingMs.coerceAtLeast(0) + 999) / 1_000).toInt()

    fun remainingMillisAt(now: Long): Long = when {
        status == COMPLETED -> 0
        status == PAUSED -> remainingMs
        isTimer -> ((endsAtMs ?: now) - now).coerceIn(0, durationSeconds * 1_000L)
        else -> 0
    }

    fun remainingSecondsAt(now: Long): Int = ((remainingMillisAt(now) + 999) / 1_000).toInt()

    fun pausedAt(now: Long): ActiveSurfaceSession = when {
        status != RUNNING || kind !in setOf("focus", "break") -> this
        else -> copy(status = PAUSED, remainingMs = remainingMillisAt(now), endsAtMs = null)
    }

    fun resumedAt(now: Long): ActiveSurfaceSession = when {
        status != PAUSED || now >= expiresAtMs || remainingMs > expiresAtMs - now -> this
        else -> copy(status = RUNNING, endsAtMs = (now + remainingMs).coerceAtMost(expiresAtMs))
    }

    companion object {
        const val RUNNING = "running"
        const val PAUSED = "paused"
        const val COMPLETED = "completed"
        const val MAX_LIFETIME_MS = 8 * 60 * 60 * 1_000L - 60_000L
    }
}

val ActiveSurfaceSession.commandVersion: String
    get() = "$revision:$status:$endsAtMs:$remainingMs"
