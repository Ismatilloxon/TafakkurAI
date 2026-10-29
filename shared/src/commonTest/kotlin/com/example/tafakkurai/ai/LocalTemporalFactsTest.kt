package com.example.tafakkurai.ai

import com.example.tafakkurai.ai.domain.*
import kotlin.test.Test
import kotlin.test.assertEquals

class LocalTemporalFactsTest {
    @Test
    fun uzbek_written_clocks_are_grounded_in_latin_and_cyrillic_without_using_activity_counts() {
        listOf(
            "Bugun kechki o‘nda yuzta salovot aytishni eslat" to "22:00",
            "Бугун кечки ўнда юзта саловот айтишни эслат" to "22:00",
            "Ertaga ertalab oʻnda 100 ta salovot" to "10:00",
            "Эртага эрталаб ўнда 100 та саловот" to "10:00",
            "Kechki o'n birda kitob o‘qi" to "23:00",
            "Bugun 22:00 da 100 ta salovot" to "22:00",
        ).forEach { (text, time) -> assertEquals(LocalClockFact.Exact(time), LocalTemporalFacts.parse(text), text) }
    }

    @Test
    fun english_and_russian_periods_only_resolve_clear_clocks() {
        listOf(
            "Remind me at ten in the evening" to "22:00",
            "Remind me at ten in the morning" to "10:00",
            "Remind me at 10:30 pm" to "22:30",
            "Remind me at 7:30" to "07:30",
            "Напомни в десять вечера" to "22:00",
            "Вечером в десять прочитай книгу" to "22:00",
            "Напомни в десять утра" to "10:00",
        ).forEach { (text, time) -> assertEquals(LocalClockFact.Exact(time), LocalTemporalFacts.parse(text), text) }
    }

    @Test
    fun dates_study_ranges_counts_and_durations_are_not_invented_as_clocks() {
        listOf("2026-10-13 kuni 100 ta salovot", "Destination B2 themes 1–10", "Read 100 pages",
            "Ikki soat kitob o‘qishni rejalashtir", "Log 20 minutes of running", "Read surah 12:34",
            "12:34 oyatni o‘qishni rejalashtir", "12:34 оятни ўқишни режалаштир", "Read 12:34 ayah")
            .forEach { assertEquals(LocalClockFact.None, LocalTemporalFacts.parse(it), it) }
    }

    @Test
    fun ambiguous_invalid_relative_or_multiple_clocks_require_clarification() {
        listOf("Soat o‘nda eslat", "Remind me at ten", "Bugun 10:00 yoki 22:00 da",
            "Book from 10:00 to 12:00", "Soat 25:00 da eslat", "At 10:99", "At 12:1",
            "Ertaga bomdoddan keyin eslat", "Remind me after fajr", "In two hours remind me",
            "Remind me around 22:00", "Remind me after ten pm")
            .forEach { assertEquals(LocalClockFact.NeedsClarification, LocalTemporalFacts.parse(it), it) }
    }

    @Test
    fun recurrence_does_not_hide_or_invent_clock_facts() {
        listOf("Odat yarat: har kuni kitob o‘qish", "Одат ярат: ҳар куни китоб ўқиш",
            "Read every day", "Read every week", "Читать каждый день")
            .forEach { assertEquals(LocalClockFact.None, LocalTemporalFacts.parse(it), it) }
        assertEquals(LocalClockFact.Exact("22:00"), LocalTemporalFacts.parse("Har kuni 22:00 da eslat"))
        assertEquals(LocalClockFact.Exact("22:00"), LocalTemporalFacts.parse("Ҳар куни кечки ўнда китоб ўқи"))
        assertEquals(LocalClockFact.NeedsClarification, LocalTemporalFacts.parse("Har kuni soat o‘nda eslat"))
        assertEquals(LocalClockFact.NeedsClarification, LocalTemporalFacts.parse("Har kuni bomdoddan keyin eslat"))
    }

    @Test
    fun verified_clock_fills_missing_time_but_rejects_conflicting_or_invented_time() {
        val task = ParsedLocalIntent.Action(ProposedAction.CreateTask("100 ta salovot", "2026-10-13"))
        val verified = LocalClockFact.Exact("22:00")
        assertEquals(ParsedLocalIntent.Action((task.value as ProposedAction.CreateTask).copy(dueTime = "22:00")),
            LocalTemporalFacts.ground(task, verified))
        val wrong = ParsedLocalIntent.Action((task.value as ProposedAction.CreateTask).copy(dueTime = "19:00"))
        val clarify = ParsedLocalIntent.Invalid(LocalActionIssue.NEEDS_CLARIFICATION)
        assertEquals(clarify, LocalTemporalFacts.ground(wrong, verified))
        assertEquals(clarify, LocalTemporalFacts.ground(wrong, LocalClockFact.None))
        assertEquals(clarify, LocalTemporalFacts.ground(task, LocalClockFact.NeedsClarification))
        assertEquals(task, LocalTemporalFacts.ground(task, LocalClockFact.None))
    }

    @Test
    fun temporal_grounding_never_classifies_intent_and_rejects_unrepresentable_habit_schedules() {
        assertEquals(ParsedLocalIntent.NotLocalAction,
            LocalTemporalFacts.ground(ParsedLocalIntent.NotLocalAction, LocalClockFact.NeedsClarification))
        val habit = ParsedLocalIntent.Action(ProposedAction.CreateHabit("Read daily", "reading"))
        assertEquals(habit, LocalTemporalFacts.ground(habit, LocalClockFact.None))
        val clarify = ParsedLocalIntent.Invalid(LocalActionIssue.NEEDS_CLARIFICATION)
        assertEquals(clarify, LocalTemporalFacts.ground(habit, LocalClockFact.NeedsClarification))
        assertEquals(clarify, LocalTemporalFacts.ground(habit, LocalClockFact.Exact("22:00")))
    }
}
