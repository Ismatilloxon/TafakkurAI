package com.example.tafakkurai.ai

import com.example.tafakkurai.ai.domain.QuranQueryRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class QuranQueryRulesTest {
    @Test
    fun ordinary_chat_and_clock_times_never_imply_a_scripture_request() {
        for (query in listOf("How are you?", "Are you sure?", "My insurance", "I need sleep", "I wake up at 7:30", "2")) {
            assertFalse(QuranQueryRules.requestsSource(query, "en"), query)
            assertFalse(QuranQueryRules.requestsReligiousGuidance(query), query)
        }
    }

    @Test
    fun exact_references_with_source_phrasing_are_accepted_in_all_scripts() {
        for (query in listOf("2:255", "Explain 2:255", "Qurʼon 2:255", "٢:٢٥٥", "112:1-4", "Покажи 2:255")) {
            assertTrue(QuranQueryRules.requestsSource(query, "en"), query)
        }
        // An invalid coordinate still requests a source; retrieval must explicitly
        // return no result rather than sending the question to an unguided model.
        assertTrue(QuranQueryRules.requestsSource("115:1", "en"))
    }

    @Test
    fun canonical_and_existing_localized_surah_names_are_source_requests() {
        for ((query, language) in listOf(
            "Ya-Sin" to "en", "Al-Fatihah" to "en", "The Cow" to "en", "An-Nas" to "en",
            "Fotiha surasi" to "uz-Latn", "Ихлос сураси" to "uz-Cyrl", "Ясин" to "ru",
            "Yosin surasi" to "uz-Latn", "Переведи Аль-Фатиха" to "ru", "Translate Al-Fatihah" to "en",
        )) {
            assertTrue(QuranQueryRules.requestsSource(query, language), query)
        }
        assertEquals(112, QuranQueryRules.findNamedSurah("Ихлос сураси", "uz-Cyrl"))
    }

    @Test
    fun religious_guidance_uses_words_rather_than_unrelated_substrings() {
        for (query in listOf("Give me a fatwa", "Buni qilish halolmi?", "тафсир", "ҳаромми?", "تفسير")) {
            assertTrue(QuranQueryRules.requestsReligiousGuidance(query), query)
        }
        assertFalse(QuranQueryRules.requestsReligiousGuidance("Sure, review my insurance"))
        assertTrue(QuranQueryRules.requestsReligiousGuidance("x".repeat(1100) + " fatwa"))
    }
}
