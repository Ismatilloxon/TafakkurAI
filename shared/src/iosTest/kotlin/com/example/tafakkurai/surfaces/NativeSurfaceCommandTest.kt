package com.example.tafakkurai.surfaces

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.db.createTafakkurDb
import com.example.tafakkurai.adhkar.AdhkarStore
import com.example.tafakkurai.balance.BalanceCalculator
import com.example.tafakkurai.dhikr.DhikrStore
import com.example.tafakkurai.gratitude.GratitudeStore
import com.example.tafakkurai.habits.HabitSlot
import com.example.tafakkurai.habits.HabitStatus
import com.example.tafakkurai.habits.HabitStore
import com.example.tafakkurai.i18n.LanguageStore
import com.example.tafakkurai.integration.ActivityIntegrationCoordinator
import com.example.tafakkurai.learning.data.QuranQuizStore
import com.example.tafakkurai.location.PrayerLocationManager
import com.example.tafakkurai.prayer.LocationPrayerScheduleRepository
import com.example.tafakkurai.prayer.PrayerMark
import com.example.tafakkurai.prayer.PrayerMarkStore
import com.example.tafakkurai.prayer.deviceDateKey
import com.example.tafakkurai.prayer.deviceTimeZoneId
import com.example.tafakkurai.quran.QuranProgressStore
import com.example.tafakkurai.spiritual.SqlAdhkarPersistence
import com.example.tafakkurai.spiritual.SqlDhikrPersistence
import com.example.tafakkurai.spiritual.SqlDhikrWriteTransaction
import com.example.tafakkurai.spiritual.SqlPrefPersistence
import com.example.tafakkurai.spiritual.SqlQuranPersistence
import com.example.tafakkurai.surfaces.data.SurfaceCommandHandler
import com.example.tafakkurai.surfaces.data.SurfaceSnapshotFactory
import com.example.tafakkurai.surfaces.data.SurfacePrayerTime
import com.example.tafakkurai.surfaces.data.stableCommandId
import com.example.tafakkurai.surfaces.domain.SurfaceCommand
import com.example.tafakkurai.surfaces.session.SurfaceSessionRepository
import com.example.tafakkurai.surfaces.session.domain.commandVersion
import com.example.tafakkurai.sync.ActivityLog
import com.example.tafakkurai.tasks.data.TaskStore
import com.example.tafakkurai.tasks.domain.CreateTaskCommand
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** End-to-end local boundary: widget command -> source row -> immutable event -> receipt. */
class NativeSurfaceCommandTest {
    @Test fun taskCompletionReplaysOnceAndCreatesConnectedPlanState() = fixture { f ->
        val task = assertNotNull(f.tasks.create(CreateTaskCommand("QA task", dueDate = DATE)))
        val command = f.command("task_complete", task.id, task.statusChangedAt.toString())
        repeat(3) { assertTrue(f.execute(command)) }
        assertTrue(assertNotNull(f.tasks.byId(task.id)).completed)
        assertEquals(1, f.activity.events.value.count { it.type == "task_completion_changed" })
        assertEquals(1, f.activity.todayPlan(DATE).count { it.completed && it.route == "do" })
        assertNotNull(f.db.nativeSurfaceQueries.selectOne(f.receipt(command)).executeAsOneOrNull())
    }

    @Test fun sixDimensionBalanceUsesRecordedProductivityAndReversesAnUndo() = fixture { f ->
        assertEquals(setOf("spiritual", "physical", "social", "educational", "financial", "productivity"),
            f.balance.current().map { it.key }.toSet())
        assertNull(f.balance.current().single { it.key == "productivity" }.value)
        assertNull(f.balance.current().single { it.key == "financial" }.value)
        assertNull(f.balance.current().single { it.key == "physical" }.value)
        val task = assertNotNull(f.tasks.create(CreateTaskCommand("Recorded work", dueDate = DATE)))
        assertNull(f.balance.input().productivityActivitiesToday, "An uncompleted intention is not completed work")
        f.stamp++
        val complete = f.command("task_complete", task.id, task.statusChangedAt.toString())
        repeat(3) { assertTrue(f.execute(complete)) }
        assertEquals(1, f.balance.input().productivityActivitiesToday)
        val score = assertNotNull(f.balance.current().single { it.key == "productivity" }.value)
        assertTrue(score > 0f && score <= 1f)
        f.stamp++
        assertTrue(f.tasks.setCompleted(task.id, false))
        assertNull(f.balance.input().productivityActivitiesToday)
        assertNull(f.balance.current().single { it.key == "productivity" }.value)
    }

    @Test fun taskSourceAndProjectionStayOrderedWithRepeatedAndBackwardClock() = fixture { f ->
        val task = assertNotNull(f.tasks.create(CreateTaskCommand("Clock regression", dueDate = DATE)))
        var lastTime = task.statusChangedAt
        repeat(4) { index ->
            f.stamp -= 1_000 // The source action order must not depend on wall-clock monotonicity.
            val expectedCompleted = index % 2 == 0
            assertTrue(f.tasks.setCompleted(task.id, expectedCompleted))
            val source = assertNotNull(f.tasks.byId(task.id))
            assertTrue(source.statusChangedAt > lastTime)
            assertEquals(task.updatedAt, source.updatedAt, "A status change must not move the content clock")
            lastTime = source.statusChangedAt
            assertEquals(expectedCompleted, f.activity.todayPlan(DATE).single { it.route == "do" }.completed)
            assertEquals(source.statusChangedAt, f.activity.events.value.first { it.type == "task_completion_changed" }.occurredAt)
        }
        assertTrue(f.tasks.delete(task.id))
        assertTrue(f.activity.events.value.first { it.type == "task_deleted" }.occurredAt > lastTime)
        assertTrue(f.activity.todayPlan(DATE).none { it.route == "do" })
    }

    @Test fun conflictingReplayCannotChangeAnotherEntity() = fixture { f ->
        val first = assertNotNull(f.tasks.create(CreateTaskCommand("First", dueDate = DATE)))
        f.stamp++
        val second = assertNotNull(f.tasks.create(CreateTaskCommand("Second", dueDate = DATE)))
        val command = f.command("task_complete", first.id, first.statusChangedAt.toString())
        assertTrue(f.execute(command))
        assertFalse(f.execute(command.copy(entityId = second.id, value = second.statusChangedAt.toString())))
        assertFalse(assertNotNull(f.tasks.byId(second.id)).completed)
    }

    @Test fun accountDateAndTaskRevisionRejectStaleNativeCommands() = fixture { f ->
        val task = assertNotNull(f.tasks.create(CreateTaskCommand("Task", dueDate = DATE)))
        val command = f.command("task_complete", task.id, task.statusChangedAt.toString())
        assertFalse(f.execute(command, owner = "other"))
        assertFalse(f.execute(command, owner = ""))
        assertFalse(f.execute(command, date = "2026-10-14"))
        assertFalse(f.execute(command.copy(value = (task.statusChangedAt - 1).toString())))
        assertFalse(assertNotNull(f.tasks.byId(task.id)).completed)
        assertNull(f.db.nativeSurfaceQueries.selectOne(f.receipt(command)).executeAsOneOrNull())
    }

    @Test fun deletedOrOtherDayTasksCannotBeCompletedFromCachedWidget() = fixture { f ->
        val yesterday = assertNotNull(f.tasks.create(CreateTaskCommand("Yesterday", dueDate = "2026-10-12")))
        assertFalse(f.execute(f.command("task_complete", yesterday.id, yesterday.statusChangedAt.toString())))
        val task = assertNotNull(f.tasks.create(CreateTaskCommand("Deleted", dueDate = DATE)))
        val command = f.command("task_complete", task.id, task.statusChangedAt.toString())
        assertTrue(f.tasks.delete(task.id))
        assertFalse(f.execute(command))
        assertFalse(f.execute(f.command("task_complete", "does-not-exist", "0")))
    }

    @Test fun failedEventAppendRollsBackSourceAndReceiptThenRetriesOnce() = fixture { f ->
        val task = assertNotNull(f.tasks.create(CreateTaskCommand("Task", dueDate = DATE)))
        val command = f.command("task_complete", task.id, task.statusChangedAt.toString())
        val before = f.activity.events.value
        f.sql("CREATE TRIGGER qa_reject_activity BEFORE INSERT ON activityEvent WHEN NEW.type = 'task_completion_changed' BEGIN SELECT RAISE(ABORT, 'test'); END")
        assertFalse(f.execute(command))
        assertFalse(assertNotNull(f.tasks.byId(task.id)).completed)
        assertNull(f.db.nativeSurfaceQueries.selectOne(f.receipt(command)).executeAsOneOrNull())
        assertEquals(before, f.activity.events.value)
        f.sql("DROP TRIGGER qa_reject_activity")
        repeat(2) { assertTrue(f.execute(command)) }
        assertEquals(1, f.activity.events.value.count { it.type == "task_completion_changed" })
    }

    @Test fun failedReceiptAppendRollsBackSourceAndPublishedActivity() = fixture { f ->
        val task = assertNotNull(f.tasks.create(CreateTaskCommand("Task", dueDate = DATE)))
        val command = f.command("task_complete", task.id, task.statusChangedAt.toString())
        val before = f.activity.events.value
        f.sql("CREATE TRIGGER qa_reject_receipt BEFORE INSERT ON nativeSurfaceState WHEN NEW.stateKey LIKE 'command:%' BEGIN SELECT RAISE(ABORT, 'test'); END")
        assertFalse(f.execute(command))
        assertFalse(assertNotNull(f.tasks.byId(task.id)).completed)
        assertNull(f.db.nativeSurfaceQueries.selectOne(f.receipt(command)).executeAsOneOrNull())
        assertEquals(before, f.activity.events.value)
        f.sql("DROP TRIGGER qa_reject_receipt")
        assertTrue(f.execute(command))
    }

    @Test fun habitCompletionRecordsOneEventAndOneDailyCompletion() = fixture { f ->
        val habit = f.habits.create("QA habit", "custom", "check", "green", HabitSlot.ANYTIME)
        val command = f.command("habit_complete", habit.id, "0")
        val before = f.activity.events.value.size
        repeat(3) { assertTrue(f.execute(command)) }
        assertEquals(HabitStatus.DONE, f.habits.entry(habit.id, DATE)?.status)
        assertEquals(before + 1, f.activity.events.value.size)
        assertEquals(1, f.habits.entriesFor(habit.id).size)
    }

    @Test fun nativePauseResumeAndCancelPreserveSessionWithoutCompletionAward() = fixture { f ->
        val session = assertNotNull(f.sessions.startFocus())
        f.stamp += 15_123
        val pause = f.sessionCommand("session_pause", session.id)
        repeat(2) { assertTrue(f.execute(pause)) }
        val paused = f.sessions.sessions.value.single()
        assertEquals("paused", paused.status)
        f.stamp += 45_000
        val resume = f.sessionCommand("session_resume", session.id)
        repeat(2) { assertTrue(f.execute(resume)) }
        assertEquals(paused.remainingMs, f.sessions.sessions.value.single().endsAtMs!! - f.stamp)
        val cancel = f.sessionCommand("session_end", session.id)
        repeat(2) { assertTrue(f.execute(cancel)) }
        assertTrue(f.sessions.sessions.value.isEmpty())
        assertFalse(f.activity.events.value.any { it.type == "focus_completed" })
        assertEquals(1, f.activity.events.value.count { it.type == "focus_paused" })
    }

    @Test fun rapidPauseResumeCyclesUseFreshCommandsEvenWithoutClockAdvancing() = fixture { f ->
        val session = assertNotNull(f.sessions.startFocus())
        assertTrue(f.execute(f.sessionCommand("session_pause", session.id)))
        val firstResume = f.sessionCommand("session_resume", session.id)
        assertTrue(f.execute(firstResume))
        assertTrue(f.execute(f.sessionCommand("session_pause", session.id)))
        val nextResume = f.sessionCommand("session_resume", session.id)
        assertNotEquals(firstResume.id, nextResume.id)
        assertTrue(f.execute(firstResume))
        assertEquals("paused", f.sessions.sessions.value.single().status)
        assertTrue(f.execute(nextResume))
        assertEquals("running", f.sessions.sessions.value.single().status)
        assertEquals(session.endsAtMs, f.sessions.sessions.value.single().endsAtMs)
    }

    @Test fun unexecutedStaleControlCannotMutateNewerSessionState() = fixture { f ->
        val session = assertNotNull(f.sessions.startFocus())
        val stalePause = f.sessionCommand("session_pause", session.id)
        val staleEnd = f.sessionCommand("session_end", session.id)
        assertTrue(f.sessions.pause(session.id))
        assertTrue(f.sessions.resume(session.id))
        assertFalse(f.execute(stalePause))
        assertFalse(f.execute(staleEnd))
        assertEquals("running", f.sessions.sessions.value.single().status)
        assertTrue(f.execute(f.sessionCommand("session_pause", session.id)))
    }

    @Test fun freshDhikrCommandAfterResetDoesNotReuseAnEarlierReceipt() = fixture { f ->
        val first = f.dhikrCommand()
        repeat(2) { assertTrue(f.execute(first)) }
        assertEquals(1, f.dhikr.count)
        f.stamp += 10
        f.dhikr.reset()
        assertEquals(0, f.dhikr.count)
        val fresh = f.dhikrCommand()
        assertNotEquals(first.id, fresh.id)
        // A delayed old delivery remains a no-op while the fresh action remains usable.
        assertTrue(f.execute(first))
        assertEquals(0, f.dhikr.count)
        repeat(2) { assertTrue(f.execute(fresh)) }
        assertEquals(1, f.dhikr.count)
        assertEquals(2, f.activity.events.value.count { it.type == "dhikr_counted" })
    }

    @Test fun dhikrResetAfterRelaunchAndBackwardClockKeepsFreshNativeCommands() = fixture { f ->
        val first = f.dhikrCommand()
        assertTrue(f.execute(first))
        val latest = f.activity.latestFeatureTimestamp("dhikr")
        f.stamp -= 60_000
        val reloaded = DhikrStore(SqlDhikrPersistence(f.db), f.prefs, todayKey = { DATE }, activity = f.activity,
            writes = SqlDhikrWriteTransaction(f.db), now = { f.stamp }, sessions = f.sessions)
        reloaded.reset()
        f.dhikr.reload()
        assertEquals(0, f.dhikr.count)
        assertTrue(f.activity.latestFeatureTimestamp("dhikr") > latest)
        val fresh = f.dhikrCommand()
        assertNotEquals(first.id, fresh.id)
        assertTrue(f.execute(first))
        assertEquals(0, f.dhikr.count)
        assertTrue(f.execute(fresh))
        assertEquals(1, f.dhikr.count)
        assertEquals(2, f.activity.events.value.count { it.type == "dhikr_counted" })
    }

    @Test fun failedDhikrReceiptRestoresCountAndActiveSessionProgress() = fixture { f ->
        assertTrue(f.dhikr.startSession())
        val command = f.dhikrCommand()
        val before = f.activity.events.value
        f.sql("CREATE TRIGGER qa_reject_receipt BEFORE INSERT ON nativeSurfaceState WHEN NEW.stateKey LIKE 'command:%' BEGIN SELECT RAISE(ABORT, 'test'); END")
        assertFalse(f.execute(command))
        assertEquals(0, f.dhikr.count)
        assertEquals(0, f.sessions.sessions.value.single().completed)
        assertEquals(before, f.activity.events.value)
        f.sql("DROP TRIGGER qa_reject_receipt")
        assertTrue(f.execute(command))
        assertEquals(1, f.dhikr.count)
        assertEquals(1, f.sessions.sessions.value.single().completed)
    }

    @Test fun prayerCountdownNeverCompletesPrayerAndFutureCompletionIsRejected() = fixture { f ->
        val at = f.stamp + 60_000
        f.cachePrayer("fajr", at)
        assertFalse(f.execute(f.command("prayer_complete", "fajr")))
        assertTrue(f.execute(f.prayerCommand("fajr", at)))
        assertEquals(PrayerMark.NONE, f.prayer.stateOf("fajr"))
        f.stamp = at + 1
        f.sessions.refresh()
        assertEquals(PrayerMark.NONE, f.prayer.stateOf("fajr"))
        assertFalse(f.activity.events.value.any { it.type == "prayer_mark_changed" })
        repeat(2) { assertTrue(f.execute(f.command("prayer_complete", "fajr"))) }
        assertEquals(PrayerMark.ONTIME, f.prayer.stateOf("fajr"))
        assertEquals(1, f.activity.events.value.count { it.type == "prayer_mark_changed" })
    }

    @Test fun cachedPrayerCompletionPreservesExistingJamaatRecord() = fixture { f ->
        f.cachePrayer("fajr", f.stamp - 60_000)
        val command = f.command("prayer_complete", "fajr")
        assertTrue(f.prayer.setMark("fajr", PrayerMark.JAMAAT))
        val before = f.activity.events.value
        assertTrue(f.execute(command))
        assertEquals(PrayerMark.JAMAAT, f.prayer.stateOf("fajr"))
        assertEquals(before, f.activity.events.value)
    }

    @Test fun selectedPrayerCountdownCanRestartAfterExplicitEnd() = fixture { f ->
        val at = f.stamp + 60_000
        f.cachePrayer("fajr", at)
        val firstStart = f.prayerCommand("fajr", at)
        assertTrue(f.execute(firstStart))
        val firstSession = f.sessions.sessions.value.single()
        assertTrue(f.execute(f.sessionCommand("session_end", firstSession.id)))
        val freshStart = f.prayerCommand("fajr", at)
        assertNotEquals(firstStart.id, freshStart.id)
        assertTrue(f.execute(firstStart))
        assertTrue(f.sessions.sessions.value.isEmpty())
        assertTrue(f.execute(freshStart))
        assertNotEquals(firstSession.id, f.sessions.sessions.value.single().id)
        assertEquals(PrayerMark.NONE, f.prayer.stateOf("fajr"))
    }

    private fun fixture(block: (Fixture) -> Unit) {
        val driver = NativeSqliteDriver(TafakkurDb.Schema, "surface-command-qa", onConfiguration = { it.copy(inMemory = true) })
        val fixture = Fixture(driver)
        try { block(fixture) } finally { fixture.koinApp.close(); driver.close() }
    }

    private class Fixture(val driver: NativeSqliteDriver) {
        var stamp = 1_791_882_000_000L
        val db = createTafakkurDb(driver)
        init {
            db.syncEventQueries.seedSession()
            sql("UPDATE syncSession SET userId = 'account' WHERE id = 0")
        }
        val activity = ActivityLog(db, now = { stamp }, localDate = { DATE }, timezone = { "Asia/Tashkent" })
        val prefs = SqlPrefPersistence(db)
        val languages = LanguageStore(prefs)
        val tasks = TaskStore(db, activity, today = { DATE }, now = { stamp })
        val habits = HabitStore(db, todayKey = { DATE }, now = { stamp }, activity = activity)
        val prayer = PrayerMarkStore(db, todayKey = { DATE }, now = { stamp }, activity = activity)
        val prayerSchedule = LocationPrayerScheduleRepository(PrayerLocationManager())
        val sessions = SurfaceSessionRepository(db, activity, now = { stamp }, timezone = { "Asia/Tashkent" })
        val dhikr = DhikrStore(SqlDhikrPersistence(db), prefs, todayKey = { DATE }, activity = activity,
            writes = SqlDhikrWriteTransaction(db), now = { stamp }, sessions = sessions)
        val balance = BalanceCalculator(prayer, QuranProgressStore(SqlQuranPersistence(db), prefs), dhikr,
            AdhkarStore(SqlAdhkarPersistence(db), todayKey = { DATE }),
            GratitudeStore(db, prefs, todayKey = { DATE }, now = { stamp }), activity, localDate = { DATE })
        val quizzes = QuranQuizStore(db, activity, now = { stamp })
        val integration = ActivityIntegrationCoordinator(activity, habits, languages, quizzes)
        val koinApp = koinApplication {
            modules(module {
                single { db }; single { activity }; single { tasks }; single { habits }
                single { prayer }; single { dhikr }; single { sessions }; single { integration }
                single { prayerSchedule }
            })
        }
        private val factory = SurfaceSnapshotFactory(koinApp.koin)
        private val handler = SurfaceCommandHandler(koinApp.koin, factory)
        fun command(name: String, entity: String = "", value: String = "") =
            SurfaceCommand(stableCommandId("account|$DATE|$name|$entity|$value"), "account", DATE, name, entity, value)
        fun execute(command: SurfaceCommand, owner: String = "account", date: String = DATE) = handler.execute(command, owner, date, stamp)
        fun receipt(command: SurfaceCommand) = "command:account:$DATE:${command.id}"
        fun sessionCommand(name: String, id: String): SurfaceCommand =
            command(name, id, sessions.sessions.value.single { it.id == id }.commandVersion)
        fun prayerCommand(key: String, at: Long) = command("prayer_start", key, "$at:${sessions.generation()}")
        fun dhikrCommand(): SurfaceCommand {
            val revision = db.nativeSurfaceQueries.dhikrRevision("account", "dhikr:$DATE:${dhikr.selected.id}", DATE)
                .executeAsOneOrNull().orEmpty()
            return command("dhikr_increment", dhikr.selected.id, "${dhikr.count}:$revision")
        }
        fun cachePrayer(key: String, at: Long) {
            db.nativeSurfaceQueries.put("prayer-times:account:${deviceDateKey()}:${deviceTimeZoneId()}",
                Json.encodeToString(listOf(SurfacePrayerTime(key, at, DATE, "05:00"))))
        }
        fun sql(statement: String) { driver.execute(null, statement, 0).value }
    }

    private companion object { const val DATE = "2026-10-13" }
}
