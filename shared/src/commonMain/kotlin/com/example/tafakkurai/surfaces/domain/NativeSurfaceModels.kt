package com.example.tafakkurai.surfaces.domain

import com.example.tafakkurai.scripture.domain.AyahReading
import com.example.tafakkurai.scripture.domain.HadithReading
import kotlinx.serialization.Serializable

@Serializable
data class NativeSurfaceSnapshot(
    val schemaVersion: Int = 1,
    val userId: String = "",
    val localDate: String = "",
    /**
     * The same civil day on the tabular Islamic calendar, already localized, or empty when
     * the day is unknown. A property of the day this snapshot describes, like [localDate],
     * so every card that shows it shows the same reading.
     *
     * Formatted here rather than natively because `Calendar(identifier: .islamicUmmAlQura)`
     * on iOS and `IslamicChronology` on Android follow different conventions and would show
     * one user two different dates on their two devices.
     */
    val hijriDate: String = "",
    val language: String = "en",
    val generatedAtMs: Long = 0,
    val validUntilMs: Long = 0,
    val signedIn: Boolean = false,
    val cards: List<SurfaceCard> = emptyList(),
    val sessions: List<SurfaceSession> = emptyList(),
    val strings: Map<String, String> = emptyMap(),
    // Only these public clock times may outlive the private, daily card cache on a paired watch.
    val prayerSchedule: List<SurfacePrayerSlot> = emptyList(),
)

@Serializable
data class SurfacePrayerSlot(val name: String, val atMs: Long, val displayTime: String)

@Serializable
data class SurfaceCard(
    val kind: String,
    val title: String,
    val subtitle: String = "",
    val detail: String = "",
    val route: String,
    val progress: Double? = null,
    /**
     * The instant this card is counting down to, as epoch milliseconds, or null when it
     * counts down to nothing.
     *
     * [subtitle] stays the localized sentence a reader sees ("Maghrib at 16:50"). A native
     * surface builds its countdown from this field and never parses a clock time back out of
     * that text: the separator, the 12/24-hour choice and the digits themselves all change
     * with the locale, and such a parser fails silently across midnight.
     */
    val nextAtMs: Long? = null,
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
    /** The card's [SurfaceCard.nextAtMs] from [atMs] onwards; null once nothing is pending. */
    val nextAtMs: Long? = null,
)

@Serializable
data class SurfaceItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val route: String = "",
    val completed: Boolean = false,
    val action: SurfaceAction? = null,
    /**
     * The item's measure as a typed fraction, 0..1, or null when nothing is tracked for it.
     *
     * [subtitle] stays the formatted, localized text a reader sees. A native surface must draw
     * its charts from this field and never parse a number back out of that text: "84%" is
     * "84 %" in Russian and carries Arabic-Indic digits in other locales, so a parser silently
     * blanks the chart the first time a translator touches the string.
     *
     * Null is not zero. An untracked dimension renders as absence — a hairline, a hollow tick —
     * never as a measured failure.
     */
    val value: Double? = null,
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
    /** Short context line above the title, e.g. the collection a studied item belongs to. */
    val headline: String = "",
    /** Source text of what is being studied right now; Arabic for scripture. */
    val detail: String = "",
    /** Bibliographic citation for [detail], already localized. */
    val note: String = "",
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
    // A widget deep-links to the exact verse or report it was showing, not to the rotation's
    // current position: by the time a reader taps, the app may already have advanced.
    if (route.startsWith("ayah:") && AyahReading.parse(route) != null) return route
    if (route.startsWith("hadith:") && HadithReading.parse(route) != null) return route
    if (Regex("(?:decks|deck):[A-Za-z0-9_-]{1,160}").matches(route)) return route
    if (Regex("review:[A-Za-z0-9_-]{1,160}:(?:ALL|DUE|NEW|HARD|STARRED)(?::(?:FRONT_BACK|BACK_FRONT|MIXED))?").matches(route)) return route
    if (Regex("study:(?:quran_meaning|hadith|arabic)(?::[a-z0-9_-]{1,100})?").matches(route)) return route
    return null
}

private val SIMPLE_ROUTES = setOf("today", "prayer", "quran", "habits", "dhikr", "adhkar", "hifz",
    "hifz:review", "learn", "journal", "tafakkur", "gratitude", "finance", "balance", "focus", "do")
