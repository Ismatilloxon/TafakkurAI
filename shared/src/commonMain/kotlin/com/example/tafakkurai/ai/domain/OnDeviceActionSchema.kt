package com.example.tafakkurai.ai.domain

import kotlinx.serialization.json.*

/** One provider-independent tool contract. Native engines use it for constrained decoding. */
object OnDeviceActionSchema {
    val categoryIds = setOf(
        "personal", "life", "faith", "social", "learning", "finance", "worship", "work", "islam", "programming",
        "english", "reading", "workout", "health", "sleep", "mindfulness", "study", "family", "business", "custom",
    )

    /** Task source IDs include the four manual categories and the supported balance dimensions. */
    val taskCategoryIds = setOf("personal", "work", "study", "life", "health", "social", "finance", "faith")
    /** These are the actual Habit editor IDs, so every saved habit has a localized label and axis. */
    val habitCategoryIds = setOf("islam", "programming", "english", "reading", "workout", "health",
        "sleep", "mindfulness", "study", "family", "business", "custom")

    fun taskCategory(input: String): String? = when (input) {
        "worship", "islam", "mindfulness" -> "faith"
        "workout", "sleep" -> "health"
        "reading", "english", "learning" -> "study"
        "programming" -> "work"
        "family" -> "social"
        "business" -> "finance"
        "custom" -> "personal"
        else -> input.takeIf { it in taskCategoryIds }
    }

    fun habitCategory(input: String): String? = when (input) {
        "worship", "faith" -> "islam"
        "social" -> "family"
        "learning" -> "study"
        "finance" -> "business"
        "personal", "life", "work" -> "custom"
        else -> input.takeIf { it in habitCategoryIds }
    }

    /** Only a trusted parsed clock changes the static tool schema; chat text cannot author constraints. */
    fun forClock(clock: LocalClockFact): String = forConstraints(clock, null)

    fun forFacts(clock: LocalClockFact, calendar: LocalCalendarFact): String = forConstraints(clock, calendar)

    private fun forConstraints(clock: LocalClockFact, calendar: LocalCalendarFact?): String {
        val allowedTime = when (clock) {
            is LocalClockFact.Exact -> clock.time.also { require(EXACT_CLOCK.matches(it)) }
            LocalClockFact.None, LocalClockFact.NeedsClarification -> ""
        }
        val allowedDate = (calendar as? LocalCalendarFact.Exact)?.date?.also { require(LocalCalendarFacts.validDate(it)) }
        val envelopes = baseSchema.getValue("oneOf").jsonArray.map { envelopeElement ->
            val envelope = envelopeElement.jsonObject
            val properties = envelope.getValue("properties").jsonObject
            val action = properties["action"]?.jsonObject ?: return@map envelope
            val actionVariants = action.getValue("oneOf").jsonArray.map { variantElement ->
                val variant = variantElement.jsonObject
                val fields = variant.getValue("properties").jsonObject
                val type = fields.getValue("type").jsonObject.getValue("const").jsonPrimitive.content
                if (type != "create_task" && type != "log_activity") {
                    variant
                } else {
                    var constrainedFields = fields.toMap()
                    if (type == "create_task") constrainedFields = constrainedFields +
                        ("dueTime" to buildJsonObject { put("const", allowedTime) })
                    if (allowedDate != null) constrainedFields = constrainedFields +
                        ("dueDate" to buildJsonObject { put("const", allowedDate) })
                    JsonObject(variant + ("properties" to JsonObject(constrainedFields)))
                }
            }
            val constrainedAction = JsonObject(action + ("oneOf" to JsonArray(actionVariants)))
            JsonObject(envelope + ("properties" to JsonObject(properties + ("action" to constrainedAction))))
        }
        return JsonObject(baseSchema + ("oneOf" to JsonArray(envelopes))).toString()
    }

    private val EXACT_CLOCK = Regex("(?:[01][0-9]|2[0-3]):[0-5][0-9]")
    private val baseSchema by lazy { Json.parseToJsonElement(json).jsonObject }

    val json: String = """
        {
          "oneOf": [
            {
              "type":"object", "additionalProperties":false, "required":["schemaVersion","intent"],
              "properties":{"schemaVersion":{"const":1},"intent":{"enum":["none","clarify"]}}
            },
            {
              "type":"object", "additionalProperties":false, "required":["schemaVersion","intent","action"],
              "properties":{
                "schemaVersion":{"const":1}, "intent":{"const":"action"},
                "action":{"oneOf":[
                  {
                    "type":"object", "additionalProperties":false, "required":["type","title","dueDate","categoryId"],
                    "properties":{
                      "type":{"const":"create_task"}, "title":{"type":"string","minLength":1,"maxLength":200},
                      "dueDate":{"type":"string","pattern":"^[0-9]{4}-[0-9]{2}-[0-9]{2}$"},
                      "dueTime":{"type":"string","pattern":"^(|([01][0-9]|2[0-3]):[0-5][0-9])$"},
                      "priority":{"enum":["low","medium","high"]}, "categoryId":{"enum":["personal","work","study","life","health","social","finance","faith"]}
                    }
                  },
                  {
                    "type":"object", "additionalProperties":false, "required":["type","title","categoryId","dueDate"],
                    "properties":{
                      "type":{"const":"log_activity"}, "title":{"type":"string","minLength":1,"maxLength":200},
                      "categoryId":{"enum":["personal","work","study","life","health","social","finance","faith"]}, "dueDate":{"type":"string","pattern":"^[0-9]{4}-[0-9]{2}-[0-9]{2}$"},
                      "durationMinutes":{"type":"integer","minimum":1,"maximum":1440}
                    }
                  },
                  {
                    "type":"object", "additionalProperties":false, "required":["type","name","categoryId"],
                    "properties":{
                      "type":{"const":"create_habit"}, "name":{"type":"string","minLength":1,"maxLength":160},
                      "categoryId":{"enum":["islam","programming","english","reading","workout","health","sleep","mindfulness","study","family","business","custom"]}
                    }
                  },
                  {
                    "type":"object", "additionalProperties":false, "required":["type","text"],
                    "properties":{"type":{"const":"save_gratitude"},"text":{"type":"string","minLength":1,"maxLength":4000}}
                  },
                  {
                    "type":"object", "additionalProperties":false, "required":["type","surahNumber"],
                    "properties":{"type":{"const":"start_hifz"},"surahNumber":{"type":"integer","minimum":1,"maximum":114}}
                  },
                  {
                    "type":"object", "additionalProperties":false, "required":["type","sourceTitle","fromTheme","toTheme"],
                    "properties":{
                      "type":{"const":"create_flashcards"}, "sourceTitle":{"type":"string","minLength":1,"maxLength":200},
                      "fromTheme":{"type":"integer","minimum":1,"maximum":200}, "toTheme":{"type":"integer","minimum":1,"maximum":200}
                    }
                  }
                ]}
              }
            }
          ]
        }
    """.trimIndent()
}
