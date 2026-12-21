package com.example.tafakkurai.surfaces

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

/** Only a read model. Product state and command validation belong to NativeSurfaceBridge. */
internal data class SurfaceSnapshot(
    val userId: String = "",
    val localDate: String = "",
    /** The same civil day on the tabular Islamic calendar, localized by the shared code. */
    val hijriDate: String = "",
    val language: String = "en",
    val generatedAtMs: Long = 0,
    val validUntilMs: Long = 0,
    val signedIn: Boolean = false,
    val cards: List<SurfaceCard> = emptyList(),
    val sessions: List<SurfaceSession> = emptyList(),
) {
    fun isCurrent(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean =
        signedIn && userId.isNotBlank() && generatedAtMs <= nowMs + 60_000L &&
            generatedAtMs > 0 && validUntilMs > nowMs &&
            localDate == Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().toString()

    companion object {
        fun decode(raw: String?): SurfaceSnapshot = runCatching {
            val json = JSONObject(requireNotNull(raw))
            require(json.optInt("schemaVersion") == 1)
            val language = json.optString("language", "en")
                .takeIf { it in setOf("en", "uz-Latn", "uz-Cyrl", "ru") } ?: "en"
            val hijriDate = json.optString("hijriDate")
            if (!json.optBoolean("signedIn")) return@runCatching SurfaceSnapshot(language = language, hijriDate = hijriDate)
            SurfaceSnapshot(
                userId = json.getString("userId"), localDate = json.getString("localDate"),
                hijriDate = hijriDate,
                language = language, generatedAtMs = json.getLong("generatedAtMs"),
                validUntilMs = json.getLong("validUntilMs"), signedIn = true,
                cards = json.optJSONArray("cards").objects().map { card ->
                    SurfaceCard(
                        kind = card.getString("kind"), title = card.optString("title"),
                        subtitle = card.optString("subtitle"), detail = card.optString("detail"),
                        route = card.optString("route"), progress = card.optionalDouble("progress"),
                        nextAtMs = card.optionalLong("nextAtMs"),
                        items = card.items(), actions = card.optJSONArray("actions").objects().map { it.action() },
                        updates = card.optJSONArray("updates").objects().map { update ->
                            SurfaceCardUpdate(update.getLong("atMs"), update.optString("subtitle"), update.items(),
                                update.optJSONArray("actions").objects().map { it.action() },
                                update.optionalLong("nextAtMs"))
                        },
                    )
                },
                sessions = json.optJSONArray("sessions").objects().map { session ->
                    SurfaceSession(
                        id = session.getString("id"), kind = session.getString("kind"),
                        title = session.optString("title"), subtitle = session.optString("subtitle"),
                        route = session.optString("route"), status = session.getString("status"),
                        startedAtMs = session.getLong("startedAtMs"),
                        endsAtMs = session.takeUnless { it.isNull("endsAtMs") }?.optLong("endsAtMs"),
                        remainingSeconds = session.optInt("remainingSeconds").coerceAtLeast(0),
                        completed = session.optInt("completed").coerceAtLeast(0),
                        total = session.optInt("total").coerceAtLeast(0),
                        actions = session.optJSONArray("actions").objects().map { it.action() },
                        expiresAtMs = session.takeUnless { it.isNull("expiresAtMs") }?.optLong("expiresAtMs"),
                    )
                },
            )
        }.getOrDefault(SurfaceSnapshot())
    }
}

internal data class SurfaceCard(
    val kind: String, val title: String, val subtitle: String, val detail: String,
    val route: String, val progress: Double?, val items: List<SurfaceItem>, val actions: List<SurfaceAction>,
    val updates: List<SurfaceCardUpdate> = emptyList(),
    /**
     * The instant this card counts down to. Never parsed out of [subtitle], which is localized
     * display text whose separator, clock convention and digits all vary by language.
     */
    val nextAtMs: Long? = null,
) {
    fun effectiveAt(nowMs: Long): SurfaceCard {
        val update = updates.filter { it.atMs <= nowMs }.maxByOrNull { it.atMs } ?: return this
        return copy(subtitle = update.subtitle, items = update.items, actions = update.actions,
            nextAtMs = update.nextAtMs)
    }
}

internal data class SurfaceCardUpdate(val atMs: Long, val subtitle: String, val items: List<SurfaceItem>,
    val actions: List<SurfaceAction>, val nextAtMs: Long? = null)

internal data class SurfaceItem(
    /** The dimension or entity key. Charts key their colours by this, never by row order alone. */
    val id: String,
    val title: String, val subtitle: String, val route: String, val completed: Boolean,
    val action: SurfaceAction?,
    /**
     * Typed 0..1 measure from the shared snapshot; null means untracked, which is not zero.
     * Charts read this. They never parse [subtitle], which is localized display text.
     */
    val value: Double?,
)

internal data class SurfaceAction(val title: String, val command: String, val symbol: String)

internal data class SurfaceSession(
    val id: String, val kind: String, val title: String, val subtitle: String,
    val route: String, val status: String, val startedAtMs: Long, val endsAtMs: Long?,
    val remainingSeconds: Int, val completed: Int, val total: Int, val actions: List<SurfaceAction>,
    val expiresAtMs: Long? = null,
) {
    fun isVisible(nowMs: Long): Boolean =
        status in setOf("running", "paused") &&
            kind in setOf("focus", "break", "prayer", "dhikr", "adhkar", "review") &&
            (expiresAtMs == null || expiresAtMs > nowMs) &&
            (status == "paused" || endsAtMs == null || endsAtMs > nowMs)
}

private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

private fun JSONObject.action() = SurfaceAction(
    title = getString("title"), command = getString("command"), symbol = optString("symbol"),
)

private fun JSONObject.items() = optJSONArray("items").objects().map { item ->
    SurfaceItem(
        id = item.optString("id"),
        title = item.optString("title"), subtitle = item.optString("subtitle"),
        route = item.optString("route"), completed = item.optBoolean("completed"),
        action = item.optJSONObject("action")?.action(),
        value = item.optionalDouble("value"),
    )
}

private fun JSONObject.optionalLong(key: String): Long? =
    if (isNull(key)) null else optLong(key).takeIf { it > 0 }

private fun JSONObject.optionalDouble(key: String): Double? =
    if (isNull(key)) null else optDouble(key).takeIf { it.isFinite() }?.coerceIn(0.0, 1.0)
