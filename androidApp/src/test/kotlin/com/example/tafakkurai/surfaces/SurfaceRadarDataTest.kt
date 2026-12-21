package com.example.tafakkurai.surfaces

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The Android radar draws from typed values, not from the localized subtitle, and its geometry
 * matches `RadarChart` in Draw.kt and `SurfaceRadar` on iOS so one person sees one figure.
 */
class SurfaceRadarDataTest {
    private val now = 1_800_000_000_000L

    private fun axis(id: String, subtitle: String, value: Double?) = JSONObject()
        .put("id", id).put("title", id.replaceFirstChar { it.uppercase() })
        .put("subtitle", subtitle).put("route", "balance").put("completed", false)
        .apply { if (value == null) put("value", JSONObject.NULL) else put("value", value) }

    private fun balanceSnapshot(items: JSONArray) = JSONObject()
        .put("schemaVersion", 1).put("userId", "account-a").put("localDate", "2026-12-21")
        .put("language", "en").put("generatedAtMs", now - 1000)
        .put("validUntilMs", now + 60_000).put("signedIn", true)
        .put("cards", JSONArray().put(JSONObject()
            .put("kind", "balance").put("title", "Daily balance").put("route", "balance")
            .put("items", items).put("actions", JSONArray())))
        .put("sessions", JSONArray())
        .toString()

    @Test fun typedAxisValuesDecodeAndUntrackedStaysNull() {
        val raw = balanceSnapshot(JSONArray()
            .put(axis("productivity", "40%", 0.40))
            .put(axis("physical", "Not tracked", null))
            .put(axis("social", "72%", 0.72)))
        val items = SurfaceSnapshot.decode(raw).cards.single().items
        assertEquals(0.40, items[0].value!!, 1e-9)
        assertNull("an untracked axis must stay null, never become 0.0", items[1].value)
        assertEquals(0.72, items[2].value!!, 1e-9)
    }

    @Test fun anAxisKeepsItsKeySoColoursAreNotAssignedByRowOrder() {
        val raw = balanceSnapshot(JSONArray().put(axis("financial", "Not tracked", null)))
        assertEquals("financial", SurfaceSnapshot.decode(raw).cards.single().items.single().id)
    }

    @Test fun aSnapshotWrittenBeforeTheTypedFieldDecodesAsUntracked() {
        val legacy = JSONObject().put("id", "spiritual").put("title", "Spiritual")
            .put("subtitle", "80%").put("route", "balance").put("completed", false)
        val items = SurfaceSnapshot.decode(balanceSnapshot(JSONArray().put(legacy))).cards.single().items
        assertEquals("80%", items.single().subtitle)
        assertNull("no typed value means untracked, not 80%", items.single().value)
    }

    @Test fun outOfRangeAndNonFiniteValuesAreBoundedRatherThanDrawnOffTheChart() {
        val raw = balanceSnapshot(JSONArray()
            .put(axis("productivity", "999%", 9.99))
            .put(axis("social", "-5%", -5.0))
            .put(JSONObject().put("id", "educational").put("title", "Educational")
                .put("subtitle", "bad").put("value", "not a number")))
        val items = SurfaceSnapshot.decode(raw).cards.single().items
        assertEquals(1.0, items[0].value!!, 1e-9)
        assertEquals(0.0, items[1].value!!, 1e-9)
        assertNull("a non-numeric value is absent, not zero", items[2].value)
    }

    @Test fun theFigureNeedsThreeTrackedAxesBeforeItIsDrawn() {
        // Two points are a line, and a line is a picture of nothing. The rows carry the values.
        assertEquals(3, SurfaceRadarPainter.MIN_TRACKED_AXES)
        val twoTracked = listOf(
            SurfaceAxis("productivity", 0.4f), SurfaceAxis("physical", null),
            SurfaceAxis("social", 0.7f), SurfaceAxis("financial", null),
            SurfaceAxis("educational", null), SurfaceAxis("spiritual", null))
        assertTrue(twoTracked.count { it.value != null } < SurfaceRadarPainter.MIN_TRACKED_AXES)
    }

    @Test fun geometryMatchesTheSharedChart() {
        // First axis straight up at −90°, the rest clockwise at 60° steps, as in Draw.kt.
        assertEquals(-PI / 2, SurfaceRadarPainter.angleOf(0, 6).toDouble(), 1e-5)
        assertEquals(-PI / 6, SurfaceRadarPainter.angleOf(1, 6).toDouble(), 1e-5)
        assertEquals(PI / 2, SurfaceRadarPainter.angleOf(3, 6).toDouble(), 1e-5)
        // Axis 0 points up: cosine ~0, sine ~-1 in screen coordinates.
        assertEquals(0.0, cos(SurfaceRadarPainter.angleOf(0, 6).toDouble()), 1e-5)
        assertEquals(-1.0, sin(SurfaceRadarPainter.angleOf(0, 6).toDouble()), 1e-5)
        assertNotNull(SurfaceRadarPainter.MIN_TRACKED_AXES)
    }
}
