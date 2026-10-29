package com.example.tafakkurai.ai.data

import com.example.tafakkurai.ai.domain.LocalActivityContext
import com.example.tafakkurai.ai.domain.LocalActivityCount
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.habits.dateKeyOf
import com.example.tafakkurai.habits.dayNumberOfKey
import com.example.tafakkurai.prayer.deviceDateKey

class SqlLocalActivityContext(
    private val db: TafakkurDb,
    private val ownerId: () -> String,
    private val today: () -> String = ::deviceDateKey,
) : LocalActivityContext {
    override fun counts(): List<LocalActivityCount> {
        val end = today()
        val start = dayNumberOfKey(end)?.let { dateKeyOf(it - 6) } ?: return emptyList()
        return db.localAiQueries.activityCounts(ownerId(), start, end).executeAsList().map {
            LocalActivityCount(it.feature, it.eventCount, start, end)
        }
    }
}
