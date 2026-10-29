package com.example.tafakkurai.ai.data

import com.example.tafakkurai.ai.domain.*
import com.example.tafakkurai.habits.dateKeyOf
import com.example.tafakkurai.habits.dayNumberOfKey
import com.example.tafakkurai.quran.SURAH_CATALOG
import com.example.tafakkurai.tasks.domain.TaskPriority
import kotlinx.serialization.json.*

/** Converts untrusted generated arguments into domain values; no writes or silent corrections. */
class ActionJsonDecoder {
    fun decode(output: String): ParsedLocalIntent {
        if (output.length > OnDeviceGenerationRequest.MAX_OUTPUT_CHARACTERS) return invalid()
        return try {
            require(!hasDuplicateOrDeepObjects(output))
            val envelope = Json.parseToJsonElement(output) as? JsonObject ?: return invalid()
            require(envelope.integer("schemaVersion") == 1)
            when (envelope.string("intent")) {
                "none" -> {
                    envelope.fields("schemaVersion", "intent")
                    ParsedLocalIntent.NotLocalAction
                }
                "clarify" -> {
                    envelope.fields("schemaVersion", "intent")
                    ParsedLocalIntent.Invalid(LocalActionIssue.NEEDS_CLARIFICATION)
                }
                "action" -> {
                    envelope.fields("schemaVersion", "intent", "action")
                    val action = decodeAction(envelope["action"] as? JsonObject ?: return invalid())
                    validateProposedAction(action)?.let { return ParsedLocalIntent.Invalid(it) }
                    ParsedLocalIntent.Action(action)
                }
                else -> invalid()
            }
        } catch (_: Exception) { invalid() }
    }

    private fun decodeAction(value: JsonObject): ProposedAction = when (value.string("type")) {
        "create_task" -> {
            value.fields("type", "title", "dueDate", "dueTime", "priority", "categoryId")
            val priority = value.optionalString("priority") ?: "medium"
            ProposedAction.CreateTask(
                value.string("title"), value.string("dueDate"), value.optionalString("dueTime").orEmpty(),
                TaskPriority.entries.firstOrNull { it.id == priority } ?: error("Invalid priority"),
                value.taskCategory("personal"),
            )
        }
        "log_activity" -> {
            value.fields("type", "title", "categoryId", "dueDate", "durationMinutes")
            ProposedAction.LogActivity(value.string("title"), value.taskCategory(),
                if ("durationMinutes" in value) value.integer("durationMinutes") else null, value.string("dueDate"))
        }
        "create_habit" -> {
            value.fields("type", "name", "categoryId")
            ProposedAction.CreateHabit(value.string("name"),
                OnDeviceActionSchema.habitCategory(value.optionalString("categoryId") ?: "custom")
                    ?: error("Invalid habit category"))
        }
        "save_gratitude" -> {
            value.fields("type", "text")
            ProposedAction.SaveGratitude(value.string("text"))
        }
        "start_hifz" -> {
            value.fields("type", "surahNumber")
            val number = value.integer("surahNumber")
            val surah = SURAH_CATALOG.firstOrNull { it.number == number }
                ?: error("Invalid surah")
            ProposedAction.StartHifz(surah.number, surah.nameEnglish)
        }
        "create_flashcards" -> {
            value.fields("type", "sourceTitle", "fromTheme", "toTheme")
            ProposedAction.CreateFlashcards(value.string("sourceTitle"), value.integer("fromTheme"), value.integer("toTheme"))
        }
        else -> error("Invalid action")
    }

    private fun JsonObject.fields(vararg allowed: String) { require(keys.all { it in allowed }) }
    private fun JsonObject.string(key: String): String {
        val value = get(key) as? JsonPrimitive ?: error("Missing string")
        require(value.isString)
        return value.content
    }
    private fun JsonObject.optionalString(key: String): String? = if (key in this) string(key) else null
    private fun JsonObject.taskCategory(default: String? = null): String {
        val input = if (default == null) string("categoryId") else optionalString("categoryId") ?: default
        return OnDeviceActionSchema.taskCategory(input) ?: error("Invalid task category")
    }
    private fun JsonObject.integer(key: String): Int {
        val value = get(key) as? JsonPrimitive ?: error("Missing integer")
        require(!value.isString)
        return value.intOrNull ?: error("Invalid integer")
    }
    private fun invalid() = ParsedLocalIntent.Invalid(LocalActionIssue.INVALID_ARGUMENTS)
}

/** Defense in depth for preview and execution, including callers that bypass model decoding. */
internal fun validateProposedAction(action: ProposedAction): LocalActionIssue? {
    val valid = when (action) {
        is ProposedAction.CreateTask -> action.title.validText(200) && action.dueDate.validDate() &&
            (action.dueTime.isEmpty() || ACTION_TIME.matches(action.dueTime)) && action.categoryId in OnDeviceActionSchema.taskCategoryIds
        is ProposedAction.LogActivity -> action.title.validText(200) && action.dueDate.validDate() &&
            action.categoryId in OnDeviceActionSchema.taskCategoryIds && (action.durationMinutes == null || action.durationMinutes in 1..1440)
        is ProposedAction.CreateHabit -> action.name.validText(160) && action.categoryId in OnDeviceActionSchema.habitCategoryIds
        is ProposedAction.SaveGratitude -> action.text.validText(4000)
        is ProposedAction.StartHifz -> SURAH_CATALOG.any { it.number == action.surahNumber && it.nameEnglish == action.surahName }
        is ProposedAction.CreateFlashcards -> action.sourceTitle.validText(200) &&
            action.fromTheme in 1..200 && action.toTheme in action.fromTheme..200 && action.subjectId == LOCAL_VOCABULARY_SUBJECT_ID
    }
    return if (valid) null else LocalActionIssue.INVALID_ARGUMENTS
}

private fun String.validText(limit: Int) = isNotBlank() && length <= limit && none { it == '\u0000' }
private fun String.validDate(): Boolean = ACTION_DATE.matches(this) &&
    substring(0, 4).toInt() in 1970..9999 &&
    dayNumberOfKey(this)?.let { dateKeyOf(it) == this } == true
private val ACTION_DATE = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")
private val ACTION_TIME = Regex("(?:[01][0-9]|2[0-3]):[0-5][0-9]")

/** Reject ambiguous duplicate keys and excessive depth before recursive JSON decoding. */
private fun hasDuplicateOrDeepObjects(json: String): Boolean {
    val scopes = mutableListOf<MutableSet<String>?>()
    var index = 0
    while (index < json.length) {
        when (json[index]) {
            '{' -> scopes.add(mutableSetOf())
            '[' -> scopes.add(null)
            '}', ']' -> scopes.removeAt(scopes.lastIndex)
            '"' -> {
                val start = index++
                var escaped = false
                while (index < json.length) {
                    val char = json[index++]
                    if (!escaped && char == '"') break
                    escaped = !escaped && char == '\\'
                }
                var following = index
                while (following < json.length && json[following].isWhitespace()) following++
                if (following < json.length && json[following] == ':') {
                    val key = Json.parseToJsonElement(json.substring(start, index)).jsonPrimitive.content
                    if (scopes.lastOrNull()?.add(key) == false) return true
                }
                continue
            }
        }
        if (scopes.size > 2) return true
        index++
    }
    return false
}
