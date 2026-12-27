package com.example.tafakkurai.prayer

import androidx.compose.runtime.mutableStateMapOf
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.flashcards.epochMillis
import com.example.tafakkurai.prayer.qaza.PrayerDayRecord
import com.example.tafakkurai.prayer.qaza.QazaCalendar
import com.example.tafakkurai.spiritual.shiftDateKey
import com.example.tafakkurai.sync.ActivityLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The five obligatory prayers, in day order. */
val PRAYER_KEYS = listOf("fajr", "dhuhr", "asr", "maghrib", "isha")

/**
 * The state a salah can be in for a given day. [id] matches the existing `PRAYER_STATES`
 * / tracker vocabulary so the ring, card and tracker all render from one enum. Tapping a
 * prayer of today walks [CYCLE]: not-prayed → on-time → jamaat → not-prayed. An elapsed day
 * also offers [QADA]: a missed prayer made up later. A past prayer left at [NONE] is qazo.
 */
enum class PrayerMark(val id: String) {
    NONE("upcoming"),
    ONTIME("ontime"),
    JAMAAT("jamaat"),
    QADA("qada");

    fun next(): PrayerMark = CYCLE[(CYCLE.indexOf(this).coerceAtLeast(0) + 1) % CYCLE.size]

    companion object {
        val CYCLE = listOf(NONE, ONTIME, JAMAAT)

        /** What a prayer of an elapsed day can be recorded as, in menu order. */
        val PAST_DAY_CHOICES = listOf(ONTIME, JAMAAT, QADA, NONE)

        fun from(id: String?): PrayerMark = entries.firstOrNull { it.id == id } ?: NONE
    }
}

/** Today's local calendar day as "yyyy-MM-dd", from the device clock. */
fun deviceDateKey(): String {
    val d = deviceDate(0)
    fun p(n: Int) = if (n < 10) "0$n" else "$n"
    return "${d.year}-${p(d.month)}-${p(d.day)}"
}

/**
 * Local-first, observable source of truth for prayer completion. Backed by SQLDelight
 * ([com.example.tafakkurai.db.prayerMark]) so a mark survives restarts, and mirrored in a
 * Compose [mutableStateMapOf] so every screen that reads today's marks — the hero ring button,
 * the Today card, the prayer tracker — recomposes the instant any one of them changes it.
 * Elapsed days are read from SQL on demand; [revision] ticks after every committed change
 * (local or pulled) so history screens know to re-read.
 *
 * A single Koin instance is shared app-wide, which is what makes the surfaces agree.
 * Each change commits the mark row and its immutable activity in one transaction; observable
 * state is changed only after that transaction succeeds.
 *
 * ### Daily qazo summary
 * Once per elapsed day (within [QazaCalendar.SUMMARY_WINDOW_DAYS]) a `prayer_day_closed` fact is
 * recorded with that day's missed prayers, and travels to the backend through the normal activity
 * outbox. It is written only after [historySynced] reports a pull that reached the server's head:
 * a freshly signed-in device has an empty table until its history is restored, and summarising
 * that would report five false qazo for every day.
 */
class PrayerMarkStore(
    private val db: TafakkurDb,
    private val todayKey: () -> String = ::deviceDateKey,
    private val now: () -> Long = ::epochMillis,
    private val activity: ActivityLog? = null,
    remoteChanges: Flow<Set<String>> = emptyFlow(),
    historySynced: Flow<Long> = emptyFlow(),
    scope: CoroutineScope? = null,
) {
    private val q get() = db.prayerMarkQueries

    /** prayerKey → mark for [loadedFor]. Absent key = [PrayerMark.NONE]. */
    private val marks = mutableStateMapOf<String, PrayerMark>()
    private var loadedFor = ""
    private val summaryGate = Mutex()

    private val _revision = MutableStateFlow(0L)

    /** Increments after every committed change to any day's marks. */
    val revision: StateFlow<Long> = _revision.asStateFlow()

    init {
        refresh()
        scope?.launch(start = CoroutineStart.UNDISPATCHED) {
            remoteChanges.collect { tables ->
                if (tables.any(REMOTE_TABLES::contains)) refresh()
            }
        }
        scope?.launch {
            historySynced.collect { syncedAt ->
                if (syncedAt > 0L) summaryGate.withLock { summariseElapsedDays() }
            }
        }
    }

    /**
     * Reload today's marks from the DB. Call on app-resume / date rollover / after a pull. DB
     * access is guarded so a pre-migration install (table not created yet) degrades to
     * in-memory marks for the session instead of crashing — reinstall/clear-data restores it.
     */
    fun refresh() {
        val key = todayKey()
        val loaded = runCatching {
            q.selectByDate(key).executeAsList().associate { row -> row.prayer to PrayerMark.from(row.state) }
        }.getOrNull()
        if (loaded != null || key != loadedFor) {
            marks.clear()
            loaded?.let(marks::putAll)
        }
        loadedFor = key
        _revision.value += 1
    }

    /** Today's local date as this store sees it. */
    fun today(): String = todayKey()

    /** Observed read — a composable calling this recomposes when the mark changes. */
    fun stateOf(prayer: String): PrayerMark = marks[prayer] ?: PrayerMark.NONE

    /** One day's marks. Today comes from the observed mirror; other days from SQL. */
    fun dayRecord(date: String): PrayerDayRecord {
        if (date == todayKey()) {
            if (date != loadedFor) refresh()
            return PrayerDayRecord(date, PRAYER_KEYS.associateWith(::stateOf).filterValues { it != PrayerMark.NONE })
        }
        return records(date, date)[date] ?: PrayerDayRecord.empty(date)
    }

    /** Every recorded day in `[from, to]`. Days with nothing recorded are absent. */
    fun records(from: String, to: String): Map<String, PrayerDayRecord> = runCatching {
        q.selectBetween(from, to).executeAsList()
            .groupBy { it.dateKey }
            .mapValues { (date, rows) ->
                PrayerDayRecord(
                    date,
                    rows.filter { it.prayer in PRAYER_KEYS }
                        .associate { it.prayer to PrayerMark.from(it.state) }
                        .filterValues { it != PrayerMark.NONE },
                )
            }
    }.getOrDefault(emptyMap())

    /**
     * The first day this account recorded a prayer, or null when it never has. A mark that was
     * later cleared still counts through its immutable fact, so an undo cannot move the start.
     */
    fun trackingStart(): String? {
        val fromMarks = runCatching { q.selectEarliestDate().executeAsOneOrNull()?.earliest }.getOrNull()
        val fromEvents = runCatching {
            db.activityEventQueries.earliestFeatureDate(FEATURE).executeAsOneOrNull()?.earliest
        }.getOrNull()
        return listOfNotNull(fromMarks, fromEvents).filter(DATE_PATTERN::matches).minOrNull()
    }

    /** Advance a prayer through today's cycle and write through to the DB. No-op for blanks. */
    fun cycle(prayer: String) {
        val prayerKey = prayer.trim().lowercase()
        if (prayerKey.isBlank()) return
        val key = todayKey()
        if (key != loadedFor) refresh()
        setMark(prayerKey, stateOf(prayerKey).next())
    }

    /**
     * Explicit set semantics make repeated native widget actions safe.
     *
     * [date] defaults to today; an elapsed day may be corrected or have a missed prayer made up.
     * The activity is attributed to *today* — the day the user acted — with the prayer's own day
     * in its `date` property, so a late correction cannot back-fill an earlier day's streak, and
     * making up a qazo counts as today's worship.
     */
    fun setMark(prayer: String, next: PrayerMark, date: String = todayKey()): Boolean {
        val prayerKey = prayer.trim().lowercase()
        if (prayerKey !in PRAYER_KEYS) return false
        val key = todayKey()
        if (!DATE_PATTERN.matches(date) || date > key) return false
        if (key != loadedFor) refresh()
        val previous = if (date == key) stateOf(prayerKey) else dayRecord(date).markOf(prayerKey)
        if (previous == next) return true
        val stamp = now()
        val persisted = runCatching {
            db.transaction {
                if (next == PrayerMark.NONE) {
                    q.deleteMark(date, prayerKey)
                } else {
                    q.upsert(date, prayerKey, next.id, stamp)
                }
                check(
                    activity?.record(
                        feature = FEATURE,
                        type = "prayer_mark_changed",
                        properties = buildJsonObject {
                            put("date", date)
                            put("prayer", prayerKey)
                            put("state", next.eventState)
                            put("previous_state", previous.eventState)
                        },
                        entityId = "prayer:$date:$prayerKey",
                        occurredAtOverride = stamp,
                        localDateOverride = key,
                    ) ?: true,
                ) { "Could not append prayer ActivityEvent" }
            }
        }.isSuccess
        if (!persisted) return false
        if (date == key) {
            if (next == PrayerMark.NONE) marks.remove(prayerKey) else marks[prayerKey] = next
        }
        _revision.value += 1
        return true
    }

    /**
     * Records one `prayer_day_closed` fact for every elapsed, tracked day in the summary window
     * that has none yet. Safe to call repeatedly: a day with a summary — recorded here or pulled
     * from another device — is skipped.
     */
    internal fun summariseElapsedDays(): Int {
        val log = activity ?: return 0
        val today = todayKey()
        val start = trackingStart() ?: return 0
        val windowStart = maxOf(start, shiftDateKey(today, -QazaCalendar.SUMMARY_WINDOW_DAYS) ?: return 0)
        val summarised = runCatching {
            db.activityEventQueries.selectFeatureTypeDates(FEATURE, DAY_CLOSED, windowStart).executeAsList().toSet()
        }.getOrElse { return 0 }
        val pending = QazaCalendar.daysToSummarise(today, start, summarised)
        if (pending.isEmpty()) return 0
        val history = records(pending.first(), pending.last())
        var recorded = 0
        for (date in pending) {
            val day = history[date] ?: PrayerDayRecord.empty(date)
            val stamp = now()
            val ok = log.record(
                feature = FEATURE,
                type = DAY_CLOSED,
                properties = buildJsonObject {
                    put("date", date)
                    put("missed", buildJsonArray { day.missed.forEach { add(JsonPrimitive(it)) } })
                    put("missed_count", day.missed.size)
                    put("qada_count", day.madeUp.size)
                    put("prayed_count", day.prayedInTime)
                },
                entityId = "prayer-day:$date",
                source = SYSTEM_SOURCE,
                occurredAtOverride = stamp,
                localDateOverride = date,
            )
            if (ok) recorded++
        }
        return recorded
    }

    private companion object {
        const val FEATURE = "prayer"
        const val DAY_CLOSED = "prayer_day_closed"

        /** Derived facts are not user actions: the backend must not count them toward a streak. */
        const val SYSTEM_SOURCE = "system"
        val REMOTE_TABLES = setOf("prayerMark", "activityEvent")
        val DATE_PATTERN = Regex("\\d{4}-\\d{2}-\\d{2}")
    }
}

/** Wire value: `none` for a cleared mark (older clients sent the UI token `upcoming`). */
private val PrayerMark.eventState: String get() = if (this == PrayerMark.NONE) "none" else id
