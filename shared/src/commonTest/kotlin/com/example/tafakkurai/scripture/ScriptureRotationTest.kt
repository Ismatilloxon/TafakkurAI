package com.example.tafakkurai.scripture

import com.example.tafakkurai.scripture.domain.AyahReading
import com.example.tafakkurai.scripture.domain.HadithLibrary
import com.example.tafakkurai.scripture.domain.HadithReading
import com.example.tafakkurai.scripture.domain.ScriptureKind
import com.example.tafakkurai.scripture.domain.ScriptureRotation
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The behaviour a reader actually notices: "it keeps showing me the same verse", and "the
 * widget opened the wrong thing".
 */
class ScriptureRotationTest {

    private val pool = (1..12).map { "hadith:bukhari:$it" }

    @Test
    fun a_refresh_never_repeats_anything_inside_the_recent_window() {
        val recent = pool.take(6).reversed()
        repeat(200) { seed ->
            val picked = ScriptureRotation.pick(pool, recent, window = 6, random = Random(seed))
            assertNotNull(picked)
            assertFalse(picked in recent, "$picked was shown in the last six refreshes")
        }
    }

    @Test
    fun a_window_wider_than_the_pool_still_produces_something_other_than_the_last_one() {
        // Twelve hadith and a window of fifty: honouring the window literally would exclude
        // every candidate and freeze the card on whatever it was already showing.
        val recent = pool.reversed()
        repeat(200) { seed ->
            val picked = ScriptureRotation.pick(pool, recent, window = 50, random = Random(seed))
            assertNotNull(picked)
            assertTrue(picked in pool)
            assertFalse(picked == recent.first(), "a refresh must change what is on screen")
        }
    }

    @Test
    fun references_that_left_the_pool_do_not_block_the_rotation() {
        // A translation evicted from the cache leaves its reference in the recent window.
        val recent = listOf("ayah:2:255", "ayah:36:1", "ayah:55:1")
        val picked = ScriptureRotation.pick(listOf("ayah:112:1"), recent, window = 50, random = Random(1))
        assertEquals("ayah:112:1", picked)
    }

    @Test
    fun an_empty_pool_produces_nothing_rather_than_a_placeholder() {
        assertNull(ScriptureRotation.pick(emptyList(), emptyList(), window = 6))
    }

    @Test
    fun the_rotation_eventually_covers_the_whole_pool() {
        val seen = mutableSetOf<String>()
        val recent = ArrayDeque<String>()
        repeat(400) { seed ->
            val picked = ScriptureRotation.pick(pool, recent.toList(), window = 6, random = Random(seed))!!
            seen += picked
            recent.addFirst(picked)
            while (recent.size > 7) recent.removeLast()
        }
        assertEquals(pool.toSet(), seen, "every hadith in the library must be reachable")
    }

    @Test
    fun the_windows_are_smaller_than_the_pools_they_apply_to() {
        assertTrue(
            ScriptureRotation.HADITH_WINDOW < HadithLibrary.references.size,
            "a window at least as wide as the hadith library would fall back on every refresh",
        )
    }
}

/** References are the deep-link contract between the widgets and the app. */
class ScriptureReferenceTest {

    @Test
    fun an_ayah_reference_round_trips() {
        assertEquals(2 to 255, AyahReading.parse("ayah:2:255"))
        assertEquals("ayah:2:255", AyahReading.referenceOf(2, 255))
    }

    @Test
    fun malformed_or_out_of_range_ayah_references_are_refused() {
        listOf(
            "ayah:0:1", "ayah:115:1", "ayah:2:0", "ayah:2", "ayah:2:255:1",
            "ayah:two:255", "surah:2", "ayah::", "", "ayah:2:-1",
        ).forEach { assertNull(AyahReading.parse(it), "$it must not parse") }
    }

    @Test
    fun a_hadith_reference_round_trips_including_a_lettered_report_number() {
        assertEquals("muslim" to "2699a", HadithReading.parse("hadith:muslim:2699a"))
        assertEquals("hadith:bukhari:1", HadithReading.referenceOf("bukhari", "1"))
    }

    @Test
    fun a_collection_the_library_does_not_cite_is_refused() {
        // Only Sahih al-Bukhari and Sahih Muslim are shipped; a reference to anything else
        // would deep-link into content this app has never verified.
        listOf("hadith:tirmidhi:1", "hadith::1", "hadith:bukhari:", "hadith:bukhari:abc")
            .forEach { assertNull(HadithReading.parse(it), "$it must not parse") }
    }

    @Test
    fun every_library_reference_parses_back_to_its_own_entry() {
        assertTrue(HadithLibrary.references.isNotEmpty())
        HadithLibrary.references.forEach { reference ->
            val parsed = HadithReading.parse(reference)
            assertNotNull(parsed, "$reference must parse")
            val entry = HadithLibrary.entry(reference)
            assertNotNull(entry, "$reference must resolve")
            assertEquals(parsed.first, entry.collection)
            assertEquals(parsed.second, entry.number)
        }
    }

    @Test
    fun the_library_only_cites_authenticated_collections_and_never_repeats_a_report() {
        HadithLibrary.entries.forEach { entry ->
            assertTrue(entry.collection in HadithReading.COLLECTIONS, "unverified collection ${entry.collection}")
            assertTrue(entry.arabic.isNotBlank(), "${entry.reference} has no source wording")
            assertTrue(
                entry.sourceUrl.startsWith("https://sunnah.com/"),
                "${entry.reference} must link to the publisher it was checked against",
            )
        }
        assertEquals(
            HadithLibrary.references.size, HadithLibrary.references.toSet().size,
            "a repeated reference would make one report twice as likely as the rest",
        )
    }

    @Test
    fun scripture_kinds_round_trip_through_their_stored_ids() {
        ScriptureKind.entries.forEach { kind ->
            assertEquals(kind, ScriptureKind.fromId(kind.id))
        }
        assertNull(ScriptureKind.fromId("quran"))
    }
}
