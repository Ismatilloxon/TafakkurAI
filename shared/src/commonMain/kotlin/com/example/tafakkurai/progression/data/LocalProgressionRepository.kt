package com.example.tafakkurai.progression.data

import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.prayer.deviceDateKey
import com.example.tafakkurai.progression.domain.LocalProgressionAccumulator
import com.example.tafakkurai.progression.domain.LocalProgressionSnapshot
import com.example.tafakkurai.progression.domain.ProgressionActivity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import uz.tafakkur.domain.model.Gamification

/** Derives progression directly from local immutable events. No HTTP or second XP store. */
class LocalProgressionRepository(
    private val db: TafakkurDb,
    private val today: () -> String = ::deviceDateKey,
    private val ownerId: () -> String = { db.appPrefQueries.selectOne(com.example.tafakkurai.AppPrefs.USER_ID).executeAsOneOrNull().orEmpty() },
) {
    fun snapshot(): Gamification = detailedSnapshot().gamification

    fun detailedSnapshot(): LocalProgressionSnapshot {
        val owner = ownerId()
        val accumulator = LocalProgressionAccumulator()
        var afterTime = 0L
        var afterId = ""
        db.transaction {
            while (true) {
                val page = db.localProgressionQueries.selectProgressionPage(owner, afterTime, afterId).executeAsList()
                if (page.isEmpty()) break
                page.forEach { row ->
                    val properties = runCatching { Json.parseToJsonElement(row.properties) as? JsonObject }.getOrNull()
                        ?.mapNotNull { (key, value) -> (value as? JsonPrimitive)?.let { key to it.content } }?.toMap().orEmpty()
                    accumulator.add(ProgressionActivity(row.id, row.feature, row.type, row.entityId, row.localDate, properties))
                }
                afterTime = page.last().occurredAt
                afterId = page.last().id
                if (page.size < 256) break
            }
        }
        check(owner == ownerId())
        return accumulator.snapshot(today())
    }
}
