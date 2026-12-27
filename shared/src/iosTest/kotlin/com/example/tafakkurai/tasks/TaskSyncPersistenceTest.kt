package com.example.tafakkurai.tasks

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.example.tafakkurai.AppPrefs
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.db.createTafakkurDb
import com.example.tafakkurai.onboarding.data.LocalAuthenticatedAccountPreparer
import com.example.tafakkurai.onboarding.domain.AccountReplacementRequiresConfirmation
import com.example.tafakkurai.progression.data.LocalProgressionRepository
import com.example.tafakkurai.sync.ActivityLog
import com.example.tafakkurai.sync.BatchRequestDto
import com.example.tafakkurai.sync.BatchResponseDto
import com.example.tafakkurai.sync.ChangeDto
import com.example.tafakkurai.sync.ChangeSetDto
import com.example.tafakkurai.sync.EventResultDto
import com.example.tafakkurai.sync.SignOutOutcome
import com.example.tafakkurai.sync.SyncApi
import com.example.tafakkurai.sync.SyncEngine
import com.example.tafakkurai.sync.SyncEventDto
import com.example.tafakkurai.sync.SyncOutbox
import com.example.tafakkurai.sync.SyncOutcome
import com.example.tafakkurai.sync.SyncReason
import com.example.tafakkurai.sync.SyncScheduler
import com.example.tafakkurai.sync.syncJson
import com.example.tafakkurai.tasks.data.TaskStore
import com.example.tafakkurai.tasks.domain.CreateTaskCommand
import com.example.tafakkurai.tasks.domain.TaskPriority
import com.example.tafakkurai.tasks.domain.TaskSyncState
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.http.contentType
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import uz.tafakkur.network.InMemoryTokenProvider
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Task persistence across device, backend and account lifecycle. Production SQLite schema,
 * capture triggers, outbox, SyncEngine, ActivityLog, TaskStore and account preparer; only HTTP
 * is replaced, by an in-memory backend with the server's per-user idempotency ledger (a reused
 * id with different content is rejected), last-write-wins projection, delta cursor and the
 * once-per-task XP rule. The two-clock merge itself is covered against Postgres in
 * backend/internal/integration/task_conflict_test.go.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TaskSyncPersistenceTest {

    @Test
    fun offlineCreateEditCompleteDeleteIsSavedLocallyThenSyncedOnceAfterRetry() = runTest {
        val backend = FakeBackend(account = USER, online = false)
        val a = Device(backend, backgroundScope, "offline")
        try {
            a.engine.attach(USER, TZ)
            val read = assertNotNull(a.tasks.create(CreateTaskCommand("Read Al-Mulk", dueDate = DATE)))
            a.tick()
            assertNotNull(a.tasks.update(read.id, CreateTaskCommand("Read Al-Mulk tonight", priority = TaskPriority.HIGH, dueDate = DATE)))
            a.tick()
            assertTrue(a.tasks.setCompleted(read.id, true))
            val walk = assertNotNull(a.tasks.create(CreateTaskCommand("Walk", dueDate = DATE)))
            a.tick()
            assertTrue(a.tasks.delete(walk.id))

            // Saved on the device first: owner, status, both clocks, and every fact.
            val row = a.db.taskQueries.selectById(read.id).executeAsOne()
            assertEquals(USER, row.userId)
            assertEquals("Read Al-Mulk tonight", row.title)
            assertNotNull(row.completedAt)
            assertTrue(row.statusChangedAt > row.updatedAt, "completion moved only the status clock")
            assertEquals(1L, a.db.taskQueries.selectById(walk.id).executeAsOne().deleted)
            assertEquals(
                listOf("task_created", "task_updated", "task_completion_changed", "task_created", "task_deleted"),
                a.taskFactTypes(),
            )
            val plan = a.activity.todayPlan(DATE).single { it.titleKey == "today.plan.task" }
            assertEquals("Read Al-Mulk tonight", plan.titleArgument)
            assertTrue(plan.completed)
            assertEquals(TaskSyncState.PENDING, a.tasks.syncState(read.id))

            assertIs<SyncOutcome.Failed>(a.engine.sync(SyncReason.Manual))
            assertEquals(TaskSyncState.RETRYING, a.tasks.syncState(read.id))
            assertTrue(a.outbox.undeliveredOwnedCount() > 0L, "a failed upload keeps every change queued")

            backend.online = true
            a.time += 60_000L
            assertIs<SyncOutcome.Success>(a.engine.sync(SyncReason.Reconnect))
            runCurrent()
            assertEquals(0L, a.outbox.undeliveredOwnedCount())
            assertEquals(TaskSyncState.SYNCED, a.tasks.syncState(read.id))
            val server = assertNotNull(backend.task(USER, read.id))
            assertEquals("Read Al-Mulk tonight", server["title"]?.jsonPrimitive?.content)
            assertEquals(row.completedAt.toString(), server["completedAt"]?.jsonPrimitive?.content)
            assertEquals("1", backend.task(USER, walk.id)?.get("deleted")?.jsonPrimitive?.content)
            assertEquals(5, backend.taskFacts(USER))
            assertEquals(5, backend.xp(USER))

            // Repeated syncs neither re-upload nor duplicate anything.
            val ledger = backend.ledgerSize(USER)
            repeat(2) { assertIs<SyncOutcome.Success>(a.engine.sync(SyncReason.Manual)) }
            runCurrent()
            assertEquals(ledger, backend.ledgerSize(USER))
            assertEquals(5, a.taskFactTypes().size)
            assertEquals(listOf(read.id), a.tasks.tasks.map { it.id })
            assertEquals(5, backend.xp(USER))
            assertEquals(0, backend.rejected)
        } finally { a.close() }
    }

    @Test
    fun lostAcknowledgementFollowedByAnEditStillDeliversWithoutRejection() = runTest {
        val backend = FakeBackend(account = USER)
        val a = Device(backend, backgroundScope, "lost-ack")
        try {
            a.engine.attach(USER, TZ)
            val task = assertNotNull(a.tasks.create(CreateTaskCommand("Plan", dueDate = DATE)))
            backend.loseNextAcknowledgement = true
            assertIs<SyncOutcome.Failed>(a.engine.sync(SyncReason.Manual)) // applied, response lost
            a.tick()
            assertNotNull(a.tasks.update(task.id, CreateTaskCommand("Plan the week", dueDate = DATE)))
            a.time += 60_000L
            assertIs<SyncOutcome.Success>(a.engine.sync(SyncReason.Reconnect))
            assertEquals(0, backend.rejected, "a coalesced retry must not reuse an applied id with new content")
            assertEquals(0L, a.outbox.undeliveredOwnedCount())
            assertEquals("Plan the week", backend.task(USER, task.id)?.get("title")?.jsonPrimitive?.content)
            assertEquals(2, backend.taskFacts(USER), "the resent creation fact is a duplicate, not a second fact")
        } finally { a.close() }
    }

    @Test
    fun signOutKeepsUndeliveredWorkUntilTheSameAccountUploadsIt() = runTest {
        val backend = FakeBackend(account = USER, online = false)
        val a = Device(backend, backgroundScope, "sign-out")
        try {
            a.db.appPrefQueries.put(AppPrefs.USER_ID, USER)
            a.engine.attach(USER, TZ)
            val task = assertNotNull(a.tasks.create(CreateTaskCommand("Offline plan", dueDate = DATE)))
            assertTrue(a.tasks.setCompleted(task.id, true))

            val outcome = assertIs<SignOutOutcome.RetainedUndelivered>(a.engine.signOut(wipeLocal = true))
            assertTrue(outcome.count > 0L)
            runCurrent()
            assertNotNull(a.db.taskQueries.selectById(task.id).executeAsOneOrNull(), "unconfirmed work is never discarded")
            a.tasks.refresh()
            assertTrue(a.tasks.tasks.isEmpty(), "a signed-out device shows no account rows")
            assertEquals(TaskSyncState.LOCAL_ONLY, a.tasks.syncState(task.id))

            // Another account cannot bind, read or upload them without explicit replacement.
            val tokens = InMemoryTokenProvider().apply { update("access", "refresh") }
            val preparer = LocalAuthenticatedAccountPreparer(a.db, a.engine, SyncScheduler(a.engine, backgroundScope), tokens) {}
            assertFailsWith<AccountReplacementRequiresConfirmation> { preparer.prepareAuthenticatedAccount(OTHER, "Other") }
            assertNotNull(a.db.taskQueries.selectById(task.id).executeAsOneOrNull())

            // The owner signs back in: the same rows and queue resume, then upload.
            tokens.update("access", "refresh")
            preparer.prepareAuthenticatedAccount(USER, "Owner")
            a.engine.attach(USER, TZ)
            runCurrent()
            assertEquals(listOf(task.id), a.tasks.tasks.map { it.id })
            assertTrue(a.tasks.tasks.single().completed)
            backend.online = true
            a.time += 60_000L
            assertIs<SyncOutcome.Success>(a.engine.sync(SyncReason.SignIn))
            assertEquals("Offline plan", backend.task(USER, task.id)?.get("title")?.jsonPrimitive?.content)
            assertEquals(5, backend.xp(USER))

            // Everything is confirmed now, so sign-out may clear the device.
            assertEquals(SignOutOutcome.Completed, a.engine.signOut(wipeLocal = true))
            assertNull(a.db.taskQueries.selectById(task.id).executeAsOneOrNull())
            assertTrue(a.db.activityEventQueries.selectRecent(10).executeAsList().isEmpty())
        } finally { a.close() }
    }

    @Test
    fun loggingBackInRestoresEveryTaskWithItsStatusAndNoDuplicates() = runTest {
        val backend = FakeBackend(account = USER)
        val a = Device(backend, backgroundScope, "relogin")
        try {
            a.engine.attach(USER, TZ)
            val done = assertNotNull(a.tasks.create(CreateTaskCommand("Pray Duha", dueDate = DATE)))
            a.tick()
            assertTrue(a.tasks.setCompleted(done.id, true))
            val open = assertNotNull(a.tasks.create(CreateTaskCommand("Call mother", dueDate = DATE)))
            val gone = assertNotNull(a.tasks.create(CreateTaskCommand("Old idea", dueDate = DATE)))
            a.tick()
            assertTrue(a.tasks.delete(gone.id))
            assertIs<SyncOutcome.Success>(a.engine.sync(SyncReason.Manual))
            val before = a.tasks.tasks.associateBy { it.id }
            val facts = a.taskFactTypes()

            assertEquals(SignOutOutcome.Completed, a.engine.signOut(wipeLocal = true))
            runCurrent()
            assertTrue(a.db.taskQueries.selectAll(USER).executeAsList().isEmpty())

            a.engine.attach(USER, TZ)
            assertIs<SyncOutcome.Success>(a.engine.sync(SyncReason.SignIn))
            runCurrent()
            assertEquals(before, a.tasks.tasks.associateBy { it.id }, "same ids, titles, statuses and clocks")
            assertEquals(1L, a.db.taskQueries.selectById(gone.id).executeAsOne().deleted)
            assertEquals(facts.sorted(), a.taskFactTypes().sorted())
            assertEquals(5L, LocalProgressionRepository(a.db, today = { DATE }, ownerId = { USER }).detailedSnapshot().totalXp)
            assertTrue(a.activity.todayPlan(DATE).any { it.titleArgument == "Pray Duha" && it.completed })
            assertTrue(a.activity.todayPlan(DATE).any { it.titleArgument == "Call mother" && !it.completed })

            val ledger = backend.ledgerSize(USER)
            assertIs<SyncOutcome.Success>(a.engine.sync(SyncReason.Manual))
            assertEquals(ledger, backend.ledgerSize(USER), "restored rows are not uploaded back")
            assertEquals(0L, a.outbox.undeliveredOwnedCount())
            assertEquals(TaskSyncState.SYNCED, a.tasks.syncState(open.id))
        } finally { a.close() }
    }

    @Test
    fun reinstallRestoresTasksOnAFreshDatabaseAndDevicesStayConverged() = runTest {
        val backend = FakeBackend(account = USER)
        val a = Device(backend, backgroundScope, "original")
        val b = Device(backend, backgroundScope, "reinstall")
        try {
            a.engine.attach(USER, TZ)
            val done = assertNotNull(a.tasks.create(CreateTaskCommand("Fast Monday", dueDate = DATE)))
            a.tick()
            assertTrue(a.tasks.setCompleted(done.id, true))
            val open = assertNotNull(a.tasks.create(CreateTaskCommand("Visit uncle", dueDate = DATE)))
            assertIs<SyncOutcome.Success>(a.engine.sync(SyncReason.Manual))

            b.engine.attach(USER, TZ)
            assertIs<SyncOutcome.Success>(b.engine.sync(SyncReason.SignIn))
            runCurrent()
            assertEquals(a.tasks.tasks.toSet(), b.tasks.tasks.toSet())
            assertTrue(b.tasks.tasks.all { it.userId == USER })
            assertEquals(TaskSyncState.SYNCED, b.tasks.syncState(done.id))

            b.time = a.time + 5_000L
            assertTrue(b.tasks.setCompleted(open.id, true))
            assertIs<SyncOutcome.Success>(b.engine.sync(SyncReason.Manual))
            assertIs<SyncOutcome.Success>(a.engine.sync(SyncReason.Periodic))
            runCurrent()
            assertTrue(assertNotNull(a.tasks.byId(open.id)).completed)
            assertEquals(10, backend.xp(USER))
            assertEquals(10L, LocalProgressionRepository(a.db, today = { DATE }, ownerId = { USER }).detailedSnapshot().totalXp)
        } finally { a.close(); b.close() }
    }

    @Test
    fun anotherAccountNeitherSeesNorBackfillsQuarantinedTasks() = runTest {
        val backend = FakeBackend(account = USER, online = false)
        val a = Device(backend, backgroundScope, "isolation")
        try {
            a.engine.attach(USER, TZ)
            val task = assertNotNull(a.tasks.create(CreateTaskCommand("Private", dueDate = DATE)))
            a.engine.detach(clearAccountQueue = false) // session expired; rows quarantined

            // Even if a caller skipped the replacement consent, nothing crosses accounts.
            backend.online = true
            backend.account = OTHER
            a.engine.attach(OTHER, TZ)
            runCurrent()
            assertTrue(a.tasks.tasks.isEmpty())
            assertIs<SyncOutcome.Success>(a.engine.sync(SyncReason.SignIn))
            assertNull(backend.task(OTHER, task.id))
            assertEquals(0, backend.taskFacts(OTHER))
            assertNotNull(a.db.taskQueries.selectById(task.id).executeAsOneOrNull())
        } finally { a.close() }
    }

    @Test
    fun taskWrittenBeforeAnAccountIsBoundIsAdoptedAndUploadedWithItsOwner() = runTest {
        val backend = FakeBackend(account = USER)
        val a = Device(backend, backgroundScope, "adopt")
        try {
            val early = assertNotNull(a.tasks.create(CreateTaskCommand("First run", dueDate = DATE)))
            assertEquals("", a.db.taskQueries.selectById(early.id).executeAsOne().userId)

            a.engine.attach(USER, TZ)
            runCurrent()
            assertEquals(USER, a.db.taskQueries.selectById(early.id).executeAsOne().userId)
            assertEquals(USER, a.tasks.byId(early.id)?.userId)
            assertIs<SyncOutcome.Success>(a.engine.sync(SyncReason.SignIn))
            assertEquals(USER, backend.task(USER, early.id)?.get("userId")?.jsonPrimitive?.content)
        } finally { a.close() }
    }

    private companion object {
        const val USER = "user-1"
        const val OTHER = "user-2"
        const val DATE = "2026-12-23"
        const val TZ = "Asia/Tashkent"
    }

    private class Device(backend: FakeBackend, scope: CoroutineScope, name: String) {
        val driver = NativeSqliteDriver(
            TafakkurDb.Schema, "task-sync-$name-${Random.nextLong()}", onConfiguration = { it.copy(inMemory = true) },
        )
        val db = createTafakkurDb(driver)
        var time = 1_798_000_000_000L
        val outbox = SyncOutbox(db)
        private val client = HttpClient(backend.transport) {
            defaultRequest {
                url("https://test.invalid/")
                contentType(ContentType.Application.Json)
            }
            install(ContentNegotiation) { json(syncJson) }
        }
        val engine = SyncEngine(driver, db, outbox, SyncApi(client), "{}", now = { time })
        val activity = ActivityLog(
            db, now = { time }, localDate = { DATE }, timezone = { TZ },
            remoteChanges = engine.remoteChanges, scope = scope,
        )
        val tasks = TaskStore(
            db, activity, today = { DATE }, now = { time },
            remoteChanges = engine.remoteChanges, scope = scope,
        )

        fun tick() { time += 1_000L }

        fun taskFactTypes(): List<String> = db.activityEventQueries.selectRecent(100).executeAsList()
            .filter { it.feature == "tasks" }
            .sortedWith(compareBy({ it.occurredAt }, { it.id }))
            .map { it.type }

        fun close() {
            client.close()
            driver.close()
        }
    }

    /** In-memory stand-in for /v1/sync with the server's identity and ordering rules. */
    private class FakeBackend(var account: String, var online: Boolean = true) {
        var loseNextAcknowledgement = false
        var rejected = 0
        private var seq = 0L

        private class Row(
            val feature: String, val entity: String, val entityId: String,
            val payload: JsonElement, val deleted: Boolean, val deviceTime: Long, val seq: Long,
        )

        private val ledgers = mutableMapOf<String, MutableMap<String, String>>()
        private val rows = mutableMapOf<String, MutableMap<Pair<String, String>, Row>>()
        private val awards = mutableMapOf<String, MutableSet<String>>()

        fun xp(user: String): Int = (awards[user]?.size ?: 0) * 5
        fun ledgerSize(user: String): Int = ledgers[user]?.size ?: 0
        fun task(user: String, id: String): JsonObject? =
            rows[user]?.get("task" to id)?.payload as? JsonObject
        fun taskFacts(user: String): Int =
            rows[user].orEmpty().values.count { it.entity == "activityEvent" && it.feature == "tasks" }

        val transport = MockEngine { request ->
            check(online) { "Offline" }
            val user = account
            val body = if (request.url.encodedPath.endsWith("batch")) {
                val events = syncJson.decodeFromString(BatchRequestDto.serializer(), request.body.text()).events
                val results = events.map { apply(user, it) }
                if (loseNextAcknowledgement) {
                    loseNextAcknowledgement = false
                    error("Connection reset after commit")
                }
                syncJson.encodeToString(BatchResponseDto.serializer(), BatchResponseDto(results = results, cursor = seq))
            } else {
                val cursor = request.url.parameters["cursor"]!!.toLong()
                val limit = request.url.parameters["limit"]!!.toInt()
                val page = rows[user].orEmpty().values.filter { it.seq > cursor }.sortedBy { it.seq }.take(limit)
                syncJson.encodeToString(
                    ChangeSetDto.serializer(),
                    ChangeSetDto(
                        changes = page.map { ChangeDto(it.feature, it.entity, it.entityId, it.payload, it.deleted, it.seq) },
                        cursor = page.lastOrNull()?.seq ?: cursor,
                        more = page.size == limit,
                    ),
                )
            }
            respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }

        private fun apply(user: String, event: SyncEventDto): EventResultDto {
            val fingerprint = listOf(event.feature, event.entity, event.entityId, event.operation,
                event.payload.toString(), event.deviceTime.toString(), event.timezone).joinToString("|")
            val ledger = ledgers.getOrPut(user) { mutableMapOf() }
            ledger[event.id]?.let { stored ->
                if (stored == fingerprint) return EventResultDto(event.id, "duplicate")
                rejected++
                return EventResultDto(event.id, "rejected", "event id was already used by different content")
            }
            ledger[event.id] = fingerprint
            val table = rows.getOrPut(user) { linkedMapOf() }
            val key = event.entity to event.entityId
            val existing = table[key]
            if (existing != null && event.deviceTime < existing.deviceTime) return EventResultDto(event.id, "stale")
            val deleting = event.operation == "delete"
            table[key] = Row(
                event.feature, event.entity, event.entityId,
                if (deleting) existing?.payload ?: JsonNull else event.payload,
                deleting, event.deviceTime, ++seq,
            )
            if (event.entity == "activityEvent" && event.feature == "tasks") {
                val fact = event.payload.jsonObject
                val type = fact["type"]?.jsonPrimitive?.content
                val completed = fact["completed"]?.jsonPrimitive?.content
                if (type == "task_completed" || (type == "task_completion_changed" && completed == "true")) {
                    awards.getOrPut(user) { mutableSetOf() } += fact["entityId"]!!.jsonPrimitive.content
                }
            }
            return EventResultDto(event.id, "applied")
        }

        private fun OutgoingContent.text(): String = when (this) {
            is TextContent -> text
            is OutgoingContent.ByteArrayContent -> bytes().decodeToString()
            else -> error("Unexpected request body ${this::class}")
        }
    }
}
