package com.example.tafakkurai.scripture

import com.example.tafakkurai.i18n.Language
import com.example.tafakkurai.i18n.Strings
import com.example.tafakkurai.scripture.domain.AyahReading
import com.example.tafakkurai.scripture.domain.HadithLibrary
import com.example.tafakkurai.scripture.presentation.shareTextFor
import com.example.tafakkurai.surfaces.domain.validatedSurfaceRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * What leaves the device.
 *
 * Sharing scripture is the one place this product deliberately sends its content outward, so
 * the payload is asserted rather than eyeballed: a verse forwarded without "94:5" is a
 * quotation nobody can check, and a study summary forwarded without its scope notice reads as
 * a translation.
 */
class ScriptureShareTest {

    private val reading = AyahReading(
        surahNumber = 94,
        ayahNumber = 5,
        surahNameArabic = "الشرح",
        surahNameLatin = "Ash-Sharh",
        arabic = "فَإِنَّ مَعَ الْعُسْرِ يُسْرًا",
        translation = "For indeed, with hardship will be ease.",
        translationSourceLabel = "Saheeh International",
    )

    @Test
    fun a_shared_verse_carries_its_arabic_citation_translator_and_source() {
        val text = shareTextFor(reading, Strings.of(Language.ENGLISH))
        assertTrue(text.contains(reading.arabic))
        assertTrue(text.contains("For indeed, with hardship will be ease."))
        assertTrue(text.contains("94:5"), "a quotation must carry the citation: $text")
        assertTrue(text.contains("Saheeh International"), "a translation must name its translator")
        assertTrue(text.contains("https://quran.com/94/5"))
    }

    @Test
    fun a_verse_with_no_cached_translation_shares_the_arabic_without_inventing_one() {
        val text = shareTextFor(reading.copy(translation = null, translationSourceLabel = null), Strings.of(Language.ENGLISH))
        assertTrue(text.contains(reading.arabic))
        assertTrue(text.contains("94:5"))
        assertTrue(
            !text.contains("Saheeh"),
            "an absent translation must not be attributed to a translator: $text",
        )
    }

    @Test
    fun a_shared_hadith_carries_its_scope_notice_in_every_language() {
        val reference = HadithLibrary.references.first()
        Language.entries.forEach { language ->
            val strings = Strings.of(language)
            val hadith = HadithLibrary.reading(reference, strings)
            assertNotNull(hadith)
            val text = shareTextFor(hadith, strings)
            assertTrue(text.contains(hadith.arabic))
            assertTrue(text.contains(hadith.meaning))
            assertTrue(text.contains(hadith.sourceLabel), "${language.code} dropped the source label")
            assertTrue(
                text.contains(strings["scripture.hadith.scope"]),
                "${language.code} shared a study summary without saying it is one",
            )
            assertTrue(text.contains("https://sunnah.com/"))
        }
    }

    @Test
    fun the_citation_reads_in_each_languages_own_word_order() {
        assertEquals(
            "Surah Ash-Sharh 94:5",
            Strings.of(Language.ENGLISH).format("scripture.ayah.citation", "Ash-Sharh", 94, 5),
        )
        assertEquals(
            "Ash-Sharh surasi 94:5",
            Strings.of(Language.UZBEK_LATIN).format("scripture.ayah.citation", "Ash-Sharh", 94, 5),
        )
    }
}

/**
 * The deep-link contract. A widget hands the app an opaque route token; anything the validator
 * accepts must be a route the app can actually render, and anything it rejects must never reach
 * navigation.
 */
class ScriptureRouteTest {

    @Test
    fun a_verse_and_a_hadith_route_are_accepted_unchanged() {
        assertEquals("ayah:2:255", validatedSurfaceRoute("ayah:2:255"))
        assertEquals("hadith:muslim:2699a", validatedSurfaceRoute("hadith:muslim:2699a"))
    }

    @Test
    fun every_reference_the_library_can_show_is_a_valid_route() {
        HadithLibrary.references.forEach {
            assertEquals(it, validatedSurfaceRoute(it), "$it must be openable from a widget")
        }
    }

    @Test
    fun references_outside_the_mushaf_or_the_library_are_refused() {
        listOf(
            "ayah:115:1", "ayah:2:0", "ayah:2", "hadith:tirmidhi:1", "hadith:bukhari:",
            "ayah:2:255?command=task_complete", "hadith:bukhari:1/../today",
        ).forEach { assertNull(validatedSurfaceRoute(it), "$it must not reach navigation") }
    }

    @Test
    fun an_over_long_route_is_refused_before_it_is_parsed() {
        assertNull(validatedSurfaceRoute("ayah:2:" + "9".repeat(300)))
    }
}
