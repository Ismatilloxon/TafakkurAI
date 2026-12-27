package com.example.tafakkurai.surfaces.data

import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.dhikr.DhikrStore
import com.example.tafakkurai.flashcards.FlashcardStore
import com.example.tafakkurai.habits.HabitStatus
import com.example.tafakkurai.habits.HabitStore
import com.example.tafakkurai.integration.ActivityIntegrationCoordinator
import com.example.tafakkurai.prayer.PrayerMark
import com.example.tafakkurai.prayer.PrayerMarkStore
import com.example.tafakkurai.surfaces.domain.SurfaceCommand
import com.example.tafakkurai.surfaces.domain.isValidFor
import com.example.tafakkurai.surfaces.session.SurfaceSessionRepository
import com.example.tafakkurai.surfaces.session.domain.commandVersion
import com.example.tafakkurai.tasks.data.TaskStore
import com.example.tafakkurai.quran.hifz.HifzStore
import org.koin.core.Koin

/** Commits the command receipt with the owning feature's state/event transaction. */
internal class SurfaceCommandHandler(private val koin: Koin, private val snapshots: SurfaceSnapshotFactory) {
    private inline fun <reified T : Any> get(): T = koin.get()

    fun execute(command: SurfaceCommand, owner: String, date: String, now: Long): Boolean {
        if (!command.isValidFor(owner, date)) return false
        val db = get<TafakkurDb>()
        val receipt = "command:$owner:$date:${command.id}"
        val fingerprint = "${command.name}|${command.entityId}|${command.value}"
        val previous = db.nativeSurfaceQueries.selectOne(receipt).executeAsOneOrNull()
        if (previous != null) return previous == fingerprint
        val result = runCatching {
            db.transaction {
                check(apply(command, owner, now)) { "Native action failed" }
                db.nativeSurfaceQueries.put(receipt, fingerprint)
            }
            get<ActivityIntegrationCoordinator>().reconcile()
            true
        }.getOrElse {
            // Existing stores mirror rows in memory. Restore them if the outer receipt
            // transaction failed so no UI can present a rolled-back write as completed.
            get<TaskStore>().refresh()
            get<HabitStore>().refresh()
            get<PrayerMarkStore>().refresh()
            get<DhikrStore>().reload()
            get<SurfaceSessionRepository>().refresh()
            false
        }
        if (result) {
            // Retain receipts for the only actionable civil date. Old commands are rejected
            // by the date gate, so their receipts need not grow without bound.
            db.nativeSurfaceQueries.selectAll().executeAsList().filter {
                it.stateKey.startsWith("command:") && !it.stateKey.startsWith("command:$owner:$date:")
            }.forEach { db.nativeSurfaceQueries.remove(it.stateKey) }
        }
        return result
    }

    private fun apply(command: SurfaceCommand, owner: String, now: Long): Boolean = when (command.name) {
        "task_complete" -> {
            val store = get<TaskStore>()
            val task = store.byId(command.entityId)
            task != null && task.dueDate == command.localDate && (task.completed ||
                (task.statusChangedAt.toString() == command.value && store.setCompleted(task.id, true)))
        }
        "habit_complete" -> {
            val store = get<HabitStore>()
            val habit = store.byId(command.entityId)
            if (habit == null || habit !in store.scheduledOn(command.localDate)) false else {
                if (store.entry(habit.id, command.localDate)?.status != HabitStatus.DONE) {
                    if ((store.entry(habit.id, command.localDate)?.updatedAt ?: 0).toString() != command.value) false
                    else { store.setProgress(habit.id, habit.goalTarget, command.localDate); store.entry(habit.id, command.localDate)?.status == HabitStatus.DONE }
                } else true
            }
        }
        "prayer_complete" -> {
            val scheduled = snapshots.prayerTimes(owner, now).firstOrNull { it.key == command.entityId && it.date == command.localDate }
            if (scheduled == null || scheduled.at > now) false
            else get<PrayerMarkStore>().let { store ->
                store.stateOf(command.entityId) != PrayerMark.NONE ||
                    store.setMark(command.entityId, PrayerMark.ONTIME)
            }
        }
        "dhikr_increment" -> {
            val store = get<DhikrStore>()
            val previous = command.value.substringBefore(':').toIntOrNull()
            val revision = get<TafakkurDb>().nativeSurfaceQueries.dhikrRevision(owner,
                "dhikr:${command.localDate}:${command.entityId}", command.localDate).executeAsOneOrNull().orEmpty()
            if (store.selected.id != command.entityId || previous == null || store.count != previous ||
                command.value != "$previous:$revision") false
            else { store.increment(); store.count == previous + 1 }
        }
        "dhikr_reset" -> {
            val store = get<DhikrStore>()
            val previous = store.count
            if (store.selected.id != command.entityId || command.value != previous.toString()) false
            else store.reset()
        }
        "session_pause", "session_resume", "session_end" -> {
            val sessions = get<SurfaceSessionRepository>()
            sessions.refresh()
            val current = sessions.sessions.value.firstOrNull { it.id == command.entityId }
            current != null && current.commandVersion == command.value && when (command.name) {
                "session_pause" -> sessions.pause(command.entityId)
                "session_resume" -> sessions.resume(command.entityId)
                else -> sessions.end(command.entityId)
            }
        }
        "session_add_time" -> {
            val sessions = get<SurfaceSessionRepository>()
            sessions.refresh()
            val current = sessions.sessions.value.firstOrNull { it.id == command.entityId }
            val version = command.value.substringBeforeLast(':')
            val seconds = command.value.substringAfterLast(':', "300").toIntOrNull() ?: 300
            current != null && current.commandVersion == version && sessions.addTime(command.entityId, seconds)
        }
        "break_skip" -> {
            val sessions = get<SurfaceSessionRepository>()
            sessions.refresh()
            sessions.sessions.value.firstOrNull { it.id == command.entityId }?.let { current ->
                current.kind == "break" && current.commandVersion == command.value && sessions.skipBreak(command.entityId)
            } ?: false
        }
        "review_start" -> {
            val sessions = get<SurfaceSessionRepository>()
            val total = when {
                command.entityId == "hifz" -> get<HifzStore>().stats().due
                command.entityId.isNotBlank() -> get<FlashcardStore>().stats(command.entityId).dueCount.toInt()
                else -> 0
            }
            total > 0 && sessions.startProgress(
                kind = "review", titleKey = "surfaces.widget.reviews",
                route = if (command.entityId == "hifz") "hifz:review" else "review:${command.entityId}:DUE:FRONT_BACK",
                completed = 0, total = total,
            ) != null
        }
        "focus_start" -> get<SurfaceSessionRepository>().startFocus(false) != null
        "break_start" -> get<SurfaceSessionRepository>().startFocus(true) != null
        "prayer_start" -> {
            val at = command.value.substringBefore(':').toLongOrNull()
            val generation = command.value.substringAfter(':', "").toLongOrNull()
            val sessions = get<SurfaceSessionRepository>()
            val valid = snapshots.prayerTimes(owner, now).any { it.key == command.entityId && it.at == at && it.at > now && it.at - now < SurfaceSnapshotFactory.MAX_SESSION_MS }
            valid && generation == sessions.generation() && sessions.startPrayer(command.entityId, at!!) != null
        }
        else -> false
    }
}
