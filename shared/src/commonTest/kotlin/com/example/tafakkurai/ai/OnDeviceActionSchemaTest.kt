package com.example.tafakkurai.ai

import com.example.tafakkurai.ai.domain.LocalClockFact
import com.example.tafakkurai.ai.domain.LocalCalendarFact
import com.example.tafakkurai.ai.domain.OnDeviceActionSchema
import kotlinx.serialization.json.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith

class OnDeviceActionSchemaTest {
    @Test
    fun exact_clock_constrains_only_task_time_without_mutating_the_shared_contract() {
        val original = OnDeviceActionSchema.json
        val derived = OnDeviceActionSchema.forClock(LocalClockFact.Exact("22:00"))
        val task = taskVariant(derived)
        assertEquals(buildJsonObject { put("const", "22:00") }, task.getValue("properties").jsonObject.getValue("dueTime"))
        assertEquals(taskVariant(original).getValue("required"), task.getValue("required"))
        val originalFields = taskVariant(original).getValue("properties").jsonObject
        val derivedFields = task.getValue("properties").jsonObject
        assertEquals(originalFields - "dueTime", derivedFields - "dueTime")
        assertEquals(original, OnDeviceActionSchema.json)
        assertEquals("07:30", taskVariant(OnDeviceActionSchema.forClock(LocalClockFact.Exact("07:30")))
            .getValue("properties").jsonObject.getValue("dueTime").jsonObject.getValue("const").jsonPrimitive.content)
    }

    @Test
    fun absent_or_ambiguous_clock_prohibits_invented_time_without_forcing_an_action() {
        for (clock in listOf(LocalClockFact.None, LocalClockFact.NeedsClarification)) {
            val schema = OnDeviceActionSchema.forClock(clock)
            val root = Json.parseToJsonElement(schema).jsonObject
            val task = taskVariant(schema)
            assertEquals("", task.getValue("properties").jsonObject.getValue("dueTime")
                .jsonObject.getValue("const").jsonPrimitive.content)
            assertFalse(task.getValue("required").jsonArray.any { it.jsonPrimitive.content == "dueTime" })
            assertEquals(Json.parseToJsonElement(OnDeviceActionSchema.json).jsonObject.getValue("oneOf")
                .jsonArray.first(), root.getValue("oneOf").jsonArray.first())
        }
        assertFailsWith<IllegalArgumentException> {
            OnDeviceActionSchema.forClock(LocalClockFact.Exact("22:00\",\"type\":\"invented"))
        }
    }

    @Test
    fun verified_calendar_constrains_task_and_recorded_activity_dates_without_forcing_intent() {
        val schema = Json.parseToJsonElement(OnDeviceActionSchema.forFacts(LocalClockFact.Exact("22:00"),
            LocalCalendarFact.Exact("2026-10-13", true))).jsonObject
        val variants = schema.getValue("oneOf").jsonArray.last().jsonObject.getValue("properties")
            .jsonObject.getValue("action").jsonObject.getValue("oneOf").jsonArray
        for (variant in variants.take(2)) {
            assertEquals(buildJsonObject { put("const", "2026-10-13") },
                variant.jsonObject.getValue("properties").jsonObject.getValue("dueDate"))
        }
        assertEquals(Json.parseToJsonElement(OnDeviceActionSchema.json).jsonObject.getValue("oneOf")
            .jsonArray.first(), schema.getValue("oneOf").jsonArray.first())
        assertEquals(OnDeviceActionSchema.forClock(LocalClockFact.None),
            OnDeviceActionSchema.forFacts(LocalClockFact.None, LocalCalendarFact.NeedsClarification))
    }

    @Test
    fun generated_categories_match_the_source_editors_and_are_required() {
        val variants = Json.parseToJsonElement(OnDeviceActionSchema.json).jsonObject
            .getValue("oneOf").jsonArray.last().jsonObject.getValue("properties").jsonObject
            .getValue("action").jsonObject.getValue("oneOf").jsonArray.map { it.jsonObject }
        for (variant in variants.take(3)) {
            val fields = variant.getValue("properties").jsonObject
            val type = fields.getValue("type").jsonObject.getValue("const").jsonPrimitive.content
            val expected = if (type == "create_habit") OnDeviceActionSchema.habitCategoryIds else OnDeviceActionSchema.taskCategoryIds
            assertEquals(expected, fields.getValue("categoryId").jsonObject.getValue("enum").jsonArray
                .map { it.jsonPrimitive.content }.toSet())
            kotlin.test.assertTrue(variant.getValue("required").jsonArray.any { it.jsonPrimitive.content == "categoryId" })
        }
    }

    private fun taskVariant(schema: String): JsonObject = Json.parseToJsonElement(schema).jsonObject
        .getValue("oneOf").jsonArray.last().jsonObject.getValue("properties").jsonObject
        .getValue("action").jsonObject.getValue("oneOf").jsonArray
        .map { it.jsonObject }.first { variant -> variant.getValue("properties").jsonObject
            .getValue("type").jsonObject.getValue("const").jsonPrimitive.content == "create_task" }
}
