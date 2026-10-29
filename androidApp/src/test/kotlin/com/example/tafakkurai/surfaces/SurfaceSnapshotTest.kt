package com.example.tafakkurai.surfaces

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class SurfaceSnapshotTest {
    private val now = Instant.parse("2026-10-13T09:00:00Z").toEpochMilli()
    private val zone = ZoneId.of("Asia/Tashkent")

    private fun snapshot() = JSONObject()
        .put("schemaVersion", 1).put("userId", "account-a").put("localDate", "2026-10-13")
        .put("language", "uz-Cyrl").put("generatedAtMs", now - 1000)
        .put("validUntilMs", now + 60_000).put("signedIn", true)
        .put("cards", JSONArray()).put("sessions", JSONArray())

    @Test fun validSnapshotUsesAppLanguageAndCurrentLocalDate() {
        val decoded = SurfaceSnapshot.decode(snapshot().toString())
        assertTrue(decoded.isCurrent(now, zone))
        assertEquals("uz-Cyrl", decoded.language)
    }

    @Test fun missingMalformedOrUnknownSchemaFailsClosed() {
        for (raw in listOf(null, "not json", "{}", snapshot().put("schemaVersion", 2).toString())) {
            assertFalse(SurfaceSnapshot.decode(raw).signedIn)
            assertTrue(SurfaceSnapshot.decode(raw).cards.isEmpty())
        }
    }

    @Test fun signedOutSnapshotDiscardsAnyPrivateContentIncludedInPayload() {
        val json = snapshot().put("signedIn", false)
            .put("cards", JSONArray().put(JSONObject().put("title", "Private expense")))
            .put("sessions", JSONArray().put(JSONObject().put("title", "Private session")))
        val decoded = SurfaceSnapshot.decode(json.toString())
        assertEquals("", decoded.userId)
        assertTrue(decoded.cards.isEmpty())
        assertTrue(decoded.sessions.isEmpty())
        assertEquals("uz-Cyrl", decoded.language)
    }

    @Test fun expiredSnapshotCannotRenderPrivateContentOrActions() {
        val decoded = SurfaceSnapshot.decode(snapshot().put("validUntilMs", now).toString())
        assertFalse(decoded.isCurrent(now, zone))
    }

    @Test fun previousLocalDayExpiresEvenWhenTtlRemainsValid() {
        val decoded = SurfaceSnapshot.decode(snapshot().put("localDate", "2026-10-12").toString())
        assertFalse(decoded.isCurrent(now, zone))
    }

    @Test fun timezoneChangeRejectsPreviousDay() {
        val nearMidnight = Instant.parse("2026-10-13T20:00:00Z").toEpochMilli()
        val decoded = SurfaceSnapshot.decode(snapshot()
            .put("generatedAtMs", nearMidnight - 1000).put("validUntilMs", nearMidnight + 60_000).toString())
        assertTrue(decoded.isCurrent(nearMidnight, ZoneId.of("UTC")))
        assertFalse(decoded.isCurrent(nearMidnight, zone))
    }

    @Test fun missingAccountOrImplausiblyFutureTimestampRejectsSnapshot() {
        assertFalse(SurfaceSnapshot.decode(snapshot().put("userId", "").toString()).isCurrent(now, zone))
        assertFalse(SurfaceSnapshot.decode(snapshot().put("generatedAtMs", now + 120_000).toString()).isCurrent(now, zone))
    }

    @Test fun allTenCardsDecodeWithoutInventingProgressAndCommandsStayOpaque() {
        val command = """{"id":"same-command","name":"task_complete","entityId":"task-1"}"""
        val kinds = listOf("today", "prayer", "quran", "habits", "dhikr", "reviews", "learning", "journal", "finance", "balance")
        val cards = JSONArray()
        for (kind in kinds) cards.put(JSONObject().put("kind", kind).put("route", kind)
            .put("title", kind).put("progress", JSONObject.NULL)
            .put("actions", JSONArray().put(JSONObject().put("title", "Complete").put("command", command))))
        val decoded = SurfaceSnapshot.decode(snapshot().put("cards", cards).toString())
        assertEquals(kinds, decoded.cards.map { it.kind })
        assertTrue(decoded.cards.all { it.progress == null })
        assertTrue(decoded.cards.all { it.actions.single().command == command })
    }

    @Test fun invalidProgressIsBoundedWhileUntrackedProgressStaysAbsent() {
        val cards = JSONArray()
        for (progress in listOf(-0.5, 1.7)) cards.put(JSONObject().put("kind", "today").put("progress", progress))
        assertEquals(listOf(0.0, 1.0), SurfaceSnapshot.decode(snapshot().put("cards", cards).toString()).cards.map { it.progress })
    }

    @Test fun sessionsHideAtEndWithoutAnAppTimerAndPausedSessionsRemainAvailable() {
        val running = SurfaceSession("focus-1", "focus", "", "", "focus", "running", now - 1000, now + 1000, 1, 0, 0, emptyList())
        assertTrue(running.isVisible(now))
        assertFalse(running.isVisible(now + 1000))
        assertTrue(running.copy(status = "paused").isVisible(now + 2000))
        assertFalse(running.copy(status = "completed").isVisible(now))
        assertFalse(running.copy(kind = "unsupported").isVisible(now))
        assertFalse(running.copy(status = "paused", expiresAtMs = now).isVisible(now))
    }

    @Test fun untimedDhikrAndReviewSessionsDecodeWithoutFakeEndDate() {
        val sessions = JSONArray()
        for (kind in listOf("dhikr", "adhkar", "review")) sessions.put(JSONObject()
            .put("id", kind).put("kind", kind).put("status", "running")
            .put("startedAtMs", now - 1000).put("endsAtMs", JSONObject.NULL).put("completed", 2).put("total", 10))
        val decoded = SurfaceSnapshot.decode(snapshot().put("sessions", sessions).toString())
        assertEquals(3, decoded.sessions.size)
        assertTrue(decoded.sessions.all { it.endsAtMs == null && it.completed == 2 && it.isVisible(now) })
    }

    @Test fun nextPrayerTransitionsSelectLatestEffectiveUpdateWithoutEarlySwitch() {
        val updates = JSONArray()
            .put(JSONObject().put("atMs", now + 1000).put("subtitle", "Next prayer"))
            .put(JSONObject().put("atMs", now + 2000).put("subtitle", "Later prayer"))
        val cardJson = JSONObject().put("kind", "prayer").put("subtitle", "Current prayer").put("updates", updates)
        val card = SurfaceSnapshot.decode(snapshot().put("cards", JSONArray().put(cardJson)).toString()).cards.single()
        assertEquals("Current prayer", card.effectiveAt(now).subtitle)
        assertEquals("Next prayer", card.effectiveAt(now + 1000).subtitle)
        assertEquals("Later prayer", card.effectiveAt(now + 10_000).subtitle)
    }
}
