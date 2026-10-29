package com.example.tafakkurai.ai

import com.example.tafakkurai.ai.domain.*
import kotlin.test.Test
import kotlin.test.assertEquals

class LocalCalendarFactsTest {
    @Test
    fun current_local_day_defaults_and_relative_days_handle_calendar_boundaries() {
        assertEquals(LocalCalendarFact.Exact(TODAY), LocalCalendarFacts.parse("Read 100 pages at 22:00", TODAY))
        listOf("Bugun", "Бугун", "Today", "Сегодня").forEach {
            assertEquals(LocalCalendarFact.Exact(TODAY, true), LocalCalendarFacts.parse("$it read", TODAY), it)
        }
        listOf("Ertaga", "Эртага", "Tomorrow", "Завтра").forEach {
            assertEquals(LocalCalendarFact.Exact("2026-10-14", true), LocalCalendarFacts.parse("$it read", TODAY), it)
        }
        listOf("Kecha", "Кеча", "Yesterday", "Вчера").forEach {
            assertEquals(LocalCalendarFact.Exact("2026-10-12", true), LocalCalendarFacts.parse("$it ran", TODAY), it)
        }
        assertEquals(LocalCalendarFact.Exact("2027-01-01", true), LocalCalendarFacts.parse("Tomorrow", "2026-12-31"))
        assertEquals(LocalCalendarFact.Exact("2024-02-29", true), LocalCalendarFacts.parse("Yesterday", "2024-03-01"))
    }

    @Test
    fun explicit_iso_dotted_and_named_dates_resolve_without_interpreting_study_counts_as_dates() {
        listOf("2026-10-14", "14.10.2026", "14-oktabr 2026", "14 октября 2026", "October 14, 2026").forEach {
            assertEquals(LocalCalendarFact.Exact("2026-10-14", true), LocalCalendarFacts.parse("Read on $it", TODAY), it)
        }
        assertEquals(LocalCalendarFact.Exact(TODAY), LocalCalendarFacts.parse("Destination B2 themes 1–10", TODAY))
    }

    @Test
    fun conflicting_impossible_incomplete_and_unknown_relative_dates_require_clarification() {
        listOf("Today or tomorrow", "Bugun 2026-10-14", "2026-02-30", "30.02.2026", "2026-13-01",
            "Indin", "Day after tomorrow", "Послезавтра", "Next week", "Kelasi hafta", "На следующей неделе", "On Monday",
            "Dushanba", "In two days", "Ikki kundan keyin", "14-oktabr", "10/14/2026", "2026-1-2").forEach {
            assertEquals(LocalCalendarFact.NeedsClarification, LocalCalendarFacts.parse(it, TODAY), it)
        }
    }

    @Test
    fun date_hallucinations_are_rejected_and_historical_logs_cannot_update_today_as_completed_activity() {
        val today = LocalCalendarFact.Exact(TODAY)
        val correct = ParsedLocalIntent.Action(ProposedAction.CreateTask("Read", TODAY))
        val wrong = ParsedLocalIntent.Action(ProposedAction.CreateTask("Read", "2026-10-14"))
        val clarify = ParsedLocalIntent.Invalid(LocalActionIssue.NEEDS_CLARIFICATION)
        assertEquals(correct, LocalCalendarFacts.ground(correct, today, TODAY))
        assertEquals(clarify, LocalCalendarFacts.ground(wrong, today, TODAY))
        val log = ParsedLocalIntent.Action(ProposedAction.LogActivity("Run", "health", 20, "2026-10-12"))
        assertEquals(clarify, LocalCalendarFacts.ground(log, LocalCalendarFact.Exact("2026-10-12", true), TODAY))
        val recordedToday = ParsedLocalIntent.Action(ProposedAction.LogActivity("Run", "health", 20, TODAY))
        assertEquals(recordedToday, LocalCalendarFacts.ground(recordedToday, today, TODAY))
    }

    @Test
    fun unknown_calendar_does_not_classify_questions_and_future_habit_schedules_are_not_lost() {
        assertEquals(ParsedLocalIntent.NotLocalAction,
            LocalCalendarFacts.ground(ParsedLocalIntent.NotLocalAction, LocalCalendarFact.NeedsClarification, TODAY))
        val habit = ParsedLocalIntent.Action(ProposedAction.CreateHabit("Read", "reading"))
        assertEquals(habit, LocalCalendarFacts.ground(habit, LocalCalendarFact.Exact(TODAY), TODAY))
        assertEquals(ParsedLocalIntent.Invalid(LocalActionIssue.NEEDS_CLARIFICATION),
            LocalCalendarFacts.ground(habit, LocalCalendarFact.Exact("2026-10-14", true), TODAY))
    }

    private companion object { const val TODAY = "2026-10-13" }
}
