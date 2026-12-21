package com.example.tafakkurai.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tafakkurai.surfaces.session.FocusSessionViewModel
import com.example.tafakkurai.surfaces.session.ActiveSurfaceSession
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.*
import com.example.tafakkurai.i18n.LocalStrings
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.prayer.deviceDateKey
import com.example.tafakkurai.habits.HabitStore
import com.example.tafakkurai.sync.ActivityLog
import com.example.tafakkurai.tasks.data.TaskStore
import com.example.tafakkurai.tasks.domain.CreateTaskCommand
import com.example.tafakkurai.tasks.domain.ProductivityTask
import com.example.tafakkurai.tasks.domain.TaskPriority
import com.example.tafakkurai.ui.*
import com.example.tafakkurai.ui.components.TfAddButton
import com.example.tafakkurai.ui.components.TfPrimaryButton
import com.example.tafakkurai.ui.components.TfSecondaryButton
import com.example.tafakkurai.ui.components.TfTextField
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.koin.mp.KoinPlatform.getKoin
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.stateDescription
import com.example.tafakkurai.ui.components.TfActionRow
import com.example.tafakkurai.ui.components.TfCustomRow
import com.example.tafakkurai.ui.components.TfPlainButton
import com.example.tafakkurai.ui.components.TfSection
import com.example.tafakkurai.ui.components.TfEmptyState

@Composable
fun ProductivityScreen(onOpenHabits: () -> Unit = {}) {
    val c = LocalTf.current
    val activity = remember { getKoin().get<ActivityLog>() }
    var tab by remember { mutableStateOf("tasks") }
    Column(Modifier.fillMaxSize()) {
        LargeTitle(tr("productivity.title"))
        Box(Modifier.padding(horizontal = HPAD.dp, vertical = 4.dp)) {
            Segmented(
                listOf(
                    "tasks" to tr("productivity.tab.tasks"),
                    "habits" to tr("productivity.tab.habits"),
                    "focus" to tr("productivity.tab.focus"),
                ),
                tab, {
                    tab = it
                    activity.record("productivity", "productivity_tab_selected", buildJsonObject { put("tab", it) })
                },
            )
        }
        when (tab) {
            "tasks" -> TasksTab()
            "habits" -> HabitsTab(onOpenHabits)
            else -> FocusBody()
        }
    }
}

@Composable
fun FocusScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        BackBar(tr("productivity.tab.focus"), onBack)
        FocusBody()
    }
}

// ── Tasks ────────────────────────────────────────────────────────────────────
@Composable
private fun ColumnScope.TasksTab() {
    val strings = LocalStrings.current
    val store = remember { getKoin().get<TaskStore>() }
    val revision = store.revision
    var adding by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(TaskPriority.MEDIUM) }
    val tasks = remember(revision) { store.tasks.toList() }

    fun save() {
        val created = store.create(CreateTaskCommand(title = title, priority = priority))
        if (created != null) {
            title = ""
            priority = TaskPriority.MEDIUM
            adding = false
        }
    }

    ScrollBody {
        val todo = tasks.filter { !it.completed }
        val done = tasks.filter { it.completed }
        if (todo.isEmpty() && !adding) {
            // The empty list carries the way out of it. It used to be one grey sentence with no
            // control anywhere on the screen, so a reader with no tasks could not make one.
            TfEmptyState(
                title = strings["tasks.empty"],
                icon = "checkSquare",
                actionLabel = strings["tasks.add"],
                onAction = { adding = true },
            )
        } else {
            // One list, not one card per task. A to-do list is the clearest case there is for
            // the platform's grouped list: the rows share a left edge, the separators tie them
            // together, and the checkbox sits where the reader's thumb already is.
            TfSection(header = strings["tasks.todo"]) {
                items(todo) { task ->
                    key(task.id) { TaskRow(task) { store.toggle(task.id) } }
                }
                item { TfActionRow(title = strings["tasks.add"], onClick = { adding = true }, icon = "plus") }
            }
            if (adding) {
                Column(
                    Modifier.padding(horizontal = HPAD.dp),
                    verticalArrangement = Arrangement.spacedBy(TfSpace.sm),
                ) {
                    TfTextField(
                        value = title,
                        onValueChange = { title = it.take(200) },
                        placeholder = strings["tasks.title_placeholder"],
                        onImeAction = ::save,
                    )
                    Segmented(
                        TaskPriority.entries.map { it.id to strings["tasks.priority.${it.id}"] },
                        priority.id,
                        { value -> priority = TaskPriority.from(value) },
                    )
                    TfPrimaryButton(strings["tasks.save"], ::save, Modifier.fillMaxWidth())
                    TfPlainButton(
                        strings["common.cancel"],
                        onClick = {
                            adding = false
                            title = ""
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        if (done.isNotEmpty()) {
            TfSection(header = strings["tasks.done"]) {
                items(done) { task ->
                    key(task.id) { TaskRow(task) { store.toggle(task.id) } }
                }
            }
        }
    }
}

@Composable
private fun TaskRow(t: ProductivityTask, onToggle: () -> Unit) {
    val c = LocalTf.current
    val strings = LocalStrings.current
    val haptics = rememberHaptics()
    val priorityLabel = strings["tasks.priority.${t.priority.id}"]
    val stateLabel = tr(if (t.completed) "a11y.selected" else "a11y.not_selected")
    // The whole row toggles, so there is one target and one announcement. The priority is a
    // dot and a word together — a colour on its own would say nothing to a reader who cannot
    // tell red from amber.
    TfCustomRow(
        modifier = Modifier
            .toggleable(
                value = t.completed,
                role = Role.Checkbox,
                onValueChange = {
                    haptics.play(TfHaptic.Selection)
                    onToggle()
                },
            )
            .semantics(mergeDescendants = true) {
                stateDescription = stateLabel
                contentDescription = listOf(t.title, priorityLabel).joinToString(". ")
            },
        minHeight = TfLayout.rowHeightSubtitle,
    ) {
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .then(
                    if (t.completed) Modifier.background(c.success)
                    else Modifier.border(1.5.dp, c.border, CircleShape),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (t.completed) TfIcon("check", size = 14, color = c.onAccent)
        }
        Spacer(Modifier.width(TfSpace.md))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TfText(
                t.title,
                T.body,
                if (t.completed) c.labelTertiary else c.label,
                maxLines = 2,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TfSpace.xs),
            ) {
                Box(
                    Modifier.size(6.dp).clip(CircleShape).background(
                        when (t.priority) {
                            TaskPriority.HIGH -> c.destructive
                            TaskPriority.MEDIUM -> c.warning
                            TaskPriority.LOW -> c.labelQuaternary
                        },
                    ),
                )
                TfText(priorityLabel, T.footnote, c.labelSecondary)
                TfText("·", T.footnote, c.labelQuaternary)
                TfText(strings["tasks.category.${t.categoryId}"], T.footnote, c.labelSecondary)
                TfText("·", T.footnote, c.labelQuaternary)
                TfText(
                    strings.format(
                        "tasks.due",
                        if (t.dueDate == deviceDateKey()) strings["tasks.today"] else t.dueDate,
                    ),
                    T.footnote,
                    c.labelSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

// ── Habits ───────────────────────────────────────────────────────────────────
@Composable
private fun ColumnScope.HabitsTab(onOpenHabits: () -> Unit) {
    val c = LocalTf.current
    val strings = LocalStrings.current
    val store = remember { getKoin().get<HabitStore>() }
    val revision = store.revision
    val habits = remember(revision) { store.scheduledOn(store.today()) }
    val stats = remember(revision) { store.statsAll() }
    ScrollBody {
        if (habits.isEmpty()) {
            EmptyNote(strings["habits.summary.empty"])
        }
        Column(
            Modifier.padding(horizontal = HPAD.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            habits.forEach { habit ->
                val stat = stats[habit.id]
                val done = stat?.isDoneToday == true
                val color = c.named(habit.colorKey)
                key(habit.id) {
                    Card(Modifier.fillMaxWidth(), onClick = onOpenHabits) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            IconBadge(habit.icon, color, size = 42, iconSize = 20)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TfText(
                                        habit.name,
                                        color = c.fg,
                                        size = 15f,
                                        weight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TfIcon("flame", size = 13, color = c.warn)
                                    TfText(
                                        "${stat?.current ?: 0}",
                                        color = c.fg2,
                                        size = 12f,
                                        family = Fonts.mono,
                                    )
                                }
                                ProgressBar(
                                    stat?.rate ?: 0f,
                                    color,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Box(
                                Modifier.size(30.dp).clip(CircleShape)
                                    .border(1.5.dp, if (done) c.green else c.line, CircleShape)
                                    .background(if (done) c.green else Color.Transparent)
                                    .then(pressScale({ store.toggle(habit.id) }, 0.9f)),
                                contentAlignment = Alignment.Center,
                            ) { if (done) TfIcon("check", size = 15, color = Color.White) }
                        }
                    }
                }
            }
            TfSecondaryButton(strings["habits.summary.manage"], onOpenHabits, Modifier.fillMaxWidth())
        }
    }
}

// ── Focus (Pomodoro) ─────────────────────────────────────────────────────────
@Composable
private fun ColumnScope.FocusBody() {
    val c = LocalTf.current
    val strings = LocalStrings.current
    val vm: FocusSessionViewModel = viewModel { FocusSessionViewModel(getKoin().get(), getKoin().get()) }
    val state by vm.state.collectAsState()
    val taskStore = remember { getKoin().get<TaskStore>() }
    val taskRevision = taskStore.revision
    val remaining = state.remainingSeconds
    val running = state.running
    val isBreak = state.isBreak
    val completedToday = state.completedToday
    val upcomingTasks = remember(taskRevision) {
        taskStore.onDate().filterNot { it.completed }.take(3)
    }

    val mm = (remaining / 60).toString().padStart(2, '0')
    val ss = (remaining % 60).toString().padStart(2, '0')
    val sessionTotal = state.durationSeconds

    ScrollBody {
        Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
            Box(contentAlignment = Alignment.Center) {
                RingGauge(1f - remaining.toFloat() / sessionTotal, c.accent, c.card3, strokeWidth = 7f, size = 232) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Overline(strings[if (isBreak) "focus.break" else "focus.label"])
                        TfText("$mm:$ss", color = c.fg, size = 34f, weight = FontWeight.Bold, family = Fonts.mono, letterSpacing = 1f)
                        TfText(
                            strings[if (isBreak) "focus.break_hint" else "focus.work_hint"],
                            color = c.fg2,
                            size = 12f,
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            FocusBtn("repeat", c.fg2, 52, strings["focus.reset"], vm::reset)
            val actionKey = when {
                running -> "focus.pause"
                state.session?.status == ActiveSurfaceSession.PAUSED -> "focus.resume"
                else -> "focus.start"
            }
            val actionLabel = strings[actionKey]
            Box(
                Modifier.weight(1f).height(58.dp).clip(RoundedCornerShape(22.dp)).background(c.accent)
                    .then(pressScale(vm::toggle, 0.96f))
                    .semantics { role = Role.Button; contentDescription = actionLabel },
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TfIcon(if (running) "pause" else "play", size = 22, color = Color.White)
                    TfText(actionLabel, color = Color.White, size = 16f, weight = FontWeight.SemiBold)
                }
            }
            FocusBtn("coffee", c.warn, 52, strings["focus.break"], vm::startBreak)
        }
        state.errorKey?.let { errorKey ->
            TfText(strings[errorKey], color = c.danger, size = 13f,
                modifier = Modifier.padding(horizontal = HPAD.dp))
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(FOCUS_DAILY_TARGET) { i ->
                    Box(
                        Modifier.size(width = 24.dp, height = 6.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (i < completedToday) c.accent else c.card3),
                    )
                }
            }
        }
        TfText(
            strings.format("focus.sessions_today", completedToday, FOCUS_DAILY_TARGET),
            color = c.fg3,
            size = 12f,
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            align = androidx.compose.ui.text.style.TextAlign.Center,
        )
        SectionTitle(strings["focus.up_next"])
        if (upcomingTasks.isEmpty()) {
            EmptyNote(strings["focus.no_tasks"])
        } else Column(Modifier.padding(horizontal = HPAD.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            upcomingTasks.forEach { task ->
                Card(Modifier.fillMaxWidth(), pad = 13) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TfText(
                            task.dueTime.ifBlank { "—" },
                            color = c.fg3,
                            size = 12f,
                            family = Fonts.mono,
                            modifier = Modifier.width(44.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            TfText(task.title, color = c.fg, size = 13f, weight = FontWeight.Medium)
                            TfText(
                                strings["tasks.category.${task.categoryId}"],
                                color = c.fg3,
                                size = 11f,
                            )
                        }
                        Pill(strings["focus.task"], c.fg2, c.card3)
                    }
                }
            }
        }
    }
}

private const val FOCUS_DAILY_TARGET = 4

@Composable
private fun FocusBtn(icon: String, color: Color, size: Int, label: String, onClick: () -> Unit) {
    val c = LocalTf.current
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(c.card2)
            .then(pressScale(onClick, 0.9f))
            .semantics { role = Role.Button; contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { TfIcon(icon, size = 22, color = color) }
}

@Composable
fun EmptyNote(text: String) {
    val c = LocalTf.current
    Box(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp), contentAlignment = Alignment.Center) {
        TfText(text, color = c.fg3, size = 13f, lineHeight = 1.5f, align = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
