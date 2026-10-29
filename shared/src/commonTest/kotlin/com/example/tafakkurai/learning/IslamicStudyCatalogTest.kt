package com.example.tafakkurai.learning

import com.example.tafakkurai.i18n.EN
import com.example.tafakkurai.i18n.RU
import com.example.tafakkurai.i18n.UZ_CYRL
import com.example.tafakkurai.i18n.UZ_LATN
import com.example.tafakkurai.learning.domain.IslamicStudyCatalog
import com.example.tafakkurai.learning.domain.StudyKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IslamicStudyCatalogTest {
    private val categories = IslamicStudyCatalog.categories
    private val items = categories.flatMap { it.items }
    private val tables = listOf(EN, UZ_LATN, UZ_CYRL, RU)

    @Test
    fun all_reference_topics_have_real_offline_study_material() {
        assertEquals(14, categories.count { it.kind == StudyKind.QURAN_MEANING })
        assertEquals(12, categories.count { it.kind == StudyKind.HADITH })
        assertEquals(15, categories.count { it.kind == StudyKind.ARABIC })
        assertEquals(71, items.size, "Update the documented starter scope when content changes")
        assertTrue(categories.all { it.items.isNotEmpty() })
        assertEquals(categories.size, categories.distinctBy { it.kind to it.id }.size)
        assertEquals(items.size, items.distinctBy { it.id }.size, "Source IDs must not collide")
    }

    @Test
    fun lookup_keeps_the_three_study_kinds_separate() {
        StudyKind.entries.forEach { assertEquals(it, StudyKind.fromId(it.id)) }
        assertNull(StudyKind.fromId("unknown"))
        assertNotNull(IslamicStudyCatalog.category(StudyKind.QURAN_MEANING, "daily-conduct"))
        assertNull(IslamicStudyCatalog.category(StudyKind.ARABIC, "daily-conduct"))
        assertNull(IslamicStudyCatalog.category(StudyKind.HADITH, "missing"))
        assertEquals("quran:21:107", IslamicStudyCatalog.category(StudyKind.QURAN_MEANING, "prophets")?.items?.single()?.id)
        assertEquals(3, IslamicStudyCatalog.category(StudyKind.ARABIC, "prophets")?.items?.size)
    }

    @Test
    fun every_card_has_localized_meaning_and_visible_exact_source() {
        categories.forEach { category ->
            tables.forEach { assertTrue(it[category.titleKey]?.isNotBlank() == true, category.titleKey) }
            category.items.forEach { item ->
                assertTrue(Regex("[\u0600-\u06ff]").containsMatchIn(item.arabic), item.id)
                val expectedSource = when (category.kind) {
                    StudyKind.HADITH -> "https://sunnah.com/"
                    else -> "https://quran.com/"
                }
                assertTrue(item.sourceUrl.startsWith(expectedSource), item.id)
                tables.forEach { table ->
                    assertTrue(table[item.meaningKey]?.isNotBlank() == true, item.meaningKey)
                    assertTrue(table[item.sourceLabel]?.isNotBlank() == true, item.sourceLabel)
                    item.transliterationKey?.let { assertTrue(table[it]?.isNotBlank() == true, it) }
                }
                if (category.kind != StudyKind.ARABIC) {
                    listOf(UZ_LATN, UZ_CYRL, RU).forEach { table ->
                        assertTrue(table[item.meaningKey] != EN[item.meaningKey], item.meaningKey)
                    }
                }
            }
        }
    }

    @Test
    fun arabic_cards_have_pronunciation_aids_in_the_readers_script() {
        categories.filter { it.kind == StudyKind.ARABIC }.flatMap { it.items }.forEach { item ->
            val key = assertNotNull(item.transliterationKey)
            listOf(UZ_CYRL, RU).forEach { table ->
                assertTrue(Regex("[А-Яа-яЁёЎўҚқҒғҲҳ]").containsMatchIn(table.getValue(key)), key)
            }
        }
        tables.forEach { table ->
            assertTrue(table["study.scope"]?.isNotBlank() == true)
            assertTrue(table["study.arabic.scope"]?.isNotBlank() == true)
        }
    }
}
