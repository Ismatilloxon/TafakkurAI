package com.example.tafakkurai.quran

/** Keep page numbers and source line order, excluding adjacent surahs outside this reader's queue. */
internal fun MushafPage.linesForSurah(surahNumber: Int): List<MushafLine> = lines.mapNotNull { line ->
    when (line) {
        is MushafLine.Verse -> line.words.filter { it.surahNumber == surahNumber }
            .takeIf { it.isNotEmpty() }?.let { line.copy(words = it) }
        is MushafLine.SurahBanner -> line.takeIf { it.surahNumber == surahNumber }
        is MushafLine.Basmala -> line.takeIf { it.surahNumber == surahNumber }
    }
}
