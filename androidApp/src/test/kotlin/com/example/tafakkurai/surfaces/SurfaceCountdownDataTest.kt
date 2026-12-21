package com.example.tafakkurai.surfaces

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The Android reader of the same fields the iOS widget uses.
 *
 * Both platforms decode one snapshot written by shared code. If this parser drops the instant
 * or reads it from the wrong place, the launcher shows a countdown that is quietly wrong rather
 * than one that is visibly missing, so each field is pinned here.
 */
class SurfaceCountdownDataTest {

    private fun snapshot(cards: String, hijri: String = "\"hijriDate\":\"11 Rajab 1448\",") = """
        {"schemaVersion":1,"userId":"u","localDate":"2026-12-21",$hijri"language":"uz-Latn",
         "generatedAtMs":1766300000000,"validUntilMs":1766400000000,"signedIn":true,
         "cards":[$cards]}
    """.trimIndent()

    @Test
    fun theInstantAndTheCalendarDayBothDecode() {
        val decoded = SurfaceSnapshot.decode(snapshot(
            """{"kind":"prayer","title":"Namoz vaqtlari","subtitle":"Shom 16:50 da","detail":"3/5",
                "route":"prayer","nextAtMs":1766323800000}"""))
        assertEquals("11 Rajab 1448", decoded.hijriDate)
        assertEquals(1766323800000L, decoded.cards.single().nextAtMs)
    }

    @Test
    fun aCardWithNothingPendingReportsNullRatherThanTheEpoch() {
        val decoded = SurfaceSnapshot.decode(snapshot(
            """{"kind":"today","title":"Bugungi reja","subtitle":"","detail":"","route":"today"}"""))
        assertNull(decoded.cards.single().nextAtMs)
    }

    @Test
    fun zeroIsNotTreatedAsAnInstant() {
        // Zero would render as a countdown that has already run out by fifty-six years. A
        // field that is present but empty must read the same as a field that is absent.
        val decoded = SurfaceSnapshot.decode(snapshot(
            """{"kind":"prayer","title":"Namoz","subtitle":"","detail":"","route":"prayer","nextAtMs":0}"""))
        assertNull(decoded.cards.single().nextAtMs)
    }

    @Test
    fun theInstantAdvancesWithTheScheduledUpdateRatherThanStickingAtTheFirstPrayer() {
        val decoded = SurfaceSnapshot.decode(snapshot(
            """{"kind":"prayer","title":"Namoz","subtitle":"Asr 15:15 da","detail":"","route":"prayer",
                "nextAtMs":1766320500000,
                "updates":[{"atMs":1766320500000,"subtitle":"Shom 16:50 da","nextAtMs":1766323800000}]}"""))
        val card = decoded.cards.single()
        assertEquals(1766320500000L, card.nextAtMs)
        val afterAsr = card.effectiveAt(1766320500000L)
        assertEquals("Shom 16:50 da", afterAsr.subtitle)
        assertEquals(1766323800000L, afterAsr.nextAtMs)
    }

    @Test
    fun aSnapshotWrittenBeforeTheseFieldsStillDecodes() {
        val decoded = SurfaceSnapshot.decode(snapshot(
            """{"kind":"prayer","title":"Namoz","subtitle":"Shom 16:50 da","detail":"","route":"prayer"}""",
            hijri = ""))
        assertEquals("", decoded.hijriDate)
        assertNull(decoded.cards.single().nextAtMs)
        assertEquals("Namoz", decoded.cards.single().title)
    }
}
