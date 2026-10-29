package com.example.tafakkurai.sync

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RemoteHifzReviewProjectorTest {
    @Test
    fun apiGradesRequireExactReferenceTimestampAndCompleteNumericSchedule() {
        val valid = event(1)
        assertEquals(1, RemoteHifzReviewProjector.project(listOf(valid), OWNER, NOW).size)
        val invalid = listOf(
            valid.copy(userId = "another-owner"), valid.copy(source = "user"),
            valid.copy(schemaVersion = 2), valid.copy(entityId = "1:3"),
            valid.copy(occurredAt = NOW + 1), valid.copy(id = "not-a-uuid"),
            withProperty(valid, "surah", JsonPrimitive(4_294_967_297L)),
            withProperty(valid, "ayah", JsonPrimitive(8)),
            withProperty(valid, "rating", JsonPrimitive(5)),
            withProperty(valid, "rating", JsonPrimitive("3")),
            withProperty(valid, "state", JsonPrimitive(-1)),
            withProperty(valid, "reviewed_at", JsonPrimitive(2)),
            withProperty(valid, "due", JsonPrimitive(0)),
            withProperty(valid, "stability", JsonPrimitive(-0.1)),
            withProperty(valid, "difficulty", JsonPrimitive("NaN")),
            valid.copy(properties = ""),
            valid.copy(properties = kotlinx.serialization.json.JsonObject(properties(1).filterKeys { it != "state" }).toString()),
        )
        invalid.forEach { assertTrue(RemoteHifzReviewProjector.project(listOf(it), OWNER, NOW).isEmpty(), it.toString()) }
        assertTrue(RemoteHifzReviewProjector.project(listOf(valid), "", NOW).isEmpty())
    }

    @Test
    fun removalsRetireOldGradesRegardlessOfDeliveryOrderAndNewGradesCanResume() {
        val before = event(1)
        val after = event(3)
        for (removal in listOf(
            removal("ayah_removed", 2, """{"surah":1,"ayah":2}"""),
            removal("surah_removed", 2, """{"surah":1}"""),
            removal("hifz_cleared", 2, "{}"),
        )) {
            assertEquals(listOf(after.id), RemoteHifzReviewProjector.project(listOf(after, removal, before), OWNER, NOW).map { it.id })
            assertEquals(listOf(after.id), RemoteHifzReviewProjector.project(listOf(before, removal, after), OWNER, NOW).map { it.id })
        }
        val unrelated = removal("ayah_removed", 2, """{"surah":1,"ayah":3}""")
        assertEquals(2, RemoteHifzReviewProjector.project(listOf(before, unrelated, after), OWNER, NOW).size)
        val otherOwner = removal("hifz_cleared", 4, "{}").copy(userId = "another-owner")
        assertEquals(2, RemoteHifzReviewProjector.project(listOf(before, otherOwner, after), OWNER, NOW).size)
    }

    @Test
    fun semanticApiReplaysCountOnceAndConflictingGradesFailClosed() {
        val original = event(1)
        val replay = original.copy(id = id(2))
        assertEquals(listOf(original.id), RemoteHifzReviewProjector.project(listOf(replay, original, original), OWNER, NOW).map { it.id })
        val conflict = withProperty(replay, "rating", JsonPrimitive(1))
        assertTrue(RemoteHifzReviewProjector.project(listOf(original, conflict), OWNER, NOW).isEmpty())
    }

    private fun event(index: Int) = RemoteHifzReviewProjector.Event(id(index), OWNER, "ayah_reviewed", "1:2",
        index.toLong(), "api", 1, properties(index).toString())

    private fun removal(type: String, at: Long, properties: String) =
        RemoteHifzReviewProjector.Event(id(20), OWNER, type, "source", at, "user", 1, properties)

    private fun withProperty(event: RemoteHifzReviewProjector.Event, key: String, value: JsonPrimitive) =
        event.copy(properties = buildJsonObject {
            (syncJson.parseToJsonElement(event.properties) as kotlinx.serialization.json.JsonObject).forEach { (name, existing) ->
                put(name, if (name == key) value else existing)
            }
        }.toString())

    private fun properties(index: Int) = buildJsonObject {
        put("surah", 1); put("ayah", 2); put("rating", 3); put("reviewed_at", index)
        put("state", 2); put("stability", 1.2); put("difficulty", 2.3); put("due", index + 10)
    }

    private fun id(index: Int) = "12345678-1234-4234-8234-${index.toString().padStart(12, '0')}"

    private companion object {
        const val OWNER = "owner"
        const val NOW = 100L
    }
}
