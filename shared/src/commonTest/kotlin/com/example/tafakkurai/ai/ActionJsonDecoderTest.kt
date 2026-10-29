package com.example.tafakkurai.ai

import com.example.tafakkurai.ai.data.ActionJsonDecoder
import com.example.tafakkurai.ai.domain.*
import com.example.tafakkurai.tasks.domain.TaskPriority
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ActionJsonDecoderTest {
    private val decoder = ActionJsonDecoder()

    @Test
    fun valid_keywordless_task_arguments_map_to_a_typed_action() {
        val result = decoder.decode(action("""{"type":"create_task","title":"100 ta salovot","dueDate":"2026-10-13","dueTime":"22:00","categoryId":"islam","priority":"high"}"""))
        assertEquals(ParsedLocalIntent.Action(ProposedAction.CreateTask(
            "100 ta salovot", "2026-10-13", "22:00", TaskPriority.HIGH, "faith",
        )), result)
    }

    @Test
    fun defaults_are_explicit_and_do_not_invent_missing_required_arguments() {
        val result = decoder.decode(action("""{"type":"create_task","title":"Read","dueDate":"2026-10-14"}"""))
        assertEquals(ParsedLocalIntent.Action(ProposedAction.CreateTask("Read", "2026-10-14")), result)
        invalid(action("""{"type":"create_task","title":"Read"}"""))
        invalid(action("""{"type":"create_task","dueDate":"2026-10-14"}"""))
    }

    @Test
    fun model_categories_are_resolved_to_real_task_and_habit_source_ids() {
        val taskAliases = mapOf("worship" to "faith", "islam" to "faith", "workout" to "health",
            "sleep" to "health", "reading" to "study", "english" to "study", "programming" to "work",
            "family" to "social", "business" to "finance")
        taskAliases.forEach { (input, expected) ->
            val task = assertIs<ProposedAction.CreateTask>(assertIs<ParsedLocalIntent.Action>(decoder.decode(action(
                """{"type":"create_task","title":"Real intention","dueDate":"2026-10-13","categoryId":"$input"}""",
            ))).value)
            assertEquals(expected, task.categoryId, input)
            val logged = assertIs<ProposedAction.LogActivity>(assertIs<ParsedLocalIntent.Action>(decoder.decode(action(
                """{"type":"log_activity","title":"Recorded activity","dueDate":"2026-10-13","categoryId":"$input"}""",
            ))).value)
            assertEquals(expected, logged.categoryId, input)
        }
        mapOf("worship" to "islam", "social" to "family", "learning" to "study",
            "finance" to "business", "work" to "custom").forEach { (input, expected) ->
            val habit = assertIs<ProposedAction.CreateHabit>(assertIs<ParsedLocalIntent.Action>(decoder.decode(action(
                """{"type":"create_habit","name":"Real intention","categoryId":"$input"}""",
            ))).value)
            assertEquals(expected, habit.categoryId, input)
            assertTrue(habit.categoryId in OnDeviceActionSchema.habitCategoryIds)
        }
    }

    @Test
    fun all_supported_mutations_map_without_model_supplied_source_text_or_surah_names() {
        val requests = listOf(
            """{"type":"log_activity","title":"Run","categoryId":"health","dueDate":"2026-10-13","durationMinutes":20}""",
            """{"type":"create_habit","name":"Read daily","categoryId":"reading"}""",
            """{"type":"save_gratitude","text":"A peaceful day"}""",
            """{"type":"start_hifz","surahNumber":112}""",
            """{"type":"create_flashcards","sourceTitle":"My source","fromTheme":1,"toTheme":10}""",
        )
        requests.forEach { assertIs<ParsedLocalIntent.Action>(decoder.decode(action(it))) }
        val hifz = assertIs<ParsedLocalIntent.Action>(decoder.decode(action(requests[3]))).value
        assertEquals(ProposedAction.StartHifz(112, "Al-Ikhlas"), hifz)
        invalid(action("""{"type":"start_hifz","surahNumber":112,"surahName":"Invented"}"""))
        invalid(action("""{"type":"create_flashcards","sourceTitle":"My source","fromTheme":1,"toTheme":10,"content":"Invented book"}"""))
    }

    @Test
    fun conversational_and_ambiguous_requests_are_distinct_and_cannot_hide_an_action() {
        assertEquals(ParsedLocalIntent.NotLocalAction, decoder.decode("""{"schemaVersion":1,"intent":"none"}"""))
        assertEquals(ParsedLocalIntent.Invalid(LocalActionIssue.NEEDS_CLARIFICATION),
            decoder.decode("""{"schemaVersion":1,"intent":"clarify"}"""))
        invalid("""{"schemaVersion":1,"intent":"none","action":{"type":"save_gratitude","text":"x"}}""")
        invalid("""{"schemaVersion":1,"intent":"clarify","message":"Unlocalized generated question"}""")
    }

    @Test
    fun invalid_types_bounds_dates_categories_and_unknown_fields_fail_closed() {
        listOf(
            """{"type":"create_task","title":" ","dueDate":"2026-10-13"}""",
            """{"type":"create_task","title":"Read","dueDate":"2026-02-30"}""",
            """{"type":"create_task","title":"Read","dueDate":"2026-10-13","dueTime":"25:00"}""",
            """{"type":"create_task","title":"Read","dueDate":"2026-10-13","priority":"critical"}""",
            """{"type":"create_task","title":"Read","dueDate":"2026-10-13","categoryId":"invented"}""",
            """{"type":"create_task","title":"Read","dueDate":"2026-10-13","dueTime":null}""",
            """{"type":"log_activity","title":"Run","categoryId":"health","dueDate":"2026-10-13","durationMinutes":0}""",
            """{"type":"log_activity","title":"Run","categoryId":"health","dueDate":"2026-10-13","durationMinutes":1441}""",
            """{"type":"start_hifz","surahNumber":"112"}""",
            """{"type":"start_hifz","surahNumber":112.5}""",
            """{"type":"start_hifz","surahNumber":115}""",
            """{"type":"create_flashcards","sourceTitle":"Source","fromTheme":10,"toTheme":1}""",
            """{"type":"create_flashcards","sourceTitle":"Source","fromTheme":1,"toTheme":201}""",
            """{"type":"delete_everything"}""",
        ).forEach { invalid(action(it)) }
        invalid(action("""{"type":"create_task","title":"${"x".repeat(201)}","dueDate":"2026-10-13"}"""))
        invalid("""{"schemaVersion":"1","intent":"none"}""")
        invalid("""{"schemaVersion":2,"intent":"none"}""")
        invalid("""{"schemaVersion":2,"schemaVersion":1,"intent":"none"}""")
        invalid(action("""{"type":"create_task","title":"One","title":"Two","dueDate":"2026-10-13"}"""))
        invalid("""{"schemaVersion":1,"intent":"action"}""")
        invalid("[]")
        invalid("[".repeat(4000) + "]".repeat(4000))
        invalid("not JSON")
        invalid("```json\n${action("""{"type":"save_gratitude","text":"Good"}""")}\n```")
        invalid("x".repeat(OnDeviceGenerationRequest.MAX_OUTPUT_CHARACTERS + 1))
    }

    @Test
    fun provider_schema_is_valid_json_and_contains_the_same_action_versions() {
        Json.parseToJsonElement(OnDeviceActionSchema.json)
        listOf("create_task", "log_activity", "create_habit", "save_gratitude", "start_hifz", "create_flashcards")
            .forEach { assertTrue(OnDeviceActionSchema.json.contains(it)) }
        assertTrue(OnDeviceActionSchema.json.contains("additionalProperties"))
    }

    private fun invalid(json: String) {
        assertEquals(ParsedLocalIntent.Invalid(LocalActionIssue.INVALID_ARGUMENTS), decoder.decode(json), json.take(200))
    }
    private fun action(body: String) = """{"schemaVersion":1,"intent":"action","action":$body}"""
}
