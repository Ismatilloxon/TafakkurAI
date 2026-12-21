package com.example.tafakkurai.scripture.data

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.flashcards.epochMillis
import com.example.tafakkurai.scripture.domain.AyahReading
import com.example.tafakkurai.scripture.domain.HadithReading
import com.example.tafakkurai.scripture.domain.ScriptureBookmark
import com.example.tafakkurai.scripture.domain.ScriptureKind
import com.example.tafakkurai.sync.ActivityLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Verses and hadith the reader kept.
 *
 * One source of truth for every surface that shows them — the in-app cards, both native home
 * screen widgets and the lock screen accessories all read these rows, so a verse bookmarked
 * from a widget is already bookmarked when the app opens.
 *
 * A bookmark is a user action, so it is appended to [ActivityLog] in the same transaction as
 * the row: the backend projection, Today's plan and the reader's own history all derive from
 * that event, and a replay of it is a no-op because the row is keyed by the reference.
 *
 * Removal tombstones rather than deletes. Two devices offline at once would otherwise resolve
 * an un-bookmark and a bookmark by whichever row synced last, and the reader would watch a
 * verse they removed come back.
 */
@Stable
class ScriptureBookmarkStore(
    private val db: TafakkurDb,
    private val activity: ActivityLog,
    private val now: () -> Long = ::epochMillis,
    remoteChanges: Flow<Set<String>> = emptyFlow(),
    scope: CoroutineScope? = null,
) {
    /** Compose state so a card re-renders the moment any surface changes a bookmark. */
    var bookmarks: List<ScriptureBookmark> by mutableStateOf(load())
        private set

    init {
        // A pull that touched the bookmark table must move every card already on screen.
        scope?.launch(start = CoroutineStart.UNDISPATCHED) {
            remoteChanges.collect { tables -> if (ENTITY in tables || ACTIVITY in tables) reload() }
        }
    }

    fun reload() { bookmarks = load() }

    fun isBookmarked(reference: String): Boolean = bookmarks.any { it.reference == reference }

    fun of(kind: ScriptureKind): List<ScriptureBookmark> = bookmarks.filter { it.kind == kind }

    /**
     * Adds or removes one bookmark and records the matching activity.
     *
     * Returns the state the reference ended in, so a caller that optimistically flipped an icon
     * can settle on the truth instead of assuming the write landed.
     */
    fun toggle(reference: String, kind: ScriptureKind): Boolean {
        val currently = isBookmarked(reference)
        return if (currently) { remove(reference, kind); false } else { add(reference, kind); true }
    }

    fun add(reference: String, kind: ScriptureKind) = write(reference, kind, removed = false)

    fun remove(reference: String, kind: ScriptureKind) = write(reference, kind, removed = true)

    private fun write(reference: String, kind: ScriptureKind, removed: Boolean) {
        if (!isValid(reference, kind)) return
        val stamp = now()
        val existing = db.scriptureQueries.selectBookmark(reference).executeAsOneOrNull()
        // An out-of-order arrival must not undo a newer decision made on this device.
        if (existing != null && existing.updatedAt > stamp) return
        if (existing != null && (existing.removed == 1L) == removed) return
        db.transaction {
            db.scriptureQueries.putBookmark(
                reference = reference,
                kind = kind.id,
                removed = if (removed) 1L else 0L,
                createdAt = existing?.createdAt ?: stamp,
                updatedAt = stamp,
            )
        }
        activity.record(
            feature = FEATURE,
            type = if (removed) "scripture_bookmark_removed" else "scripture_bookmark_added",
            properties = buildJsonObject {
                put("kind", kind.id)
                put("reference", reference)
            },
            entityId = reference,
            occurredAtOverride = stamp,
        )
        reload()
    }

    /** Never store a reference the deep link layer would later refuse to open. */
    private fun isValid(reference: String, kind: ScriptureKind): Boolean = when (kind) {
        ScriptureKind.AYAH -> AyahReading.parse(reference) != null
        ScriptureKind.HADITH -> HadithReading.parse(reference) != null
    }

    private fun load(): List<ScriptureBookmark> =
        db.scriptureQueries.selectBookmarks().executeAsList().mapNotNull { row ->
            ScriptureKind.fromId(row.kind)?.let { kind ->
                ScriptureBookmark(row.reference, kind, row.createdAt)
            }
        }

    private companion object {
        const val FEATURE = "scripture"
        const val ENTITY = "scriptureBookmark"
        const val ACTIVITY = "activityEvent"
    }
}
