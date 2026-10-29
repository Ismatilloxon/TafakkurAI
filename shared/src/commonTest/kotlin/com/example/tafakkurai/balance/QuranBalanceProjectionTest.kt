package com.example.tafakkurai.balance

import com.example.tafakkurai.sync.RecordedActivity
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class QuranBalanceProjectionTest {
    @Test
    fun startingValidSurahProvidesLearningEvidenceBeforeFirstAyahCompletion() {
        assertTrue(event("surah_started", 36).contributesToEducationalBalance())
        val educational = computeBalance(BalanceInput(educationalActivitiesToday = 1))
            .first { it.key == "educational" }
        assertTrue(educational.percent!! > 0)
    }

    @Test
    fun navigationAndInvalidScopeDoNotInventLearningEvidence() {
        assertFalse(event("screen_opened", 36).contributesToEducationalBalance())
        assertFalse(event("surah_started", 0).contributesToEducationalBalance())
        assertFalse(event("surah_started", 115).contributesToEducationalBalance())
        assertFalse(event("ayah_unmarked_read", 36).contributesToEducationalBalance())
    }

    private fun event(type: String, surah: Int) = RecordedActivity(
        id = "12345678-1234-4234-8234-123456789012", userId = "test-user",
        feature = "quran", type = type, entityId = surah.toString(),
        occurredAt = 1, localDate = "2026-10-13", timezone = "Asia/Tashkent",
        source = "user", schemaVersion = 1,
        properties = buildJsonObject { put("surah", surah) },
    )
}
