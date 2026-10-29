package com.example.tafakkurai.quran

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MushafReadingLinesTest {
    @Test
    fun sharedPageExcludesOtherSurahsButKeepsEveryCurrentWordAndMarker() {
        val current = MushafWord("ذِكْرٌ", 1, 87, false)
        val marker = MushafWord("١", 1, 87, true)
        val page = MushafPage(591, listOf(
            MushafLine.Verse(1, listOf(MushafWord("قَوْلٌ", 17, 86, false))),
            MushafLine.SurahBanner(2, 87),
            MushafLine.Basmala(3, 87),
            MushafLine.Verse(4, listOf(MushafWord("١٧", 17, 86, true), current, marker)),
            MushafLine.SurahBanner(5, 88),
            MushafLine.Basmala(6, 88),
        ), 30, listOf(86, 87, 88))
        val lines = page.linesForSurah(87)
        assertEquals(listOf(2, 3, 4), lines.map { it.number })
        assertEquals(listOf(current, marker), (lines.last() as MushafLine.Verse).words)
        assertEquals(591, page.number)
        assertEquals(6, page.lines.size)
        assertTrue(page.linesForSurah(1).isEmpty())
    }
}
