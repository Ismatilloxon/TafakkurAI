package com.example.tafakkurai.ai.data

import com.example.tafakkurai.ai.domain.QuranReference
import com.example.tafakkurai.ai.domain.QuranRetrievalKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BundledQuranKnowledgeSourceTest {
    private val source = BundledQuranKnowledgeSource()

    @Test
    fun explicit_reference_preserves_verbatim_source_and_attribution() {
        val evidence = source.search("Quran 1:1", "en").single()
        assertEquals("1:1", evidence.reference.key)
        assertEquals("بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ", evidence.arabicText)
        assertEquals("Tanzil Project", evidence.sourceName)
        assertEquals("https://tanzil.net/#1:1", evidence.sourceUrl)
        assertEquals("Uthmani 1.1", evidence.sourceVersion)
        assertEquals("en.sahih", evidence.translationEdition)
        assertEquals("en", evidence.translationLanguageCode)
        assertNotNull(evidence.translation)
        assertEquals(QuranRetrievalKind.EXACT_REFERENCE, evidence.retrievalKind)
    }

    @Test
    fun reference_queries_support_arabic_digits_ranges_and_deduplication() {
        assertEquals("2:255", source.search("٢:٢٥٥", "uz-Latn").single().reference.key)
        assertEquals("2:255", source.search("۲:۲۵۵", "ru").single().reference.key)
        assertEquals(
            listOf("112:1", "112:2", "112:3", "112:4"),
            source.search("112:1–4 112:2", "en", limit = 10).map { it.reference.key },
        )
    }

    @Test
    fun invalid_reference_never_turns_into_an_unrelated_word_match() {
        for (query in listOf("0:1 patience", "115:1", "2:287", "1:7-8", "2:1-2000", "1000:1", "1:1-999999999999")) {
            assertTrue(source.search(query, "en").isEmpty(), query)
        }
        assertNull(source.find(QuranReference(2, 0), "en"))
        assertNull(source.find(QuranReference(114, 7), "en"))
    }

    @Test
    fun complete_source_includes_ayahs_outside_the_former_excerpt() {
        assertNotNull(source.find(QuranReference(2, 100), "en"))
        assertNotNull(source.find(QuranReference(36, 83), "uz-Cyrl"))
        assertNotNull(source.find(QuranReference(114, 6), "ru"))
    }

    @Test
    fun meaning_is_only_returned_for_the_requested_language_when_available() {
        for (language in listOf("uz-Latn", "uz-Cyrl", "ru", "unknown")) {
            val result = assertNotNull(source.find(QuranReference(1, 1), language))
            assertNull(result.translation)
            assertNull(result.translationEdition)
            assertNull(result.translationLanguageCode)
        }
        assertNull(source.find(QuranReference(2, 100), "en")?.translation)
        assertTrue(source.search("patience", "ru").isEmpty())
    }

    @Test
    fun arabic_search_ignores_marks_but_returns_unchanged_scripture() {
        val match = source.search("الصمد", "uz-Latn").single()
        assertEquals("112:2", match.reference.key)
        assertEquals("ٱللَّهُ ٱلصَّمَدُ", match.arabicText)
        assertEquals(QuranRetrievalKind.LEXICAL, match.retrievalKind)
    }

    @Test
    fun lexical_retrieval_is_grounded_in_actual_words_not_invented_semantics() {
        val match = source.search("patience", "en").single()
        assertEquals("103:3", match.reference.key)
        assertEquals(QuranRetrievalKind.LEXICAL, match.retrievalKind)
        assertTrue(source.search("quantum teleportation", "en").isEmpty())
    }

    @Test
    fun surah_names_and_result_caps_preserve_exact_scope() {
        val matches = source.search("surah Ya-Sin", "en", limit = 2)
        assertEquals(listOf("36:1", "36:2"), matches.map { it.reference.key })
        assertTrue(matches.all { it.retrievalKind == QuranRetrievalKind.SURAH_NAME })
        assertEquals(20, source.search("2:1-286", "en", limit = Int.MAX_VALUE).size)
        assertTrue(source.search("1:1", "en", limit = 0).isEmpty())
        assertTrue(source.search(" ", "en").isEmpty())
    }

    @Test
    fun existing_localized_surah_names_resolve_without_inventing_a_translation() {
        val match = source.search("Ихлос сураси", "uz-Cyrl", limit = 1).single()
        assertEquals("112:1", match.reference.key)
        assertNull(match.translation)
        assertEquals("1:1", source.search("Fotiha surasi", "uz-Latn", limit = 1).single().reference.key)
        assertEquals("2:1", source.search("surah 2", "en", limit = 1).single().reference.key)
    }
}
