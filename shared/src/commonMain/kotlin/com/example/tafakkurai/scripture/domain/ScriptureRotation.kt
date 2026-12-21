package com.example.tafakkurai.scripture.domain

import kotlin.random.Random

/**
 * Which reference the rotation shows next.
 *
 * Pure and platform-free so the behaviour readers actually notice — "it keeps showing me the
 * same verse" — is provable in a unit test rather than observed by hand on a device.
 *
 * The rule is one sentence: never repeat anything in the recent window, unless honouring that
 * window would leave nothing to show, in which case repeat the oldest thing available. A pool
 * of twelve hadith and a window of eight must still produce a hadith, and must never produce
 * the one just dismissed.
 */
object ScriptureRotation {

    /** How many of the most recent references a refresh refuses to repeat. */
    const val AYAH_WINDOW: Int = 50
    const val HADITH_WINDOW: Int = 6

    fun windowFor(kind: ScriptureKind): Int = when (kind) {
        ScriptureKind.AYAH -> AYAH_WINDOW
        ScriptureKind.HADITH -> HADITH_WINDOW
    }

    /**
     * @param pool every reference that can be shown, in a stable order.
     * @param recent what was shown, most recent first.
     * @param window how many of [recent] to avoid; clamped so a small pool still rotates.
     */
    fun pick(
        pool: List<String>,
        recent: List<String>,
        window: Int,
        random: Random = Random.Default,
    ): String? {
        if (pool.isEmpty()) return null
        if (pool.size == 1) return pool.single()
        // Leave at least one candidate: a window wider than the pool would exclude everything
        // and silently freeze the rotation on whatever was shown last.
        val avoid = recent.take(window.coerceAtMost(pool.size - 1)).toSet()
        val candidates = pool.filterNot { it in avoid }
        // `recent` can hold references no longer in the pool — a translation evicted from the
        // cache, a hadith retired from the library — so the filter can still empty the list.
        val usable = candidates.ifEmpty { pool.filterNot { it == recent.firstOrNull() } }
        return usable.ifEmpty { pool }.random(random)
    }
}
