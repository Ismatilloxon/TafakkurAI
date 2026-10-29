package com.example.tafakkurai.ai

import com.example.tafakkurai.ai.domain.*
import kotlin.test.Test
import kotlin.test.assertEquals

class LocalRecurrenceFactsTest {
    @Test
    fun untimed_daily_habit_in_the_screenshot_is_representable_in_both_uzbek_scripts() {
        val habit = ParsedLocalIntent.Action(ProposedAction.CreateHabit("Kitob o‘qish", "reading"))
        listOf("Odat yarat: har kuni kitob o‘qish", "Одат ярат: ҳар куни китоб ўқиш").forEach { text ->
            assertEquals(LocalRecurrenceFact.Daily, LocalRecurrenceFacts.parse(text), text)
            assertEquals(habit, ground(habit, text), text)
        }
    }

    @Test
    fun clear_daily_recurrence_is_recognized_without_classifying_the_action() {
        listOf("Read every day", "Read everyday", "Read daily", "Read each day",
            "Читать каждый день", "Читать каждыйдень", "Читать ежедневно")
            .forEach { assertEquals(LocalRecurrenceFact.Daily, LocalRecurrenceFacts.parse(it), it) }
        listOf("Read today", "Bugun kitob o‘qish", "В пятницу прочитать книгу", "Read two chapters",
            "My everydayness has changed")
            .forEach { assertEquals(LocalRecurrenceFact.None, LocalRecurrenceFacts.parse(it), it) }
    }

    @Test
    fun daily_recurrence_cannot_silently_become_a_single_task() {
        val task = ParsedLocalIntent.Action(ProposedAction.CreateTask("Kitob o‘qish", "2026-10-13"))
        listOf("Vazifa qo‘sh: har kuni kitob o‘qish", "Вазифа қўш: ҳар куни китоб ўқиш",
            "Create a task to read every day", "Har kuni 22:00 da kitob o‘qish")
            .forEach { assertEquals(clarify, ground(task, it), it) }
        assertEquals(task, ground(task, "Bugun kitob o‘qish"))
    }

    @Test
    fun unsupported_recurrence_is_preserved_instead_of_falling_back_to_a_daily_habit() {
        listOf("Har hafta kitob o‘qish", "Ҳар ҳафта китоб ўқиш", "Har ikki kunda kitob o‘qish",
            "Ҳар 2 кунда китоб ўқиш", "Har dushanba kitob o‘qish", "Ish kunlari kitob o‘qish",
            "Dushanba kunlari kitob o‘qish", "Read every week", "Read every two days",
            "Read every 2 days", "Read weekly", "Read monthly", "Read on weekdays",
            "Read every Monday", "Read on Mondays", "Read every other day", "Read every few days",
            "Kunora kitob o‘qish", "Read twice a day", "Read every day except Sunday",
            "Read daily twice", "Har kuni ikki marta kitob o‘qish", "Har kuni emas",
            "Читать каждую неделю", "Читать каждые два дня", "Читать по понедельникам",
            "Читать раз в неделю", "Читать еженедельно", "Читать каждый день кроме воскресенья",
            "Read daily and every Monday")
            .forEach { assertEquals(LocalRecurrenceFact.Unsupported, LocalRecurrenceFacts.parse(it), it) }
    }

    @Test
    fun multiple_daily_occurrences_cannot_be_saved_with_the_default_one_occurrence_target() {
        val habit = ParsedLocalIntent.Action(ProposedAction.CreateHabit("Read", "reading"))
        listOf("Create a habit: read twice daily", "Read two times daily", "Read 2 times every day",
            "Read each day two times", "Ikki marta har kuni kitob o‘qish",
            "Икки марта ҳар куни китоб ўқиш", "Читать дважды ежедневно",
            "Читать каждый день два раза")
            .forEach { text ->
                assertEquals(LocalRecurrenceFact.Unsupported, LocalRecurrenceFacts.parse(text), text)
                assertEquals(clarify, ground(habit, text), text)
            }
    }

    @Test
    fun timed_ambiguous_prayer_relative_and_custom_habits_still_require_clarification() {
        val habit = ParsedLocalIntent.Action(ProposedAction.CreateHabit("Kitob o‘qish", "reading"))
        listOf("Har kuni 22:00 da kitob o‘qish", "Har kuni kechki o‘nda kitob o‘qish",
            "Har kuni soat o‘nda kitob o‘qish", "Har kuni bomdoddan keyin kitob o‘qish",
            "Har hafta kitob o‘qish", "Har ikki kunda kitob o‘qish", "Read on weekdays")
            .forEach { assertEquals(clarify, ground(habit, it), it) }
        assertEquals(habit, ground(habit, "Kitob o‘qish odatini yarat"))
    }

    @Test
    fun recurrence_and_clock_guards_leave_non_action_questions_unchanged() {
        listOf("Men har kuni qaysi surani o‘qishim kerak?", "How do I read every week?",
            "Как читать каждый день после фаджр?", "What should I do at ten?")
            .forEach { text -> assertEquals(ParsedLocalIntent.NotLocalAction,
                ground(ParsedLocalIntent.NotLocalAction, text), text) }
        assertEquals("VerifiedRecurrence=daily", LocalRecurrenceFact.Daily.promptFact)
        assertEquals("VerifiedRecurrence=unsupported", LocalRecurrenceFact.Unsupported.promptFact)
        assertEquals(LocalRecurrenceFact.Unsupported, LocalRecurrenceFacts.parse("x".repeat(4001)))
    }

    private fun ground(intent: ParsedLocalIntent, text: String): ParsedLocalIntent =
        LocalTemporalFacts.ground(intent, LocalTemporalFacts.parse(text), LocalRecurrenceFacts.parse(text))

    private val clarify = ParsedLocalIntent.Invalid(LocalActionIssue.NEEDS_CLARIFICATION)
}
