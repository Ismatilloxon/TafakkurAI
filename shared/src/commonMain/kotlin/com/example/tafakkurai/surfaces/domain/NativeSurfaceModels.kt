package com.example.tafakkurai.surfaces.domain

import kotlinx.serialization.Serializable

@Serializable
data class NativeSurfaceSnapshot(
    val schemaVersion: Int = 1,
    val userId: String = "",
    val localDate: String = "",
    val language: String = "en",
    val generatedAtMs: Long = 0,
    val validUntilMs: Long = 0,
    val signedIn: Boolean = false,
    val cards: List<SurfaceCard> = emptyList(),
    val sessions: List<SurfaceSession> = emptyList(),
    val strings: Map<String, String> = emptyMap(),
)

@Serializable
data class SurfaceCard(
    val kind: String,
    val title: String,
    val subtitle: String = "",
    val detail: String = "",
    val route: String,
    val progress: Double? = null,
    val items: List<SurfaceItem> = emptyList(),
    val actions: List<SurfaceAction> = emptyList(),
    val updates: List<SurfaceCardUpdate> = emptyList(),
)

@Serializable
data class SurfaceCardUpdate(
    val atMs: Long,
    val subtitle: String,
    val items: List<SurfaceItem> = emptyList(),
    val actions: List<SurfaceAction> = emptyList(),
)

@Serializable
data class SurfaceItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val route: String = "",
    val completed: Boolean = false,
    val action: SurfaceAction? = null,
)

@Serializable
data class SurfaceAction(val title: String, val command: String, val symbol: String)

@Serializable
data class SurfaceSession(
    val id: String,
    val kind: String,
    val title: String,
    val subtitle: String = "",
    val route: String,
    val status: String,
    val startedAtMs: Long,
    val endsAtMs: Long? = null,
    val remainingSeconds: Int = 0,
    val completed: Int = 0,
    val total: Int = 0,
    val actions: List<SurfaceAction> = emptyList(),
    val expiresAtMs: Long = startedAtMs + 28_740_000L,
)

@Serializable
data class SurfaceCommand(
    val id: String,
    val userId: String,
    val localDate: String,
    val name: String,
    val entityId: String = "",
    val value: String = "",
)

/** Only commands for the displayed account and civil day may mutate local state. */
fun SurfaceCommand.isValidFor(owner: String, date: String): Boolean =
    owner.isNotBlank() && userId == owner && localDate == date &&
        UUID.matches(id) && name in COMMAND_NAMES && entityId.length <= 256 && value.length <= 128

private val UUID = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
private val COMMAND_NAMES = setOf("task_complete", "habit_complete", "prayer_complete", "dhikr_increment",
    "dhikr_reset", "session_pause", "session_resume", "session_end", "session_add_time",
    "break_skip", "review_start", "focus_start", "break_start", "prayer_start")

/** Reject external destinations and malformed route payloads before passing them to navigation. */
fun validatedSurfaceRoute(route: String): String? {
    if (route.length > 256) return null
    if (route in SIMPLE_ROUTES) return when (route) { "journal" -> "tafakkur"; else -> route }
    if (route.startsWith("surah:") && route.substringAfter(':').toIntOrNull() in 1..114) return route
    if (Regex("(?:decks|deck):[A-Za-z0-9_-]{1,160}").matches(route)) return route
    if (Regex("review:[A-Za-z0-9_-]{1,160}:(?:ALL|DUE|NEW|HARD|STARRED)(?::(?:FRONT_BACK|BACK_FRONT|MIXED))?").matches(route)) return route
    if (Regex("study:(?:quran_meaning|hadith|arabic)(?::[a-z0-9_-]{1,100})?").matches(route)) return route
    return null
}

private val SIMPLE_ROUTES = setOf("today", "prayer", "quran", "habits", "dhikr", "adhkar", "hifz",
    "hifz:review", "learn", "journal", "tafakkur", "gratitude", "finance", "balance", "focus", "do")
