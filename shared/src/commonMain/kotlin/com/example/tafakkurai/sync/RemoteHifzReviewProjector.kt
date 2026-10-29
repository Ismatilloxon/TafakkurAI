package com.example.tafakkurai.sync

import com.example.tafakkurai.quran.ayahCountOf
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** A read-only view of API grades: replaying facts never creates cards, counters or outbox rows. */
internal object RemoteHifzReviewProjector {
    data class Event(
        val id: String,
        val userId: String,
        val type: String,
        val entityId: String,
        val occurredAt: Long,
        val source: String,
        val schemaVersion: Long,
        val properties: String,
    )

    data class Review(
        val id: String,
        val surah: Int,
        val ayah: Int,
        val occurredAt: Long,
        val rating: Int,
        val state: Int,
        val stability: Double,
        val difficulty: Double,
        val due: Long,
    )

    fun project(events: List<Event>, ownerId: String, at: Long): List<Review> {
        if (ownerId.isBlank()) return emptyList()
        var clearedAt = 0L
        val removedSurahs = mutableMapOf<Int, Long>()
        val removedAyahs = mutableMapOf<Pair<Int, Int>, Long>()
        val reviews = mutableListOf<Review>()
        for (event in events) {
            if (event.userId != ownerId || event.occurredAt !in 1L..at) continue
            if (event.type == "hifz_cleared") {
                clearedAt = maxOf(clearedAt, event.occurredAt)
                continue
            }
            val properties = runCatching {
                syncJson.parseToJsonElement(event.properties) as? JsonObject
            }.getOrNull() ?: continue
            val surah = properties.integer("surah")?.takeIf { it in 1L..114L }?.toInt() ?: continue
            if (event.type == "surah_removed") {
                removedSurahs[surah] = maxOf(removedSurahs[surah] ?: 0L, event.occurredAt)
                continue
            }
            val ayah = properties.integer("ayah")?.takeIf { it in 1L..ayahCountOf(surah).toLong() }?.toInt() ?: continue
            if (event.type == "ayah_removed") {
                val ref = surah to ayah
                removedAyahs[ref] = maxOf(removedAyahs[ref] ?: 0L, event.occurredAt)
                continue
            }
            if (event.type != "ayah_reviewed" || event.source != "api" || event.schemaVersion != 1L ||
                !UUID.matches(event.id) || event.entityId != "$surah:$ayah" ||
                properties.integer("reviewed_at") != event.occurredAt) continue
            val rating = properties.integer("rating")?.takeIf { it in 1L..4L }?.toInt() ?: continue
            val state = properties.integer("state")?.takeIf { it in 0L..3L }?.toInt() ?: continue
            val stability = properties.number("stability")?.takeIf { it >= 0.0 } ?: continue
            val difficulty = properties.number("difficulty")?.takeIf { it >= 0.0 } ?: continue
            val due = properties.integer("due")?.takeIf { it > 0L } ?: continue
            reviews += Review(event.id, surah, ayah, event.occurredAt, rating, state, stability, difficulty, due)
        }
        return reviews.filter {
            it.occurredAt > maxOf(clearedAt, removedSurahs[it.surah] ?: 0L,
                removedAyahs[it.surah to it.ayah] ?: 0L)
        }.groupBy { Triple(it.surah, it.ayah, it.occurredAt) }.values.mapNotNull { grades ->
            // The API's semantic identity is reference + instant. Conflicting versions of
            // that identity provide no trustworthy label; identical deliveries count once.
            grades.takeIf { rows -> rows.map { it.copy(id = "") }.distinct().size == 1 }
                ?.minByOrNull { it.id }
        }.sortedWith(compareBy<Review> { it.occurredAt }.thenBy { it.id })
    }

    private fun JsonObject.integer(name: String): Long? =
        (get(name) as? JsonPrimitive)?.takeUnless { it.isString }?.content?.toLongOrNull()

    private fun JsonObject.number(name: String): Double? =
        (get(name) as? JsonPrimitive)?.takeUnless { it.isString }?.content?.toDoubleOrNull()?.takeIf { it.isFinite() }

    private val UUID = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
}
