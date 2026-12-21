package com.example.tafakkurai.surfaces

import com.example.tafakkurai.i18n.Language
import com.example.tafakkurai.i18n.Strings
import com.example.tafakkurai.surfaces.domain.NativeSurfaceSnapshot
import com.example.tafakkurai.surfaces.domain.SurfaceCard
import com.example.tafakkurai.surfaces.domain.SurfaceCardUpdate
import com.example.tafakkurai.surfaces.domain.SurfacePrayerSlot
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * What a native countdown is allowed to rely on.
 *
 * A widget re-renders every minute without the shared code running, so the instant it counts
 * down to has to survive the wire as a number and the words have to arrive as templates. These
 * tests pin both, and pin that a snapshot written before either existed still decodes.
 */
class SurfaceCountdownDataTest {

    private val strict = Json { ignoreUnknownKeys = false; encodeDefaults = true }
    private val lenient = Json { ignoreUnknownKeys = true }

    @Test
    fun theInstantSurvivesTheWireAsANumber() {
        val card = SurfaceCard(kind = "prayer", title = "Prayer times", subtitle = "Maghrib at 16:50",
            route = "prayer", nextAtMs = 1_766_323_800_000L)
        val decoded = strict.decodeFromString<SurfaceCard>(strict.encodeToString(card))
        assertEquals(1_766_323_800_000L, decoded.nextAtMs)
    }

    @Test
    fun aCardThatCountsDownToNothingSaysSoRatherThanSayingZero() {
        val card = SurfaceCard(kind = "today", title = "Today", route = "today")
        assertNull(strict.decodeFromString<SurfaceCard>(strict.encodeToString(card)).nextAtMs)
        // Zero is a real instant in 1970, so it must never stand in for "no next prayer":
        // a native countdown would render fifty-six years of remaining time.
        assertTrue(strict.encodeToString(card).contains("\"nextAtMs\":null"))
    }

    @Test
    fun eachScheduledUpdateCarriesTheInstantThatFollowsIt() {
        val card = SurfaceCard(kind = "prayer", title = "Prayer times", subtitle = "Asr at 15:15",
            route = "prayer", nextAtMs = 1_000L,
            updates = listOf(SurfaceCardUpdate(1_000L, "Maghrib at 16:50", nextAtMs = 2_000L),
                SurfaceCardUpdate(2_000L, "Isha at 18:10", nextAtMs = 3_000L)))
        val decoded = strict.decodeFromString<SurfaceCard>(strict.encodeToString(card))
        assertEquals(listOf(2_000L, 3_000L), decoded.updates.map { it.nextAtMs })
    }

    @Test
    fun snapshotsWrittenBeforeTheseFieldsStillDecode() {
        val old = """{"schemaVersion":1,"userId":"u","localDate":"2026-12-21","language":"uz-Latn",
            "generatedAtMs":1,"validUntilMs":2,"signedIn":true,
            "cards":[{"kind":"prayer","title":"Namoz","subtitle":"Shom 16:50 da","route":"prayer",
            "updates":[{"atMs":5,"subtitle":"Xufton 18:10 da"}]}]}"""
        val decoded = lenient.decodeFromString<NativeSurfaceSnapshot>(old)
        assertTrue(decoded.prayerSchedule.isEmpty())
        assertEquals("", decoded.hijriDate)
        assertNull(decoded.cards.single().nextAtMs)
        assertNull(decoded.cards.single().updates.single().nextAtMs)
    }

    @Test
    fun watchScheduleIncludesTheNextMorningWithoutParsingDisplayText() {
        val slots = listOf(SurfacePrayerSlot("Xufton", 1_800_000_000_000, "19:00"),
            SurfacePrayerSlot("Bomdod", 1_800_039_600_000, "06:00"))
        val snapshot = NativeSurfaceSnapshot(prayerSchedule = slots)
        assertEquals(slots, strict.decodeFromString<NativeSurfaceSnapshot>(strict.encodeToString(snapshot)).prayerSchedule)
    }

    @Test
    fun everyLanguageShipsTheCountdownTemplatesWithTheirPlaceholders() {
        for (language in Language.entries) {
            val strings = Strings.of(language)
            val hm = strings["surfaces.prayer.remaining.hm"]
            val m = strings["surfaces.prayer.remaining.m"]
            assertTrue("{0}" in hm && "{1}" in hm, "$language hours template: $hm")
            assertTrue("{0}" in m, "$language minutes template: $m")
            assertTrue("{0}" !in strings["surfaces.prayer.remaining.now"], "$language 'now' is not a template")
            val at = strings["surfaces.prayer.at"]
            assertTrue("{0}" in at && "{1}" in at, "$language 'at' template: $at")
        }
    }

    @Test
    fun everyLanguageShipsAShortNameForEveryWidget() {
        val kinds = listOf("today", "prayer", "quran", "habits", "dhikr",
            "reviews", "learning", "journal", "finance", "balance")
        for (language in Language.entries) {
            val strings = Strings.of(language)
            for (kind in kinds) {
                val short = strings["surfaces.widget.short.$kind"]
                assertTrue(short.isNotBlank() && short != "surfaces.widget.short.$kind",
                    "$language has no short name for $kind")
                // An accessory header truncates past roughly fourteen characters, which is the
                // defect this key exists to fix; a long "short" name would reintroduce it.
                assertTrue(short.length <= 14, "$language short name for $kind is ${short.length}: $short")
            }
        }
    }
}
