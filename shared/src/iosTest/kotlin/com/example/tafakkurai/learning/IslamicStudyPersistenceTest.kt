package com.example.tafakkurai.learning

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.db.createTafakkurDb
import com.example.tafakkurai.learning.data.IslamicStudyStore
import com.example.tafakkurai.learning.domain.IslamicStudyCatalog
import com.example.tafakkurai.learning.domain.StudyCommand
import com.example.tafakkurai.learning.domain.StudyKind
import com.example.tafakkurai.sync.ActivityLog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IslamicStudyPersistenceTest {
    @Test
    fun sourceStartReviewsOutboxAndReloadKeepOneFactPerAction() = withDatabase { db, _, activity ->
        val category = IslamicStudyCatalog.category(StudyKind.ARABIC, "names")!!
        val store = IslamicStudyStore(db, activity, localDate = { DAY })
        assertTrue(store.start(category, command(1)))
        assertTrue(store.start(category, command(2)))
        assertEquals(1, db.islamicStudyQueries.selectStarts().executeAsList().size)
        assertEquals(1, activity.events.value.size)

        category.items.forEachIndexed { index, item ->
            assertTrue(store.review(category, item.id, true, command(index + 3)))
        }
        assertTrue(store.review(category, category.items.last().id, true, command(6)))
        assertEquals(4, activity.events.value.size)
        assertEquals(1, activity.events.value.count { it.type == "study_completed" })
        assertEquals(4L, db.syncEventQueries.pendingCount("").executeAsOne())
        assertTrue(activity.todayPlan(DAY).single().completed)
        assertEquals(1_000L, activity.todayPlan(DAY).single().occurredAt)

        val reloaded = IslamicStudyStore(db, activity, localDate = { DAY })
        assertEquals(category.items.map { it.id }.toSet(), reloaded.progress.getValue("arabic:names").reviewedToday)
        assertTrue(reloaded.start(category, command(7, NEXT_DAY)))
        assertEquals(2, db.islamicStudyQueries.selectStarts().executeAsList().size)
        assertFalse(activity.todayPlan(NEXT_DAY).single().completed)
        assertEquals(emptySet(), reloaded.progress.getValue("arabic:names").reviewedToday)
        assertEquals(3, reloaded.progress.getValue("arabic:names").completedItemIds.size)
    }

    @Test
    fun failedActivityAppendRollsBackSourceAndOutbox() = withDatabase { db, driver, activity ->
        driver.execute(null, "CREATE TRIGGER reject_test_activity BEFORE INSERT ON activityEvent BEGIN SELECT RAISE(ABORT, 'test failure'); END", 0).value
        val store = IslamicStudyStore(db, activity, localDate = { DAY })
        assertFalse(store.start(IslamicStudyCatalog.categories.first(), command(1)))
        assertTrue(db.islamicStudyQueries.selectStarts().executeAsList().isEmpty())
        assertTrue(activity.events.value.isEmpty())
        assertEquals(0L, db.syncEventQueries.pendingCount("").executeAsOne())
    }

    @Test
    fun outerTransactionRollbackNeverPublishesAnActivity() = withDatabase { db, _, activity ->
        runCatching {
            db.transaction {
                assertTrue(activity.record("test", "recorded", eventId = command(1).id))
                assertTrue(activity.events.value.isEmpty())
                error("source write failed")
            }
        }
        assertTrue(activity.events.value.isEmpty())
        assertTrue(db.activityEventQueries.selectRecent(10).executeAsList().isEmpty())
        assertEquals(0L, db.syncEventQueries.pendingCount("").executeAsOne())
    }

    @Test
    fun durablePlanRetainsStartAfterObservableHistoryWindowFills() = withDatabase { db, _, activity ->
        val store = IslamicStudyStore(db, activity, localDate = { DAY })
        assertTrue(store.start(IslamicStudyCatalog.categories.first(), command(1)))
        db.transaction {
            repeat(1_001) { index ->
                assertTrue(activity.record(
                    "diagnostics", "screen_viewed", eventId = command(index + 2).id,
                    occurredAtOverride = (index + 2) * 1_000L,
                ))
            }
        }
        assertFalse(activity.events.value.any { it.type == "study_started" })
        assertEquals(1_000L, activity.todayPlan(DAY).single().occurredAt)
        assertFalse(activity.todayPlan(DAY).single().completed)
    }

    private fun withDatabase(block: (TafakkurDb, NativeSqliteDriver, ActivityLog) -> Unit) {
        val driver = NativeSqliteDriver(TafakkurDb.Schema, "islamic-study-test", onConfiguration = { it.copy(inMemory = true) })
        try {
            val db = createTafakkurDb(driver)
            val activity = ActivityLog(db, now = { 1_000L }, timezone = { "Asia/Tashkent" }, localDate = { DAY })
            block(db, driver, activity)
        } finally { driver.close() }
    }

    private fun command(index: Int, day: String = DAY) = StudyCommand(
        "00000000-0000-4000-8000-${index.toString().padStart(12, '0')}", index * 1_000L, day, "Asia/Tashkent",
    )

    private companion object {
        const val DAY = "2026-09-05"
        const val NEXT_DAY = "2026-09-06"
    }
}
