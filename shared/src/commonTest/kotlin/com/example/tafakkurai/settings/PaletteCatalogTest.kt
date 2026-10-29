package com.example.tafakkurai.settings

import com.example.tafakkurai.i18n.EN
import com.example.tafakkurai.i18n.RU
import com.example.tafakkurai.i18n.UZ_CYRL
import com.example.tafakkurai.i18n.UZ_LATN
import com.example.tafakkurai.ui.AppearanceMode
import com.example.tafakkurai.ui.TfThemes
import com.example.tafakkurai.ui.ThemeMetaList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PaletteCatalogTest {

    @Test
    fun every_palette_is_offered_once_under_its_own_brightness() {
        assertEquals(TfThemes.keys, ThemeMetaList.map { it.key }.toSet())
        assertEquals(ThemeMetaList.size, ThemeMetaList.map { it.key }.distinct().size)
        ThemeMetaList.forEach { meta ->
            val expected = if (TfThemes.getValue(meta.key).isLight) AppearanceMode.LIGHT else AppearanceMode.DARK
            assertEquals(expected, meta.mode, meta.key)
        }
    }

    @Test
    fun every_palette_name_is_translated() {
        val catalogs = mapOf("en" to EN, "uz-Latn" to UZ_LATN, "uz-Cyrl" to UZ_CYRL, "ru" to RU)
        val keys = ThemeMetaList.map { it.nameKey } + listOf("theme.palette.title", "theme.palette.subtitle")
        catalogs.forEach { (lang, table) ->
            keys.forEach { key -> assertTrue(!table[key].isNullOrBlank(), "$lang is missing $key") }
        }
    }
}
