package com.example.tafakkurai.learning

import com.example.tafakkurai.i18n.EN
import com.example.tafakkurai.i18n.RU
import com.example.tafakkurai.i18n.UZ_CYRL
import com.example.tafakkurai.i18n.UZ_LATN
import com.example.tafakkurai.learning.domain.LessonPractice
import com.example.tafakkurai.learning.domain.SeededLessonGuides
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SeededLessonGuidesTest {
    private val tables = mapOf("en" to EN, "uz-Latn" to UZ_LATN, "uz-Cyrl" to UZ_CYRL, "ru" to RU)

    /** The fixed UUIDs inserted by backend/migrations/0002_seed.up.sql. */
    private val seededLessonIds = setOf(
        "aaaaaaaa-0000-0000-0000-000000000001",
        "aaaaaaaa-0000-0000-0000-000000000002",
        "aaaaaaaa-0000-0000-0000-000000000003",
        "bbbbbbbb-0000-0000-0000-000000000001",
        "bbbbbbbb-0000-0000-0000-000000000002",
        "cccccccc-0000-0000-0000-000000000001",
        "cccccccc-0000-0000-0000-000000000002",
    )

    @Test
    fun every_seeded_lesson_has_a_guide_and_nothing_else_does() {
        assertEquals(seededLessonIds, SeededLessonGuides.all.map { it.lessonId }.toSet())
        assertEquals(SeededLessonGuides.all.size, SeededLessonGuides.all.distinctBy { it.slug }.size)
        assertNull(SeededLessonGuides.forLesson("authored-elsewhere"))
    }

    @Test
    fun every_lesson_is_real_content_in_every_language() {
        SeededLessonGuides.all.forEach { guide ->
            assertTrue(guide.paragraphCount >= 2, "${guide.slug} needs teaching text")
            assertTrue(guide.stepCount >= 2, "${guide.slug} needs a practice")
            assertTrue(guide.readMinutes > 0)
            guide.allKeys.forEach { key ->
                tables.forEach { (language, table) ->
                    assertTrue(!table[key].isNullOrBlank(), "$language is missing $key")
                }
            }
        }
    }

    @Test
    fun lesson_titles_are_translated_rather_than_copied_from_english() {
        SeededLessonGuides.all.forEach { guide ->
            listOf(UZ_LATN, UZ_CYRL, RU).forEach { table ->
                assertTrue(table[guide.titleKey] != EN[guide.titleKey], "${guide.titleKey} is still English")
                assertTrue(table[guide.paragraphKeys.first()] != EN[guide.paragraphKeys.first()])
            }
        }
    }

    @Test
    fun every_cited_source_is_an_already_reviewed_study_card() {
        SeededLessonGuides.all.forEach { guide ->
            assertTrue(guide.sources.isNotEmpty(), "${guide.slug} must cite its sources")
            guide.sources.forEach { ref ->
                val item = assertNotNull(ref.item, "${guide.slug} cites unknown ${ref.kind.id}:${ref.categoryId}")
                tables.values.forEach { table ->
                    assertTrue(table.containsKey(item.meaningKey))
                    assertTrue(table.containsKey(item.sourceLabel))
                }
            }
        }
    }

    @Test
    fun practice_opens_a_feature_that_owns_the_write() {
        val routes = LessonPractice.entries.map { it.route }.toSet()
        assertEquals(setOf("prayer", "habits", "gratitude", "tafakkur"), routes)
        LessonPractice.entries.forEach { practice ->
            tables.forEach { (language, table) ->
                assertTrue(!table[practice.labelKey].isNullOrBlank(), "$language is missing ${practice.labelKey}")
            }
        }
        assertEquals(LessonPractice.GRATITUDE, SeededLessonGuides.forLesson("bbbbbbbb-0000-0000-0000-000000000001")?.practice)
    }
}
