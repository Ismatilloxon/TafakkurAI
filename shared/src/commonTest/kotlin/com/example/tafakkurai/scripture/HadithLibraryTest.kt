package com.example.tafakkurai.scripture

import com.example.tafakkurai.i18n.Language
import com.example.tafakkurai.i18n.Strings
import com.example.tafakkurai.scripture.domain.HadithLibrary
import com.example.tafakkurai.scripture.domain.HadithReading
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class HadithLibraryTest {

    /**
     * Touching the object must not crash.
     *
     * This is a regression test with a specific failure behind it: `NARRATORS` was declared
     * below `entries`, which reads it. Property initializers run in source order, so the map
     * was still uninitialized at that point — a null dereference on Kotlin/Native that took
     * the app down on launch, with nothing to see at compile time. Reading every property of
     * the object in one test is what catches that class of mistake.
     */
    @Test
    fun the_library_initializes_and_exposes_its_pool() {
        assertTrue(HadithLibrary.entries.isNotEmpty(), "the offline hadith library must not be empty")
        assertEquals(HadithLibrary.entries.size, HadithLibrary.references.size)
        assertEquals(HadithLibrary.references.distinct(), HadithLibrary.references)
    }

    @Test
    fun every_entry_cites_a_verified_collection_and_round_trips_through_its_reference() {
        HadithLibrary.entries.forEach { entry ->
            assertTrue(
                entry.collection in HadithReading.COLLECTIONS,
                "${entry.collection} is not one of the verified collections",
            )
            assertTrue(entry.arabic.isNotBlank(), "${entry.reference} has no Arabic source text")
            assertEquals(
                entry.collection to entry.number,
                HadithReading.parse(entry.reference),
                "${entry.reference} must survive the deep-link round trip",
            )
        }
    }

    @Test
    fun a_reading_resolves_its_keys_in_every_language() {
        Language.entries.forEach { language ->
            val strings = Strings.of(language)
            HadithLibrary.references.forEach { reference ->
                val reading = assertNotNull(HadithLibrary.reading(reference, strings), reference)
                assertTrue(reading.meaning.isNotBlank(), "$reference has no meaning in ${language.code}")
                assertTrue(reading.sourceLabel.isNotBlank(), "$reference has no source label in ${language.code}")
                // An unverified attribution is absent, never a placeholder name.
                assertTrue(reading.narrator == null || reading.narrator.isNotBlank())
            }
            assertTrue(HadithLibrary.scopeNote(strings).isNotBlank())
        }
    }

    @Test
    fun an_unknown_reference_resolves_to_nothing_rather_than_to_the_first_entry() {
        assertEquals(null, HadithLibrary.reading("hadith:bukhari:999999", Strings.of(Language.ENGLISH)))
        assertEquals(null, HadithLibrary.reading("ayah:2:255", Strings.of(Language.ENGLISH)))
    }
}
