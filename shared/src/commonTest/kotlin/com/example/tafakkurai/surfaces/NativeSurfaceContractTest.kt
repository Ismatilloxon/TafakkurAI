package com.example.tafakkurai.surfaces

import com.example.tafakkurai.surfaces.data.stableCommandId
import com.example.tafakkurai.surfaces.domain.NativeSurfaceSnapshot
import com.example.tafakkurai.surfaces.domain.SurfaceCommand
import com.example.tafakkurai.surfaces.domain.isValidFor
import com.example.tafakkurai.surfaces.domain.validatedSurfaceRoute
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NativeSurfaceContractTest {
    private val command = SurfaceCommand("12345678-1234-4123-a123-123456789abc", "account", "2026-10-13", "task_complete", "task", "123")

    @Test fun commandsRequireMatchingAccountAndCivilDay() {
        assertTrue(command.isValidFor("account", "2026-10-13"))
        assertFalse(command.isValidFor("other", "2026-10-13"))
        assertFalse(command.isValidFor("account", "2026-10-14"))
        assertFalse(command.copy(userId = "").isValidFor("", "2026-10-13"))
        assertFalse(command.copy(userId = " ").isValidFor(" ", "2026-10-13"))
    }

    @Test fun malformedAndOversizedCommandsFailClosed() {
        listOf("", "not-a-uuid", "12345678-1234-4123-a123-123456789abg").forEach {
            assertFalse(command.copy(id = it).isValidFor("account", "2026-10-13"))
        }
        assertFalse(command.copy(name = "delete_account").isValidFor("account", "2026-10-13"))
        assertTrue(command.copy(entityId = "x".repeat(256), value = "x".repeat(128)).isValidFor("account", "2026-10-13"))
        assertFalse(command.copy(entityId = "x".repeat(257)).isValidFor("account", "2026-10-13"))
        assertFalse(command.copy(value = "x".repeat(129)).isValidFor("account", "2026-10-13"))
    }

    @Test fun supportedDestinationsPreserveExactStudyScope() {
        listOf("today", "prayer", "quran", "habits", "dhikr", "adhkar", "hifz", "hifz:review", "learn",
            "gratitude", "finance", "balance", "focus", "do", "surah:1", "surah:114",
            "review:deck_1-2:DUE:FRONT_BACK", "review:deck:ALL:BACK_FRONT", "review:deck:STARRED:MIXED",
            "study:hadith", "study:arabic:daily_words", "study:quran_meaning:al_fatiha").forEach {
            assertEquals(it, validatedSurfaceRoute(it), it)
        }
        assertEquals("tafakkur", validatedSurfaceRoute("journal"))
    }

    @Test fun deepLinksRejectExternalOrMutatingPayloads() {
        listOf("", "https://example.com", "../settings", "surfaces", "surah:0", "surah:115", "surah:1?mark=true",
            "review:deck/other:DUE", "review:deck:INVALID", "study:unknown:scope", "dhikr_increment",
            "focus\n", "today#secret", "x".repeat(257)).forEach { assertNull(validatedSurfaceRoute(it), it) }
    }

    @Test fun routeBridgeDecodesOneOpaqueTokenAndNeverAcceptsCommandUrls() {
        NativeSurfaceBridge.consumeRoute()
        NativeSurfaceBridge.openUrl("tafakkur://surface/review%3Adeck%3ADUE%3AMIXED")
        assertEquals("review:deck:DUE:MIXED", NativeSurfaceBridge.routes.value)
        NativeSurfaceBridge.consumeRoute()
        listOf("https://surface/today", "tafakkur://surface/today?command=delete", "tafakkur://surface/today#x",
            "tafakkur://surface/%2F%2Fexample.com", "tafakkur://surface/dhikr_increment").forEach {
            NativeSurfaceBridge.openUrl(it)
            assertNull(NativeSurfaceBridge.routes.value, it)
        }
    }

    @Test fun commandIdentitySeparatesAccountDayAndSourceRevision() {
        val base = "account|2026-10-13|task_complete|task|123"
        val id = stableCommandId(base)
        assertEquals(id, stableCommandId(base))
        assertTrue(command.copy(id = id).isValidFor("account", "2026-10-13"))
        listOf(base.replace("account", "other"), base.replace("10-13", "10-14"), base.replace("123", "124"))
            .forEach { assertNotEquals(id, stableCommandId(it)) }
    }

    @Test fun signedOutSnapshotContainsNoPersonalCardsOrSessions() {
        val snapshot = NativeSurfaceSnapshot()
        assertFalse(snapshot.signedIn)
        assertTrue(snapshot.userId.isEmpty())
        assertTrue(snapshot.cards.isEmpty())
        assertTrue(snapshot.sessions.isEmpty())
        val json = Json { encodeDefaults = true }
        assertEquals(snapshot, json.decodeFromString<NativeSurfaceSnapshot>(json.encodeToString(snapshot)))
    }
}
