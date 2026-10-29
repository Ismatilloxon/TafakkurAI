package com.example.tafakkurai.sync

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SyncDeliveryPersistenceTest {
    @Test
    fun rejectedActivitySurvivesRetryExhaustionRestartAndEventuallyAcknowledgesSameId() = runTest {
        var pushes = 0
        var pulls = 0
        var accept = false
        val transport = MockEngine { request ->
            val body = if (request.url.encodedPath.endsWith("batch")) {
                pushes++
                val status = if (accept) "applied" else "rejected"
                """{"results":[{"id":"${SyncSqliteFixture.EVENT_ID}","status":"$status","reason":"unsupported schema"}]}"""
            } else {
                pulls++
                """{"changes":[],"cursor":0,"more":false}"""
            }
            respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val fixture = SyncSqliteFixture(backgroundScope, transport)
        try {
            fixture.engine.attach("owner", "Asia/Tashkent")
            assertTrue(fixture.record())
            repeat(12) {
                assertIs<SyncOutcome.Failed>(fixture.engine.sync(SyncReason.Manual))
                assertEquals(listOf(SyncSqliteFixture.EVENT_ID), fixture.queuedIds())
                fixture.time += 900_000L
            }
            assertEquals(12L, fixture.retryCount())
            assertEquals(12, pushes)
            assertEquals(0, pulls, "Undelivered local work must prevent remote overwrite")

            fixture.engine.detach(clearAccountQueue = false)
            fixture.engine.attach("owner", "Asia/Tashkent")
            assertEquals(listOf(SyncSqliteFixture.EVENT_ID), fixture.queuedIds())
            accept = true
            val result = assertIs<SyncOutcome.Success>(fixture.engine.sync(SyncReason.Reconnect))
            assertEquals(1, result.pushed)
            assertEquals(emptyList(), fixture.queuedIds())
            assertEquals(13, pushes)
            assertEquals(1, pulls)
            assertEquals(SyncSqliteFixture.EVENT_ID, fixture.db.activityEventQueries.selectRecent(10).executeAsList().single().id)
        } finally { fixture.close() }
    }

    @Test
    fun deferredRetryDoesNotLoopBeforeItsDueTime() = runTest {
        var pushes = 0
        val transport = MockEngine {
            pushes++
            error("Offline")
        }
        val fixture = SyncSqliteFixture(backgroundScope, transport)
        try {
            fixture.engine.attach("owner", "Asia/Tashkent")
            assertTrue(fixture.record())
            assertIs<SyncOutcome.Failed>(fixture.engine.sync(SyncReason.Manual))
            repeat(5) { assertIs<SyncOutcome.Failed>(fixture.engine.sync(SyncReason.Manual)) }
            assertEquals(1, pushes)
            assertEquals(1L, fixture.retryCount())
            fixture.time += 14_999L
            assertIs<SyncOutcome.Failed>(fixture.engine.sync(SyncReason.Reconnect))
            assertEquals(1, pushes)
            fixture.time++
            assertIs<SyncOutcome.Failed>(fixture.engine.sync(SyncReason.Reconnect))
            assertEquals(2, pushes)
            assertEquals(listOf(SyncSqliteFixture.EVENT_ID), fixture.queuedIds())
        } finally { fixture.close() }
    }

    @Test
    fun interruptedUploadRecoversItsImmutableUuidAndPayload() = runTest {
        val fixture = SyncSqliteFixture(backgroundScope)
        try {
            fixture.engine.attach("owner", "Asia/Tashkent")
            assertTrue(fixture.record())
            val original = fixture.outbox.claim("owner", 1, fixture.time).single()
            fixture.engine.detach(clearAccountQueue = false)
            fixture.engine.attach("owner", "Asia/Tashkent")
            val recovered = fixture.outbox.claim("owner", 1, fixture.time).single()
            assertEquals(original.id, recovered.id)
            assertEquals(original.payload, recovered.payload)
            assertEquals(0L, recovered.retryCount)
        } finally { fixture.close() }
    }

    @Test
    fun deletionPauseKeepsUndeliveredWorkAndDisablesCaptureWithoutFlush() = runTest {
        val fixture = SyncSqliteFixture(backgroundScope)
        try {
            fixture.engine.attach("owner", "Asia/Tashkent")
            assertTrue(fixture.record())
            fixture.outbox.saveCursor("owner", 7, fixture.time)
            fixture.engine.pauseForAccountDeletion()
            assertEquals("0", fixture.capture())
            assertEquals(listOf(SyncSqliteFixture.EVENT_ID), fixture.queuedIds())
            assertEquals(7L, fixture.outbox.cursor("owner"))
            assertEquals(SyncOutcome.NotSignedIn, fixture.engine.sync(SyncReason.Manual))
        } finally { fixture.close() }
    }

    @Test
    fun failedOldEventDoesNotBlockClaimingFreshActivityAndRetryCounterStaysBounded() = runTest {
        val fixture = SyncSqliteFixture(backgroundScope)
        val freshId = "23456789-1234-4234-8234-123456789013"
        try {
            fixture.engine.attach("owner", "Asia/Tashkent")
            assertTrue(fixture.record())
            repeat(70) {
                val claimed = fixture.outbox.claim("owner", 1, fixture.time).single()
                assertEquals(SyncSqliteFixture.EVENT_ID, claimed.id)
                fixture.outbox.requeue(claimed.id, "Offline", fixture.time)
                if (it < 69) fixture.time += 900_000L
            }
            assertEquals(63L, fixture.retryCount())
            assertTrue(fixture.record(freshId))
            assertEquals(freshId, fixture.outbox.claim("owner", 1, fixture.time).single().id)
            fixture.outbox.ack(freshId)
            assertEquals(listOf(SyncSqliteFixture.EVENT_ID), fixture.queuedIds())
        } finally { fixture.close() }
    }

    @Test
    fun deletionPauseWaitsUntilInflightPullCannotRestoreAccountRows() = runTest {
        val pushStarted = CompletableDeferred<Unit>()
        val releasePush = CompletableDeferred<Unit>()
        val transport = MockEngine { request ->
            val body = if (request.url.encodedPath.endsWith("batch")) {
                pushStarted.complete(Unit)
                releasePush.await()
                """{"results":[{"id":"${SyncSqliteFixture.EVENT_ID}","status":"applied"}]}"""
            } else """{"changes":[],"cursor":0,"more":false}"""
            respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val fixture = SyncSqliteFixture(backgroundScope, transport)
        try {
            fixture.engine.attach("owner", "Asia/Tashkent")
            assertTrue(fixture.record())
            val sync = async { fixture.engine.sync(SyncReason.Manual) }
            pushStarted.await()
            val pause = async { fixture.engine.pauseForAccountDeletion() }
            runCurrent()
            assertTrue(!pause.isCompleted)
            releasePush.complete(Unit)
            sync.await()
            pause.await()
            assertEquals("0", fixture.capture())
            assertEquals(SyncOutcome.NotSignedIn, fixture.engine.sync(SyncReason.Reconnect))
        } finally { fixture.close() }
    }
}
