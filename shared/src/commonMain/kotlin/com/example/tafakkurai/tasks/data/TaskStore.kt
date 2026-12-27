package com.example.tafakkurai.tasks.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.flashcards.epochMillis
import com.example.tafakkurai.prayer.deviceDateKey
import com.example.tafakkurai.sync.ActivityLog
import com.example.tafakkurai.tasks.domain.CreateTaskCommand
import com.example.tafakkurai.tasks.domain.ProductivityTask
import com.example.tafakkurai.tasks.domain.TaskOrigin
import com.example.tafakkurai.tasks.domain.TaskPriority
import com.example.tafakkurai.tasks.domain.TaskSyncState
import com.example.tafakkurai.tasks.domain.normalized
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.random.Random

/**
 * SQLDelight-backed single source of truth for manual and AI-created tasks.
 *
 * Every command writes the row and appends exactly one ActivityEvent in one transaction; the
 * generic sync triggers queue the row for the backend in that same transaction. The store never
 * talks to the network. Rows pulled from the backend (another device, a re-login, a reinstall)
 * arrive through [remoteChanges] and are re-read, so the UI always reflects SQL.
 *
 * Conflict rules, shared with the backend's `status_clock` policy:
 *  - content (title, notes, category, priority, due) is last-write-wins on [ProductivityTask.updatedAt];
 *  - completion and soft deletion are last-write-wins on [ProductivityTask.statusChangedAt];
 *  - each clock only moves forward on this device, even if the wall clock goes backwards.
 */
class TaskStore(
    private val db: TafakkurDb,
    private val activity: ActivityLog? = null,
    private val today: () -> String = ::deviceDateKey,
    private val now: () -> Long = ::epochMillis,
    private val newId: () -> String = ::randomTaskId,
    remoteChanges: Flow<Set<String>> = emptyFlow(),
    scope: CoroutineScope? = null,
    private val backendEnabled: Boolean = true,
) {
    private val q get() = db.taskQueries
    private val _tasks = mutableStateListOf<ProductivityTask>()
    val tasks: List<ProductivityTask> get() = _tasks

    var revision by mutableStateOf(0)
        private set

    init {
        runCatching { db.syncEventQueries.upsertPolicy(TABLE, FEATURE, 1L) }
        refresh()
        // Subscribe before construction returns: an account binding or the first pull after
        // sign-in can otherwise land between this store's creation and its collector starting.
        scope?.launch(start = CoroutineStart.UNDISPATCHED) {
            remoteChanges.collect { tables -> if (TABLE in tables) refresh() }
        }
    }

    fun refresh() {
        val owner = owner()
        // Runs with capture on (after attach), so the claimed owner is uploaded too.
        if (owner.isNotBlank()) runCatching { q.adoptUnowned(owner) }
        val rows = runCatching { q.selectAll(owner).executeAsList().map(::toDomain) }
            .getOrDefault(emptyList())
        _tasks.clear()
        _tasks.addAll(rows)
        revision++
    }

    fun onDate(date: String = today()): List<ProductivityTask> =
        _tasks.filter { it.dueDate == date }

    fun byId(id: String): ProductivityTask? = _tasks.firstOrNull { it.id == id }

    fun create(command: CreateTaskCommand, completed: Boolean = false): ProductivityTask? {
        val input = command.normalized(today()) ?: return null
        val stamp = now()
        val task = ProductivityTask(
            id = newId(),
            title = input.title,
            notes = input.notes,
            categoryId = input.categoryId,
            priority = input.priority,
            dueDate = input.dueDate,
            dueTime = input.dueTime,
            completedAt = stamp.takeIf { completed },
            origin = input.origin,
            createdAt = stamp,
            updatedAt = stamp,
            statusChangedAt = stamp,
            userId = owner(),
        )
        val persisted = runCatching {
            db.transaction {
                persist(task)
                recordOrThrow(
                    type = if (completed) "task_completed" else "task_created",
                    task = task,
                    completed = completed.takeIf { it },
                    occurredAt = stamp,
                )
            }
        }.isSuccess
        if (!persisted) return null
        _tasks.add(task)
        sortInPlace()
        revision++
        return task
    }

    /**
     * Edits a task's content. Completion and deletion are separate commands with their own
     * clock, so an edit never changes, or races with, the task's status. Returns the stored
     * task, the unchanged task when nothing differs, or null for invalid input/unknown id.
     */
    fun update(
        id: String,
        command: CreateTaskCommand,
        actionOrigin: TaskOrigin = TaskOrigin.USER,
    ): ProductivityTask? {
        val index = _tasks.indexOfFirst { it.id == id }
        if (index < 0) return null
        val current = _tasks[index]
        val input = command.normalized(today()) ?: return null
        val edited = current.copy(
            title = input.title,
            notes = input.notes,
            categoryId = input.categoryId,
            priority = input.priority,
            dueDate = input.dueDate,
            dueTime = input.dueTime,
        )
        if (edited == current) return current
        val stamp = maxOf(now(), current.updatedAt + 1L)
        val updated = edited.copy(updatedAt = stamp)
        val persisted = runCatching {
            db.transaction {
                q.updateContent(
                    title = updated.title,
                    notes = updated.notes,
                    categoryId = updated.categoryId,
                    priority = updated.priority.id,
                    dueDate = updated.dueDate,
                    dueTime = updated.dueTime,
                    updatedAt = stamp,
                    id = id,
                )
                recordOrThrow("task_updated", updated, updated.completed, stamp, actionOrigin)
            }
        }.isSuccess
        if (!persisted) return null
        _tasks[index] = updated
        sortInPlace()
        revision++
        return updated
    }

    fun setCompleted(
        id: String,
        completed: Boolean,
        actionOrigin: TaskOrigin = TaskOrigin.USER,
    ): Boolean {
        val index = _tasks.indexOfFirst { it.id == id }
        if (index < 0 || _tasks[index].completed == completed) return false
        // A clock tie or adjustment must not let an earlier event win over this action.
        val stamp = maxOf(now(), _tasks[index].statusChangedAt + 1L)
        val updated = _tasks[index].copy(
            completedAt = stamp.takeIf { completed },
            statusChangedAt = stamp,
        )
        val persisted = runCatching {
            db.transaction {
                q.setCompleted(updated.completedAt, stamp, id)
                recordOrThrow("task_completion_changed", updated, completed, stamp, actionOrigin)
            }
        }.isSuccess
        if (!persisted) return false
        _tasks[index] = updated
        sortInPlace()
        revision++
        return true
    }

    fun toggle(id: String, actionOrigin: TaskOrigin = TaskOrigin.USER): Boolean =
        byId(id)?.let { setCompleted(id, !it.completed, actionOrigin) } ?: false

    fun delete(id: String, actionOrigin: TaskOrigin = TaskOrigin.USER): Boolean {
        val task = byId(id) ?: return false
        val stamp = maxOf(now(), task.statusChangedAt + 1L)
        val persisted = runCatching {
            db.transaction {
                q.softDelete(stamp, id)
                recordOrThrow("task_deleted", task.copy(statusChangedAt = stamp), null, stamp, actionOrigin)
            }
        }.isSuccess
        if (!persisted) return false
        _tasks.removeAll { it.id == id }
        revision++
        return true
    }

    /** Whether the backend has acknowledged this task's latest change. */
    fun syncState(id: String): TaskSyncState {
        val owner = owner()
        if (!backendEnabled || owner.isBlank()) return TaskSyncState.LOCAL_ONLY
        // Never report SYNCED without evidence: an unreadable outbox counts as undelivered.
        val delivery = runCatching { db.syncEventQueries.deliveryState(owner, TABLE, id).executeAsOne() }
            .getOrNull() ?: return TaskSyncState.PENDING
        return when {
            delivery.queued == 0L -> TaskSyncState.SYNCED
            delivery.retries > 0L -> TaskSyncState.RETRYING
            else -> TaskSyncState.PENDING
        }
    }

    /** The account bound to this device's sync session; blank while signed out. */
    private fun owner(): String =
        runCatching { db.syncEventQueries.currentUser().executeAsOneOrNull() }.getOrNull().orEmpty()

    private fun persist(task: ProductivityTask) {
        q.upsert(
            id = task.id,
            title = task.title,
            notes = task.notes,
            categoryId = task.categoryId,
            priority = task.priority.id,
            dueDate = task.dueDate,
            dueTime = task.dueTime,
            completedAt = task.completedAt,
            origin = task.origin.id,
            createdAt = task.createdAt,
            updatedAt = task.updatedAt,
            deleted = 0L,
            userId = task.userId,
            statusChangedAt = task.statusChangedAt,
        )
    }

    private fun recordOrThrow(
        type: String,
        task: ProductivityTask,
        completed: Boolean?,
        occurredAt: Long,
        actionOrigin: TaskOrigin = task.origin,
    ) {
        val log = activity ?: return
        val recorded = log.record(
            feature = FEATURE,
            type = type,
            entityId = task.id,
            occurredAtOverride = occurredAt,
            source = actionOrigin.id,
            properties = buildJsonObject {
                put("task_id", task.id)
                put("title", task.title)
                put("category", task.categoryId)
                put("priority", task.priority.id)
                put("due_date", task.dueDate)
                put("due_time", task.dueTime)
                completed?.let { put("completed", it) }
            },
        )
        check(recorded) { "Could not append task ActivityEvent" }
    }

    private fun sortInPlace() {
        val sorted = _tasks.sortedWith(
            compareBy<ProductivityTask> { it.completed }
                .thenBy { it.dueDate.isBlank() }
                .thenBy { it.dueDate }
                .thenBy { it.dueTime.isBlank() }
                .thenBy { it.dueTime }
                .thenByDescending { it.createdAt },
        )
        _tasks.clear()
        _tasks.addAll(sorted)
    }

    private fun toDomain(row: com.example.tafakkurai.db.Task) = ProductivityTask(
        id = row.id,
        title = row.title,
        notes = row.notes,
        categoryId = row.categoryId,
        priority = TaskPriority.from(row.priority),
        dueDate = row.dueDate,
        dueTime = row.dueTime,
        completedAt = row.completedAt,
        origin = TaskOrigin.from(row.origin),
        createdAt = row.createdAt,
        updatedAt = row.updatedAt,
        // A row pulled from a pre-clock client has no lifecycle clock; its status changed no
        // later than its last write.
        statusChangedAt = row.statusChangedAt.takeIf { it > 0L } ?: row.updatedAt,
        userId = row.userId,
    )

    private companion object {
        const val TABLE = "task"
        const val FEATURE = "tasks"
    }
}

private fun randomTaskId(): String {
    val alphabet = "abcdefghijklmnopqrstuvwxyz0123456789"
    return "task-" + buildString { repeat(20) { append(alphabet[Random.nextInt(alphabet.length)]) } }
}
