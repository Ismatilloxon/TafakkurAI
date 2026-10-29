package com.example.tafakkurai.surfaces.session

import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.flashcards.epochMillis
import com.example.tafakkurai.prayer.deviceTimeZoneId
import com.example.tafakkurai.sync.ActivityLog
import com.example.tafakkurai.sync.activityUuidV4
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

typealias ActiveSurfaceSession = com.example.tafakkurai.surfaces.session.domain.ActiveSurfaceSession

/**
 * Account-scoped durable session source of truth. All calls run on the app's main thread.
 * Widgets consume its projection; pause/resume never write a second native timer store.
 */
class SurfaceSessionRepository(
    private val db: TafakkurDb,
    private val activity: ActivityLog,
    private val now: () -> Long = ::epochMillis,
    private val timezone: () -> String = ::deviceTimeZoneId,
    private val localDateAt: (Long, String) -> String = ::surfaceSessionLocalDate,
    private val newId: () -> String = ::activityUuidV4,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = ListSerializer(ActiveSurfaceSession.serializer())
    private val _sessions = MutableStateFlow<List<ActiveSurfaceSession>>(emptyList())
    val sessions: StateFlow<List<ActiveSurfaceSession>> = _sessions.asStateFlow()
    private val _errorKey = MutableStateFlow<String?>(null)
    val errorKey: StateFlow<String?> = _errorKey.asStateFlow()
    private var loadedUser: String? = null
    private var refreshing = false

    init { refresh() }

    /** Also settles deadlines missed while the process was suspended, exactly once. */
    fun refresh() {
        if (refreshing) return
        refreshing = true
        try {
            val user = currentUser()
            if (loadedUser != user) _sessions.value = emptyList()
            loadedUser = user
            if (user.isBlank()) {
                _sessions.value = emptyList()
                return
            }
            val stamp = now()
            db.transaction {
                val stored = read(user)
                val settled = stored.mapNotNull { session ->
                    when {
                        session.userId != user -> null
                        session.status == ActiveSurfaceSession.COMPLETED ->
                            session.takeIf { stamp < (session.endsAtMs ?: session.startedAtMs) + COMPLETION_RETENTION_MS }
                        session.status == ActiveSurfaceSession.RUNNING && session.isTimer &&
                            stamp >= (session.endsAtMs ?: Long.MAX_VALUE) -> complete(session, session.endsAtMs ?: stamp)
                        stamp >= session.expiresAtMs -> null
                        else -> session
                    }
                }
                if (settled != stored) write(user, settled)
                afterCommit { if (currentUser() == user) _sessions.value = settled }
            }
            _errorKey.value = null
        } catch (_: Exception) {
            _errorKey.value = SAVE_FAILED
        } finally {
            refreshing = false
        }
    }

    fun startFocus(isBreak: Boolean = false): ActiveSurfaceSession? {
        val stamp = now()
        val duration = if (isBreak) 5 * 60 else 25 * 60
        return start(
            kind = if (isBreak) "break" else "focus",
            titleKey = if (isBreak) "focus.break" else "focus.label",
            route = "focus", stamp = stamp, endsAt = stamp + duration * 1_000L,
            duration = duration,
        )
    }

    /** Reaching the selected time never records a prayer completion or awards prayer XP. */
    fun startPrayer(prayerKey: String, targetAtMs: Long): ActiveSurfaceSession? {
        val stamp = now()
        if (prayerKey !in setOf("fajr", "dhuhr", "asr", "maghrib", "isha") ||
            targetAtMs <= stamp || targetAtMs - stamp > ActiveSurfaceSession.MAX_LIFETIME_MS) return null
        return start("prayer", "prayer.name.$prayerKey", "prayer", stamp, targetAtMs,
            ((targetAtMs - stamp + 999) / 1_000).toInt())
    }

    fun startProgress(
        kind: String,
        titleKey: String,
        route: String,
        completed: Int,
        total: Int,
        checkpoint: String = "",
    ): ActiveSurfaceSession? {
        if (kind !in setOf("dhikr", "adhkar", "review") || total <= 0 || total > MAX_PROGRESS ||
            completed !in 0 until total || checkpoint.length > MAX_CHECKPOINT) return null
        return start(kind, titleKey, route, now(), completed = completed, total = total, checkpoint = checkpoint)
    }

    private fun start(
        kind: String, titleKey: String, route: String, stamp: Long,
        endsAt: Long? = null, duration: Int = 0, completed: Int = 0, total: Int = 0, checkpoint: String = "",
    ): ActiveSurfaceSession? {
        refresh()
        val user = currentUser().takeIf { it.isNotBlank() } ?: return null
        val existing = _sessions.value.firstOrNull {
            it.isActive && it.kind == kind && it.route == route && it.titleKey == titleKey
        }
        if (existing != null) return existing
        val session = ActiveSurfaceSession(newId(), user, kind, titleKey, route, stamp,
            stamp + if (kind in setOf("dhikr", "adhkar", "review")) PROGRESS_LIFETIME_MS else ActiveSurfaceSession.MAX_LIFETIME_MS,
            timezone(), endsAtMs = endsAt, remainingMs = duration * 1_000L, durationSeconds = duration,
            completed = completed, total = total, checkpoint = checkpoint)
        return if (commit(user) { stored ->
            val replaced = stored.filter {
                if (kind in setOf("focus", "break")) it.kind in setOf("focus", "break") else it.kind == kind
            }
            replaced.filter { it.isActive }.forEach { record(it, "cancelled", stamp) }
            record(session, "started", stamp)
            stored - replaced.toSet() + session
        }) session else null
    }

    fun pause(id: String): Boolean = change(id) { session, stamp ->
        if (session.status == ActiveSurfaceSession.PAUSED) return@change session
        if (session.kind !in setOf("focus", "break") || !session.isActive) return@change null
        record(session, "paused", stamp)
        session.pausedAt(stamp)
    }

    fun resume(id: String): Boolean = change(id) { session, stamp ->
        if (session.status == ActiveSurfaceSession.RUNNING) return@change session
        if (session.status != ActiveSurfaceSession.PAUSED || session.kind !in setOf("focus", "break")) return@change null
        val resumed = session.resumedAt(stamp)
        if (resumed.status != ActiveSurfaceSession.RUNNING) return@change null
        record(session, "started", stamp)
        resumed.copy(timezone = timezone())
    }

    /** Extend a running or paused focus/break session from a native surface. */
    fun addTime(id: String, seconds: Int): Boolean = change(id) { session, stamp ->
        if (seconds !in 1..300 || session.kind !in setOf("focus", "break") || !session.isActive) {
            return@change null
        }
        val current = session.remainingMillisAt(stamp)
        val ceiling = (session.expiresAtMs - stamp).coerceAtLeast(0L)
        val next = (current + seconds * 1_000L).coerceAtMost(ceiling)
        if (next <= current) return@change null
        record(session, "extended", stamp)
        session.copy(
            endsAtMs = if (session.status == ActiveSurfaceSession.RUNNING) stamp + next else null,
            remainingMs = next,
            durationSeconds = maxOf(session.durationSeconds, ((next + 999) / 1_000).toInt()),
        )
    }

    /** Skip a break and atomically begin the next focus cycle. */
    fun skipBreak(id: String): Boolean {
        refresh()
        val user = currentUser().takeIf { it.isNotBlank() } ?: return false
        _sessions.value.firstOrNull {
            it.id == id && it.kind == "break" && it.isActive
        } ?: return false
        val stamp = now()
        return commit(user) { stored ->
            val current = stored.firstOrNull { it.id == id && it.kind == "break" && it.isActive }
                ?: return@commit stored
            record(current, "skipped", stamp)
            val focus = ActiveSurfaceSession(
                id = newId(), userId = user, kind = "focus", titleKey = "focus.label", route = "focus",
                startedAtMs = stamp, expiresAtMs = stamp + ActiveSurfaceSession.MAX_LIFETIME_MS,
                timezone = timezone(), status = ActiveSurfaceSession.RUNNING,
                endsAtMs = stamp + 25 * 60 * 1_000L, remainingMs = 25 * 60 * 1_000L,
                durationSeconds = 25 * 60,
            )
            record(focus, "started", stamp)
            stored.filterNot { it.id == id } + focus
        }
    }

    /** Cancel has no completion reward. A replay after removal is a successful no-op. */
    fun end(id: String): Boolean {
        refresh()
        val user = currentUser().takeIf { it.isNotBlank() } ?: return false
        return commit(user) { stored ->
            stored.firstOrNull { it.id == id }?.takeIf { it.isActive }?.let { record(it, "cancelled", now()) }
            stored.filterNot { it.id == id }
        }
    }

    /** Only a real deadline or all recorded progress can complete a session. */
    fun finish(id: String): Boolean = change(id) { session, stamp ->
        when {
            session.status == ActiveSurfaceSession.COMPLETED -> session
            session.isTimer && session.status == ActiveSurfaceSession.RUNNING && session.remainingMillisAt(stamp) == 0L ->
                complete(session, session.endsAtMs ?: stamp)
            !session.isTimer && session.total > 0 && session.completed >= session.total -> complete(session, stamp)
            else -> null
        }
    }

    fun updateProgress(id: String, completed: Int, total: Int): Boolean =
        commitProgress(id, completed, total, checkpoint = null) {}

    /** Source grading and its resumable queue checkpoint commit or roll back together. */
    fun commitProgress(
        id: String,
        completed: Int,
        total: Int,
        checkpoint: String?,
        sourceWrite: () -> Unit,
    ): Boolean {
        if (total !in 1..MAX_PROGRESS || completed !in 0..total ||
            (checkpoint?.length ?: 0) > MAX_CHECKPOINT) return false
        return change(id) { session, stamp ->
            if (session.isTimer || !session.isActive) return@change null
            sourceWrite()
            val updated = session.copy(completed = completed, total = total, checkpoint = checkpoint ?: session.checkpoint)
            if (completed == total) complete(updated, stamp) else updated
        }
    }

    fun find(kind: String, route: String? = null): ActiveSurfaceSession? {
        refresh()
        return _sessions.value.firstOrNull { it.kind == kind && it.isActive && (route == null || it.route == route) }
    }

    private fun change(id: String, transform: (ActiveSurfaceSession, Long) -> ActiveSurfaceSession?): Boolean {
        refresh()
        val user = currentUser().takeIf { it.isNotBlank() } ?: return false
        if (_sessions.value.none { it.id == id }) return false
        return commit(user) { stored ->
            stored.map { previous ->
                if (previous.id != id) previous else checkNotNull(transform(previous, now())).let { next ->
                    if (next == previous) previous else next.copy(revision = previous.revision + 1)
                }
            }
        }
    }

    private fun complete(session: ActiveSurfaceSession, stamp: Long): ActiveSurfaceSession {
        if (session.status == ActiveSurfaceSession.COMPLETED) return session
        // Progress events have already been recorded by their feature. Never award a
        // second card/dhikr/prayer completion just because a surface reached its target.
        if (session.kind in setOf("focus", "break")) record(session, "completed", stamp, session.id)
        return session.copy(status = ActiveSurfaceSession.COMPLETED, endsAtMs = stamp, remainingMs = 0,
            revision = session.revision + 1)
    }

    private fun record(session: ActiveSurfaceSession, operation: String, stamp: Long, eventId: String = newId()) {
        val isFocus = session.kind in setOf("focus", "break")
        val prefix = if (session.kind == "break") "focus_break" else "focus"
        val type = when {
            isFocus && operation == "cancelled" -> "focus_reset"
            isFocus -> "${prefix}_$operation"
            else -> "surface_session_$operation"
        }
        check(activity.record(
            feature = if (isFocus) "productivity" else session.kind,
            type = type, entityId = session.id, eventId = eventId,
            occurredAtOverride = stamp,
            localDateOverride = localDateAt(stamp, session.timezone),
            timezoneOverride = session.timezone,
            properties = buildJsonObject {
                put("session_id", session.id)
                put("kind", session.kind)
                put("seconds", session.durationSeconds)
                put("remainingSeconds", session.remainingSecondsAt(stamp))
            },
        )) { "Could not append session ActivityEvent" }
    }

    private fun commit(user: String, transform: (List<ActiveSurfaceSession>) -> List<ActiveSurfaceSession>): Boolean =
        runCatching {
            check(currentUser() == user && user.isNotBlank())
            db.transaction {
                val next = transform(read(user))
                write(user, next)
                afterCommit { if (currentUser() == user) _sessions.value = next }
            }
            _errorKey.value = null
            true
        }.getOrElse { _errorKey.value = SAVE_FAILED; false }

    private fun currentUser(): String = db.syncEventQueries.currentUser().executeAsOneOrNull().orEmpty()
    /** Changes even when the final session is removed, so a new start is a fresh action. */
    fun generation(): Long = db.nativeSurfaceQueries.selectOne("session-generation:${currentUser()}")
        .executeAsOneOrNull()?.toLongOrNull() ?: 0
    private fun key(user: String): String = "session:$user:v1"
    private fun read(user: String): List<ActiveSurfaceSession> =
        db.nativeSurfaceQueries.selectOne(key(user)).executeAsOneOrNull()?.let { json.decodeFromString(serializer, it) }.orEmpty()
    private fun write(user: String, sessions: List<ActiveSurfaceSession>) {
        val payload = json.encodeToString(serializer, sessions)
        if (db.nativeSurfaceQueries.selectOne(key(user)).executeAsOneOrNull() == payload) return
        db.nativeSurfaceQueries.put(key(user), payload)
        val generationKey = "session-generation:$user"
        val previous = db.nativeSurfaceQueries.selectOne(generationKey).executeAsOneOrNull()?.toLongOrNull() ?: 0
        db.nativeSurfaceQueries.put(generationKey, (previous + 1).toString())
    }

    private companion object {
        const val SAVE_FAILED = "surfaces.session.save_failed"
        const val COMPLETION_RETENTION_MS = 60 * 60 * 1_000L
        const val PROGRESS_LIFETIME_MS = 2 * 60 * 60 * 1_000L
        const val MAX_CHECKPOINT = 256 * 1_024
        const val MAX_PROGRESS = 100_000
    }
}
