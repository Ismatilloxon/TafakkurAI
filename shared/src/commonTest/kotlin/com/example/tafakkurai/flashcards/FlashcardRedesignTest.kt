package com.example.tafakkurai.flashcards

import com.example.tafakkurai.flashcards.domain.CardMemory
import com.example.tafakkurai.flashcards.domain.CardStatus
import com.example.tafakkurai.flashcards.domain.DeckStudySettings
import com.example.tafakkurai.flashcards.domain.FlashcardMemory
import com.example.tafakkurai.flashcards.domain.FlashcardStudyStats
import com.example.tafakkurai.flashcards.domain.MemoryGrade
import com.example.tafakkurai.flashcards.domain.ReviewRecord
import com.example.tafakkurai.flashcards.importing.ColumnRole
import com.example.tafakkurai.flashcards.importing.DelimitedText
import com.example.tafakkurai.flashcards.importing.ScannedWord
import com.example.tafakkurai.flashcards.importing.SpreadsheetIssue
import com.example.tafakkurai.flashcards.importing.SpreadsheetMapping
import com.example.tafakkurai.flashcards.importing.SpreadsheetSheet
import com.example.tafakkurai.flashcards.importing.TextPairs
import com.example.tafakkurai.flashcards.importing.highlightedPhrases
import com.example.tafakkurai.flashcards.presentation.ReviewScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FlashcardRedesignTest {
    private val day = 86_400_000L
    private val now = 1_791_882_000_000L

    @Test fun newCardsHaveNoGradeAndCountAsNew() {
        val fresh = CardMemory(state = 0, stability = 0.0, lastReviewMillis = null, dueMillis = now)
        assertNull(FlashcardMemory.retrievability(fresh, now))
        assertEquals(MemoryGrade.NEW, FlashcardMemory.grade(fresh, now))
        assertEquals(CardStatus.NEW, FlashcardMemory.status(fresh, now))
    }

    @Test fun recallDecaysWithTimeSoTheGradeDrops() {
        val card = CardMemory(state = 2, stability = 10.0, lastReviewMillis = now, dueMillis = now + 10 * day)
        assertEquals(MemoryGrade.A, FlashcardMemory.grade(card, now))
        assertEquals(CardStatus.STRONG, FlashcardMemory.status(card, now))
        // Nine days in, FSRS predicts about 91% recall.
        assertEquals(MemoryGrade.B, FlashcardMemory.grade(card, now + 9 * day))
        assertEquals(CardStatus.STRONG, FlashcardMemory.status(card, now + 9 * day))
        assertEquals(CardStatus.DUE, FlashcardMemory.status(card, now + 10 * day))
        assertEquals(MemoryGrade.F, FlashcardMemory.grade(card, now + 200 * day))
    }

    @Test fun letterBoundariesMatchTheDesign() {
        assertEquals(MemoryGrade.A, FlashcardMemory.letterFor(0.95))
        assertEquals(MemoryGrade.B, FlashcardMemory.letterFor(0.90))
        assertEquals(MemoryGrade.C, FlashcardMemory.letterFor(0.80))
        assertEquals(MemoryGrade.D, FlashcardMemory.letterFor(0.70))
        assertEquals(MemoryGrade.E, FlashcardMemory.letterFor(0.60))
        assertEquals(MemoryGrade.F, FlashcardMemory.letterFor(0.59))
    }

    @Test fun distributionCountsEveryCardAndAveragesOnlyReviewedOnes() {
        val reviewed = CardMemory(2, 10.0, now, now + 10 * day)
        val fresh = CardMemory(0, 0.0, null, now)
        val d = FlashcardMemory.distribution(listOf(reviewed, fresh), now)
        assertEquals(2, d.total)
        assertEquals(1, d.count(MemoryGrade.NEW))
        assertEquals(1, d.count(MemoryGrade.A))
        assertEquals(100, d.percent)
        assertEquals(MemoryGrade.A, d.letter)
    }

    @Test fun statsBuildSevenDaysStreakAndAccuracy() {
        val offset = 5 * 3_600_000L
        val today = FlashcardStudyStats.startOfDay(now, offset)
        val records = listOf(
            ReviewRecord(3, today + 1_000, "d"),
            ReviewRecord(1, today + 2_000, "d"),
            ReviewRecord(4, today - day + 5_000, "d"),
            ReviewRecord(3, today - 2 * day + 5_000, "d"),
            ReviewRecord(2, today - 5 * day + 5_000, "d"),
        )
        val stats = FlashcardStudyStats.compute(records, now, offset)
        assertEquals(7, stats.daily.size)
        assertEquals(0, stats.daily.last().dayOffset)
        assertEquals(2, stats.daily.last().count)
        assertEquals(1, stats.daily.first { it.dayOffset == -5 }.count)
        assertEquals(2, stats.reviewedToday)
        assertEquals(3, stats.streakDays)
        assertEquals(80, stats.accuracyPercent)
        assertEquals(1, stats.answers.again)
    }

    @Test fun streakSurvivesUntilTheEndOfAnEmptyToday() {
        val today = FlashcardStudyStats.startOfDay(now, 0)
        val stats = FlashcardStudyStats.compute(listOf(ReviewRecord(3, today - day + 1, "d")), now, 0)
        assertEquals(1, stats.streakDays)
        assertEquals(0, stats.reviewedToday)
        assertNull(FlashcardStudyStats.compute(emptyList(), now, 0).accuracyPercent)
    }

    @Test fun sessionSettingsAreClamped() {
        val s = DeckStudySettings(cardsPerSession = 1_000, autoFlipSeconds = 7).sanitized()
        assertEquals(DeckStudySettings.MAX_SESSION_SIZE, s.cardsPerSession)
        assertEquals(0, s.autoFlipSeconds)
        assertEquals(DeckStudySettings.MIN_SESSION_SIZE, DeckStudySettings(cardsPerSession = 0).sanitized().cardsPerSession)
    }

    @Test fun delimitedTextHandlesBomQuotesAndDelimiters() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "front;back\n\"a; b\";\"say \"\"hi\"\"\"\n".encodeToByteArray()
        val text = DelimitedText.decode(bytes)
        assertEquals(';', DelimitedText.detectDelimiter(text))
        val rows = DelimitedText.parse(text)
        assertEquals(listOf(listOf("front", "back"), listOf("a; b", "say \"hi\"")), rows)
        assertEquals('\t', DelimitedText.detectDelimiter("word\tmeaning\nkitob\tbook"))
    }

    @Test fun spreadsheetHeadersPickRolesAndPreviewSkipsBadRows() {
        val sheet = SpreadsheetSheet(
            "Words",
            listOf(
                listOf("Notes", "Term", "Translation", "Tags"),
                listOf("n1", "kitob", "book", "nouns, a1"),
                listOf("", "Kitob", "book again", ""),
                listOf("", "qalam", "", ""),
                listOf("", "daftar", "notebook", ""),
            ),
        )
        assertTrue(SpreadsheetMapping.looksLikeHeader(sheet))
        val roles = SpreadsheetMapping.defaultRoles(sheet, hasHeader = true)
        assertEquals(listOf(ColumnRole.NOTES, ColumnRole.FRONT, ColumnRole.BACK, ColumnRole.TAG), roles)
        assertNull(SpreadsheetMapping.issue(sheet, roles, true))
        val preview = SpreadsheetMapping.preview(sheet, roles, true)
        assertEquals(listOf("kitob", "daftar"), preview.drafts.map { it.front })
        assertEquals("n1", preview.drafts.first().note)
        assertEquals(listOf("nouns", "a1"), preview.drafts.first().tags)
        assertEquals(1, preview.incompleteRows)
        assertEquals(1, preview.duplicateRows)
    }

    @Test fun spreadsheetWithoutHeaderUsesFirstTwoColumnsAndReportsIssues() {
        val sheet = SpreadsheetSheet("s", listOf(listOf("olma", "apple", "x")))
        assertFalse(SpreadsheetMapping.looksLikeHeader(sheet))
        val roles = SpreadsheetMapping.defaultRoles(sheet, hasHeader = false)
        assertEquals(listOf(ColumnRole.FRONT, ColumnRole.BACK, ColumnRole.SKIP), roles)
        assertEquals(SpreadsheetIssue.MissingBack, SpreadsheetMapping.issue(sheet, listOf(ColumnRole.FRONT, ColumnRole.SKIP, ColumnRole.SKIP), false))
        assertEquals(SpreadsheetIssue.NoRows, SpreadsheetMapping.issue(sheet, roles, true))
        assertEquals(ColumnRole.FRONT, ColumnRole.SKIP.next())
    }

    @Test fun textPairsFindExplicitTermMeaningLinesOnly() {
        val text = listOf(
            "Chapter 1",
            "1. kitob — book",
            "• qalam - pen",
            "daftar = notebook",
            "kitob — duplicate",
            "just a sentence without a pair",
        ).joinToString("\n")
        val pairs = TextPairs.extract(text)
        assertEquals(listOf("kitob" to "book", "qalam" to "pen", "daftar" to "notebook"), pairs.map { it.front to it.back })
    }

    @Test fun highlightedWordsJoinIntoPhrasesAndDeduplicate() {
        val words = listOf(
            ScannedWord("The", 0.9f, false),
            ScannedWord("break", 0.9f, true),
            ScannedWord("down,", 0.5f, true),
            ScannedWord("was", 0.9f, false),
            ScannedWord("Break", 0.9f, true),
            ScannedWord("down", 0.9f, true),
            ScannedWord("", 1f, false),
            ScannedWord("vivid", 0.8f, true),
        )
        val phrases = highlightedPhrases(words)
        assertEquals(listOf("break down", "vivid"), phrases.map { it.text })
        assertEquals(0.5f, phrases.first().confidence)
    }

    @Test fun reviewRoutesRoundTripAndIgnoreLegacyParts() {
        val deck = ReviewScope.Deck("abc", ahead = true)
        assertEquals(deck, ReviewScope.parse(deck.routeKey))
        assertEquals(ReviewScope.Deck("abc", ahead = false), ReviewScope.parse("abc:DUE:FRONT_BACK"))
        val all = ReviewScope.AllDue("s-en")
        assertEquals(all, ReviewScope.parse(all.routeKey))
    }
}
