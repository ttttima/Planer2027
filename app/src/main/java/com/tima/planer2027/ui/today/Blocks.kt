package com.tima.planer2027.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tima.planer2027.data.DayData
import com.tima.planer2027.data.Habit
import com.tima.planer2027.data.Repository
import com.tima.planer2027.data.Task
import com.tima.planer2027.planer
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelCheckRow
import com.tima.planer2027.ui.pixel.PixelIcon
import com.tima.planer2027.ui.pixel.PixelIconButton
import com.tima.planer2027.ui.pixel.PixelPanel
import com.tima.planer2027.ui.pixel.PixelTextField
import com.tima.planer2027.ui.pixel.SectionHeader
import com.tima.planer2027.ui.pixel.Sprite
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

private const val MAX_TITLE = 200
/** Far more than anybody types, far less than what a database row can hold. */
private const val MAX_TEXT = 20_000
private val SENTENCES = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)

// ---- quests ----
private val PRIORITIES = listOf("Normal", "High", "Boss")
private fun prioritySprite(p: Int): Sprite? = if (p <= 0) null else if (p == 1) Sprite.STAR else Sprite.SKULL

/** [yesterday]: unfinished quests to offer, only for today. */
@Composable
internal fun QuestsBlock(day: DayData, today: LocalDate, draft: MutableState<String>, yesterday: List<Task> = emptyList()) {
    val context = LocalContext.current
    val future = day.date > today
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var title by draft
    fun add() {
        val t = title.trim()
        if (t.isEmpty()) return
        title = ""
        context.write { addTask(day.date, t) }
    }
    PixelPanel(Modifier.fillMaxWidth()) {
        SectionHeader("Quests", icon = Sprite.SCROLL) {
            if (day.tasks.isNotEmpty() && !future) Text("${day.tasks.count { it.done }} / ${day.tasks.size}", color = Pixel.Accent)
        }
        if (day.tasks.isEmpty()) Hint(if (future) "Nothing planned yet." else if (day.date == today) "No quests yet. What must be done today?" else "No quests on this day.")
        day.tasks.forEach { task ->
            val edit = @Composable { PixelIconButton(Sprite.EDIT, "Edit quest ${task.title}", { editing = task.id }) }
            if (future) PlainRow(prioritySprite(task.priority) ?: Sprite.SCROLL, task.title, edit)
            else PixelCheckRow(
                task.title, task.done, { done -> context.write { updateTask(task.copy(done = done)) } },
                icon = prioritySprite(task.priority), strikeWhenChecked = true, trailing = edit,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelTextField(
                title, { title = it.take(MAX_TITLE) }, "New quest", Modifier.weight(1f),
                keyboardOptions = SENTENCES.copy(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add() }),
            )
            PixelIconButton(Sprite.PLUS, "Add quest", ::add, enabled = title.isNotBlank())
        }
        if (yesterday.isNotEmpty()) {
            Hint("Left unfinished: ${yesterday.joinToString { it.title }}", Modifier.padding(vertical = 8.dp), maxLines = 3)
            PixelButton(
                "Carry over ${yesterday.size} from yesterday",
                { context.write { yesterday.forEach { updateTask(it.copy(day = day.date)) } } }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY,
            )
        }
    }
    day.tasks.firstOrNull { it.id == editing }?.let { QuestDialog(it, today) { editing = null } }
}

@Composable
private fun PlainRow(icon: Sprite, text: String, trailing: (@Composable () -> Unit)? = null) =
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        PixelIcon(icon, null, size = 24.dp)
        Spacer(Modifier.width(12.dp))
        Text(text, Modifier.weight(1f))
        trailing?.invoke()
    }

@Composable
private fun QuestDialog(task: Task, today: LocalDate, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var title by rememberSaveable { mutableStateOf(task.title) }
    var priority by rememberSaveable { mutableIntStateOf(task.priority.coerceIn(0, 2)) }
    val edited = task.copy(title = title, priority = priority)
    fun save(t: Task) { context.write { updateTask(t) }; onDismiss() }
    FormDialog("Quest", onDismiss) {
        PixelTextField(title, { title = it.replace('\n', ' ').take(MAX_TITLE) }, "Quest", minLines = 2, keyboardOptions = SENTENCES)
        Hint("Priority")
        PRIORITIES.forEachIndexed { i, name ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).background(Pixel.Elevated).border(Pixel.Unit, if (i == priority) Pixel.Accent else Pixel.Border)
                    .selectable(i == priority, role = Role.RadioButton) { priority = i },
                Arrangement.Center, Alignment.CenterVertically,
            ) {
                prioritySprite(i)?.let { PixelIcon(it, null, size = 24.dp); Spacer(Modifier.width(8.dp)) }
                Text(name, color = if (i == priority) Pixel.Accent else Pixel.Text)
            }
        }
        val valid = title.isNotBlank()
        DialogButton("Save", ButtonKind.PRIMARY, valid) { save(edited) }
        if (!task.done) {
            if (task.day != today) DialogButton("Move to today", enabled = valid) { save(edited.copy(day = today)) }
            nextPlanDay(task.day, today)?.takeIf { it != today }?.let { next ->
                DialogButton(if (task.day == today) "Move to tomorrow" else "Move to the next day", enabled = valid) { save(edited.copy(day = next)) }
            }
        }
        DialogButton("Delete", ButtonKind.DANGER) { context.write { deleteTask(task.id) }; onDismiss() }
        DialogButton("Cancel", onClick = onDismiss)
    }
}

// ---- habits ----
private const val NEW_HABIT = -1L

@Composable
internal fun HabitsBlock(day: DayData, today: LocalDate) {
    val context = LocalContext.current
    val isToday = day.date == today
    val active by remember { context.planer.repo.habits() }.collectAsStateWithLifecycle(emptyList())
    val resting = active.filter { h -> day.habits.none { it.habit.id == h.id } }
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var showResting by rememberSaveable { mutableStateOf(false) }
    PixelPanel(Modifier.fillMaxWidth()) {
        SectionHeader("Habits", icon = Sprite.FLAME) {
            // A habit starts on the day it is made, so it is only made on today's page.
            if (isToday) PixelIconButton(Sprite.PLUS, "New habit", { editing = NEW_HABIT })
        }
        if (day.habits.isEmpty()) Hint(
            if (!isToday) "No habits due on this day."
            else if (active.isEmpty()) "No habits yet. Forge one with the plus."
            else "No habits due today.",
        )
        day.habits.forEach { (habit, done) ->
            // An archived habit stays on its old days, but can no longer be changed.
            val edit: (@Composable () -> Unit)? = if (active.none { it.id == habit.id }) null else {
                { PixelIconButton(Sprite.EDIT, "Edit habit ${habit.name}", { editing = habit.id }) }
            }
            if (day.date > today) PlainRow(Sprite.of(habit.icon), habit.name, edit)
            else PixelCheckRow(
                habit.name, done, { context.write { setHabitDone(habit.id, day.date, it) } },
                icon = Sprite.of(habit.icon), trailing = edit,
            )
        }
        if (isToday && resting.isNotEmpty()) {
            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { showResting = !showResting }, Alignment.CenterStart) {
                Text(if (showResting) "Hide the others" else "Not due today: ${resting.size}", style = MaterialTheme.typography.labelLarge, color = Pixel.Primary)
            }
            if (showResting) resting.forEach { h ->
                PlainRow(Sprite.of(h.icon), "${h.name} (${daysText(h.daysMask)})") { PixelIconButton(Sprite.EDIT, "Edit habit ${h.name}", { editing = h.id }) }
            }
        }
    }
    if (editing == NEW_HABIT) HabitDialog(null, day.date) { editing = null }
    else active.firstOrNull { it.id == editing }?.let { HabitDialog(it, day.date) { editing = null } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HabitDialog(habit: Habit?, date: LocalDate, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf(habit?.name.orEmpty()) }
    var icon by rememberSaveable { mutableStateOf(habit?.icon ?: Sprite.HABIT_ICONS.first().name) }
    var days by rememberSaveable { mutableIntStateOf(habit?.daysMask ?: 127) }
    FormDialog(if (habit == null) "New habit" else "Habit", onDismiss) {
        PixelTextField(name, { name = it.take(MAX_TITLE) }, "Name", keyboardOptions = SENTENCES.copy(imeAction = ImeAction.Done))
        Hint("Days: ${daysText(days)}")
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(2.dp)) {
            WEEKDAYS.forEachIndexed { i, d ->
                val on = days shr i and 1 == 1
                Box(
                    Modifier.weight(1f).height(48.dp).background(if (on) Pixel.Primary else Pixel.Elevated).border(Pixel.Unit, Pixel.Border)
                        .toggleable(on, role = Role.Checkbox) { days = days xor (1 shl i) }.semantics { contentDescription = d },
                    Alignment.Center,
                ) { Text(d.take(1), color = if (on) Pixel.Ink else Pixel.Text) }
            }
        }
        Hint("Icon")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Sprite.HABIT_ICONS.forEach { s ->
                val on = s.name == icon
                Box(
                    Modifier.size(48.dp).background(Pixel.Elevated).border(Pixel.Unit, if (on) Pixel.Accent else Pixel.Border)
                        .selectable(on, role = Role.RadioButton) { icon = s.name },
                    Alignment.Center,
                ) { PixelIcon(s, s.name.lowercase(), size = 32.dp) }
            }
        }
        if (habit != null && days != habit.daysMask) Hint("The new days also apply to past days.")
        DialogButton("Save", ButtonKind.PRIMARY, name.isNotBlank() && days != 0) {
            context.write { if (habit == null) addHabit(name, icon, days, date) else updateHabit(habit.copy(name = name, icon = icon, daysMask = days)) }
            onDismiss()
        }
        if (habit != null) {
            DialogButton("Archive", ButtonKind.DANGER) { context.write { archiveHabit(habit.id) }; onDismiss() }
            Hint("Archiving hides it from today on. Past days keep it.")
        }
        DialogButton("Cancel", onClick = onDismiss)
    }
}

// ---- texts ----
@Composable
internal fun LearnedBlock(day: DayData, isToday: Boolean, minLines: Int = 3) = PixelPanel(Modifier.fillMaxWidth()) {
    SectionHeader(if (isToday) "What did I learn today?" else "What did I learn?", icon = Sprite.QUILL)
    SavedTextField(day.date, day.learned, "Even one small thing counts.", minLines, Repository::setLearned)
}

@Composable
internal fun NoteBlock(day: DayData) = PixelPanel(Modifier.fillMaxWidth()) {
    SectionHeader("Note", icon = Sprite.BOOK)
    SavedTextField(day.date, day.note, "Anything else about this day.", 3, Repository::setNote)
}

/** Saves must reach the database in the order they were typed, also across screens. */
private val textLock = Mutex()

/** Saves a moment after typing stops, and at once when the screen or the app is left. */
@Composable
private fun SavedTextField(date: LocalDate, stored: String, placeholder: String, minLines: Int, save: suspend Repository.(LocalDate, String) -> Unit) {
    val app = LocalContext.current.planer
    var draft by remember(date) { mutableStateOf(Draft(stored)) }
    fun flush() {
        if (!draft.dirty) return
        val text = draft.text
        draft = draft.saving()
        // Undispatched: takes its place in the queue right now.
        app.scope.launch(start = CoroutineStart.UNDISPATCHED) { textLock.withLock { app.repo.save(date, text) } }
    }
    LaunchedEffect(date, stored) { draft = draft.stored(stored) }
    LaunchedEffect(date, draft.text, draft.dirty) { if (draft.dirty) { delay(500); flush() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { flush() }
    DisposableEffect(date) { onDispose { flush() } }
    PixelTextField(draft.text, { draft = draft.typed(it.take(MAX_TEXT)) }, placeholder, minLines = minLines, singleLine = false, keyboardOptions = SENTENCES)
}
