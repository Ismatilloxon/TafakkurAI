package com.example.tafakkurai.surfaces

import com.example.tafakkurai.balance.BalanceInput
import com.example.tafakkurai.balance.computeBalance
import com.example.tafakkurai.surfaces.domain.NativeSurfaceSnapshot
import com.example.tafakkurai.surfaces.domain.SurfaceCard
import com.example.tafakkurai.surfaces.domain.SurfaceItem
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The native surfaces draw their charts from [SurfaceItem.value] and never from [SurfaceItem.subtitle].
 *
 * These tests pin that contract: the typed value survives the wire, an untracked dimension stays
 * null rather than collapsing to zero, and a snapshot written before the field existed still decodes.
 */
class SurfaceChartDataTest {
    private val json = Json { ignoreUnknownKeys = false; encodeDefaults = true }

    private fun card(items: List<SurfaceItem>) =
        NativeSurfaceSnapshot(userId = "account", localDate = "2026-12-21", signedIn = true,
            cards = listOf(SurfaceCard("balance", "Daily balance", route = "balance", items = items)))

    @Test fun typedValuesSurviveTheWire() {
        val snapshot = card(listOf(
            SurfaceItem("spiritual", "Spiritual", "80%", "balance", value = 0.8),
            SurfaceItem("financial", "Financial", "Not tracked", "balance", value = null),
        ))
        val decoded = json.decodeFromString<NativeSurfaceSnapshot>(json.encodeToString(snapshot))
        val items = decoded.cards.single().items
        assertEquals(0.8, items[0].value)
        assertNull(items[1].value, "an untracked dimension must stay null, not become 0.0")
    }

    @Test fun untrackedIsNotZero() {
        val untracked = SurfaceItem("financial", "Financial", "Not tracked", "balance", value = null)
        val recordedZero = SurfaceItem("financial", "Financial", "0%", "balance", value = 0.0)
        assertNull(untracked.value)
        assertEquals(0.0, recordedZero.value)
        assertTrue(untracked.value != recordedZero.value,
            "nothing recorded and a recorded zero are different claims and must stay distinguishable")
    }

    @Test fun snapshotsWrittenBeforeTheFieldStillDecode() {
        // Exactly what a build shipped before the typed field wrote: no "value" key at all.
        val legacy = """
            {"schemaVersion":1,"userId":"account","localDate":"2026-12-21","language":"en",
             "generatedAtMs":1,"validUntilMs":2,"signedIn":true,
             "cards":[{"kind":"balance","title":"Daily balance","subtitle":"","detail":"",
               "route":"balance","progress":null,
               "items":[{"id":"spiritual","title":"Spiritual","subtitle":"80%","route":"balance",
                         "completed":false,"action":null}],
               "actions":[],"updates":[]}],
             "sessions":[],"strings":{}}
        """.trimIndent()
        val decoded = json.decodeFromString<NativeSurfaceSnapshot>(legacy)
        val item = decoded.cards.single().items.single()
        assertEquals("80%", item.subtitle)
        assertNull(item.value, "an older snapshot has no typed value; the chart must read it as untracked")
    }

    @Test fun aLocalizedSubtitleIsNeverTheSourceOfTheNumber() {
        // Russian renders a percentage with a non-breaking space, and other locales use
        // Arabic-Indic digits. Both defeat a subtitle parser; neither touches the typed value.
        val russian = SurfaceItem("social", "Социальное", "72\u00A0%", "balance", value = 0.72)
        val easternDigits = SurfaceItem("educational", "Educational", "٥٥٪", "balance", value = 0.55)
        assertEquals(0.72, russian.value)
        assertEquals(0.55, easternDigits.value)
    }

    @Test fun balanceAxesKeepTheOrderAndKeysTheScreenUses() {
        // The widget must not re-order or re-key the axes: Today.kt and the radar read the same list.
        val scores = computeBalance(BalanceInput())
        assertEquals(
            listOf("productivity", "physical", "social", "financial", "educational", "spiritual"),
            scores.map { it.key },
        )
        val items = scores.map { SurfaceItem(it.key, it.key, "", "balance", value = it.value?.toDouble()) }
        assertEquals(scores.map { it.key }, items.map { it.id })
        assertEquals(scores.map { it.value?.toDouble() }, items.map { it.value })
    }

    @Test fun anEmptyInputReportsUntrackedRatherThanZeroForDimensionsWithNoSource() {
        val scores = computeBalance(BalanceInput()).associateBy { it.key }
        // Physical and Financial have no source on a fresh install; they must read null.
        assertNull(scores.getValue("physical").value)
        assertNull(scores.getValue("financial").value)
        assertNotNull(scores.getValue("spiritual").value,
            "spiritual is computed from recorded worship and always has a source")
    }
}
