package com.example.tafakkurai.progression.domain

import com.example.tafakkurai.learning.domain.IslamicStudyCatalog
import com.example.tafakkurai.learning.domain.StudyKind
import com.example.tafakkurai.quran.ayahCountOf
import com.example.tafakkurai.spiritual.daysFromCivil
import uz.tafakkur.domain.model.Gamification

data class ProgressionActivity(
    val id: String,
    val feature: String,
    val type: String,
    val entityId: String,
    val localDate: String,
    val properties: Map<String, String> = emptyMap(),
)

data class LocalProgressionSnapshot(
    val totalXp: Long,
    val gamification: Gamification,
    val activeToday: Boolean,
    val streakAtRisk: Boolean,
)

/**
 * Disposable read-model accumulator, never persisted as another mutable XP store.
 * Weights/level thresholds match backend/internal/gamify/engine.go. Source and daily
 * semantic keys additionally prevent repeated toggles or merged study sessions awarding twice.
 */
class LocalProgressionAccumulator {
    private val seenEvents = mutableSetOf<String>()
    private val awards = mutableSetOf<String>()
    private val activeDays = mutableSetOf<Long>()
    private val studied = mutableMapOf<String, MutableSet<String>>()
    private var xp = 0L

    fun add(event: ProgressionActivity) {
        if (event.id.isBlank() || event.entityId.isBlank() || !seenEvents.add(event.id)) return
        val day = validLocalDay(event.localDate) ?: return
        if (event.feature == "islamic_study") {
            applyStudy(event, day)
            return
        }
        val source = "${event.feature}:${event.entityId}"
        fun award(amount: Int, key: String = source) {
            activeDays += day
            awardOnce(key, amount)
        }
        when (event.feature) {
            "prayer" -> {
                val prayer = event.properties["prayer"]
                if (prayer !in PRAYERS) return
                // Award once per prayer of its own day, whenever it was recorded: a late
                // correction of yesterday's Fajr must not collide with today's Fajr.
                val prayerDay = event.properties["date"]?.takeIf { validLocalDay(it) != null } ?: event.localDate
                val key = "prayer:$prayerDay:$prayer"
                when (event.type) {
                    "prayer_mark_changed" -> if (event.properties["state"] in setOf("ontime", "jamaat", "late", "qaza", "qada")) {
                        award(10, key)
                        if (event.properties["state"] in setOf("ontime", "jamaat")) award(5, "$key:ontime")
                    }
                    "prayer_tracked", "prayer_completed" -> award(10, key)
                    "prayer_on_time" -> { award(10, key); award(5, "$key:ontime") }
                }
            }
            "learn", "learning" -> when (event.type) {
                "lesson_completed" -> award(20)
                "quiz_completed" -> {
                    val correct = event.properties["correct"]?.toIntOrNull()
                    val total = event.properties["total"]?.toIntOrNull()
                    if (correct != null && total != null && total > 0 && correct in 0..total) award(20)
                }
                "lesson_started" -> activeDays += day
            }
            "hifz" -> when (event.type) {
                "ayah_memorized" -> {
                    val surah = event.properties["surah"]?.toIntOrNull() ?: return
                    val ayah = event.properties["ayah"]?.toIntOrNull() ?: return
                    if (surah in 1..114 && ayah in 1..ayahCountOf(surah)) award(20, "hifz:$surah:$ayah")
                }
                // Existing review events do not contain graduation state. Never claim memorized XP from a grade alone.
                "ayah_reviewed" -> if (event.properties["rating"]?.toIntOrNull() in 1..4) {
                    award(3, "hifz:review:${event.localDate}")
                }
                "ayahs_enrolled" -> activeDays += day
            }
            "quran" -> if (event.type in setOf("ayah_marked_read", "ayah_listened", "surah_started")) {
                award(3, "quran:daily:${event.localDate}")
            }
            "flashcards" -> if (event.type == "card_reviewed" && event.properties["rating"]?.toIntOrNull() in 1..4) {
                award(5, "$source:${event.localDate}")
            }
            "gratitude" -> if (event.type in setOf("entry_created", "challenge_day_completed")) award(5)
            "journal", "tafakkur", "reflect" -> if (event.type in setOf("entry_created", "reflection_created", "reflection_saved")) award(5)
            "sleep" -> if (event.type in setOf("sleep_ended", "sleep_detected", "nap_logged", "nap_detected")) award(5)
            "finance" -> if (event.type in setOf("transaction_created", "expense_recorded", "income_recorded", "savings_goal_contribution")) award(5)
            "habits" -> if (event.type == "habit_completed") award(5, "$source:${event.localDate}")
            "tasks" -> if (event.type == "task_completed" ||
                (event.type == "task_completion_changed" && event.properties["completed"] == "true")) award(5)
            "productivity" -> if (event.type == "focus_completed") award(5)
            "sport", "physical" -> if (event.type in setOf("workout_completed", "activity_completed", "sport_completed", "sport_activity_logged")) award(5)
            "dhikr" -> if (event.type == "dhikr_counted") {
                val total = event.properties["total"]?.toIntOrNull() ?: return
                val target = event.properties["target"]?.toIntOrNull() ?: return
                if (total > 0) activeDays += day
                if (target > 0 && total >= target) award(5, "$source:${event.localDate}")
            }
            "adhkar" -> if (event.type == "adhkar_item_toggled" && event.properties["completed"] == "true") {
                award(5, "$source:${event.localDate}")
            }
            "social", "thoughts" -> when (event.type) {
                "thought_published" -> award(5)
                // Mirrors the backend: once per original thought, however often the user
                // comments on it or undoes and redoes a repost.
                "thought_commented" -> event.properties["post_id"]?.let { award(2, "social:comment:$it") }
                "thought_reposted" -> event.properties["post_id"]?.let { award(2, "social:repost:$it") }
                "relationship_check_in", "interaction_logged", "social_activity_completed" -> award(5)
            }
            "tracker" -> if (event.type == "tracker_entry") award(5)
            "checkin" -> if (event.type == "daily_checkin") award(3, "daily:${event.localDate}")
        }
    }

    fun snapshot(today: String): LocalProgressionSnapshot {
        var remaining = xp
        var level = 1
        var threshold = 100L
        while (remaining >= threshold && level < Int.MAX_VALUE / 50) {
            remaining -= threshold
            level++
            threshold = 100L + (level - 1) * 50L
        }
        val currentDay = validLocalDay(today)
        var cursor = when {
            currentDay == null -> null
            currentDay in activeDays -> currentDay
            currentDay - 1 in activeDays -> currentDay - 1
            else -> null
        }
        var streak = 0
        while (cursor != null && cursor in activeDays) { streak++; cursor-- }
        return LocalProgressionSnapshot(xp, Gamification(streak, level,
            remaining.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), threshold.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()),
            activeToday = currentDay != null && currentDay in activeDays,
            streakAtRisk = currentDay != null && currentDay !in activeDays && currentDay - 1 in activeDays)
    }

    private fun applyStudy(event: ProgressionActivity, day: Long) {
        val kind = event.properties["kind"]?.let(StudyKind::fromId) ?: return
        val category = IslamicStudyCatalog.category(kind, event.properties["category_id"].orEmpty()) ?: return
        if (event.properties["title_key"] != category.titleKey ||
            event.properties["item_count"]?.toIntOrNull() != category.items.size) return
        val count = event.properties["completed_count"]?.toIntOrNull() ?: return
        if (count !in 0..category.items.size) return
        val session = "study:${kind.id}:${category.id}:${event.localDate}"
        when (event.type) {
            "study_started" -> { activeDays += day; awardOnce("$session:start", 3) }
            "item_reviewed", "study_completed" -> {
                val item = event.properties["item_id"] ?: return
                if (category.items.none { it.id == item } || event.properties["learned"] !in setOf("true", "false")) return
                if (event.type == "study_completed" && (event.properties["learned"] != "true" || count != category.items.size)) return
                activeDays += day
                if (event.properties["learned"] != "true") return
                awardOnce("$session:item:$item", 5)
                val learned = studied.getOrPut(session) { mutableSetOf() }
                learned += item
                // Merged devices may each learn part of a category without locally producing a final event.
                if (learned.size == category.items.size) awardOnce("$session:complete", 15)
            }
        }
    }

    private fun awardOnce(key: String, amount: Int) {
        if (awards.add(key)) xp += amount
    }

    private companion object {
        val PRAYERS = setOf("fajr", "dhuhr", "asr", "maghrib", "isha")
    }
}

/** Strict civil-date validation rejects impossible dates before computing a streak. */
internal fun validLocalDay(date: String): Long? {
    if (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(date)) return null
    val year = date.substring(0, 4).toIntOrNull() ?: return null
    val month = date.substring(5, 7).toIntOrNull() ?: return null
    val day = date.substring(8, 10).toIntOrNull() ?: return null
    if (year !in 1..9999 || month !in 1..12) return null
    val leap = year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)
    val days = when (month) { 2 -> if (leap) 29 else 28; 4, 6, 9, 11 -> 30; else -> 31 }
    if (day !in 1..days) return null
    return daysFromCivil(year, month, day)
}
