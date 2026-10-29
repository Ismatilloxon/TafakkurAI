package com.example.tafakkurai.progression

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.db.createTafakkurDb
import com.example.tafakkurai.progression.data.LocalProgressionRepository
import kotlin.test.Test
import kotlin.test.assertEquals

class LocalProgressionPersistenceTest {
    @Test
    fun progressionReadsAllHistoryBeyondObservableWindowAcrossEqualTimePageBoundaries() {
        val driver = NativeSqliteDriver(TafakkurDb.Schema, "local-progression-test", onConfiguration = { it.copy(inMemory = true) })
        try {
            val db = createTafakkurDb(driver)
            db.transaction {
                repeat(1_100) { index ->
                    db.activityEventQueries.insertEvent("event-${index.toString().padStart(5, '0')}", "", "learn",
                        "lesson_completed", "lesson-$index", 1_000L, "2026-09-08", "Asia/Tashkent", "user", 1L, "{}")
                }
            }
            val repository = LocalProgressionRepository(db, { "2026-09-08" })
            assertEquals(22_000L, repository.detailedSnapshot().totalXp)
            assertEquals(1, repository.snapshot().streak)
            assertEquals(1_000L, db.activityEventQueries.selectRecent(1000).executeAsList().size.toLong())
            assertEquals(repository.snapshot(), LocalProgressionRepository(db, { "2026-09-08" }).snapshot())
            db.activityEventQueries.insertEvent("other-account", "other", "learn", "lesson_completed", "other-lesson",
                1_001L, "2026-09-08", "Asia/Tashkent", "user", 1L, "{}")
            assertEquals(22_000L, repository.detailedSnapshot().totalXp)
            assertEquals(20L, LocalProgressionRepository(db, { "2026-09-08" }, { "other" }).detailedSnapshot().totalXp)
        } finally { driver.close() }
    }
}
