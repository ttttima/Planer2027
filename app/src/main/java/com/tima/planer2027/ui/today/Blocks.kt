package com.tima.planer2027.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.tima.planer2027.ui.pixel.Round
import com.tima.planer2027.ui.pixel.SectionHeader
import com.tima.planer2027.ui.pixel.Sprite
import java.time.LocalDate
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val MAX_TITLE = 200
/** Far more than anybody types, far less than what a database row can hold. */
private const val MAX_TEXT = 20_000
private val SENTENCES = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)

// ---- tasks ----
private val PRIORITIES = listOf("Normal", "High", "Top")
private fun prioritySprite(p: Int): Sprite? = if (p <= 0) null else if (p == 1) Sprite.STAR else Sprite.SKULL

/** [yesterday]: unfinished tasks to offer, only for today. */
@Composable
internal fun TasksBlock(day: DayData, today: LocalDate, draft: MutableState<String>, yesterday: List<Task> = emptyList()) {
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
        SectionHeader("Tasks", icon = Sprite.SCROLL) {
            if (day.tasks.isNotEmpty() && !future) Text("${day.tasks.count { it.done }} / ${day.tasks.size}", style = MaterialTheme.typography.labelLarge, color = Pixel.TextSoft)
        }
        if (day.tasks.isEmpty()) Hint(if (future) "Nothing planned yet." else if (day.date == today) "No tasks yet. What matters today?" else "No tasks on this day.")
        day.tasks.forEach { task ->
            val edit = @Composable { PixelIconButton(Sprite.EDIT, "Edit task ${task.title}", { editing = task.id }, tint = Pixel.TextSoft) }
            if (future) PlainRow(prioritySprite(task.priority) ?: Sprite.SCROLL, task.title, edit)
            else PixelCheckRow(
                task.title, task.done, { done -> context.write { updateTask(task.copy(done = done)) } },
                icon = prioritySprite(task.priority), strikeWhenChecked = true, trailing = edit,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelTextField(
                title, { title = it.take(MAX_TITLE) }, "New task", Modifier.weight(1f),
                keyboardOptions = SENTENCES.copy(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add() }),
            )
            PixelIconButton(Sprite.PLUS, "Add task", ::add, enabled = title.isNotBlank())
        }
        if (yesterday.isNotEmpty()) {
            Hint("Left unfinished: ${yesterday.joinToString { it.title }}", Modifier.padding(top = 16.dp, bottom = 8.dp), maxLines = 3)
            PixelButton(
                "Carry over ${yesterday.size} from yesterday",
                { context.write { yesterday.forEach { updateTask(it.copy(day = day.date)) } } }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY,
            )
        }
    }
    day.tasks.firstOrNull { it.id == editing }?.let { TaskDialog(it, today) { editing = null } }
}

@Composable
private fun PlainRow(icon: Sprite, text: String, trailing: (@Composable () -> Unit)? = null) =
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        PixelIcon(icon, null, size = 20.dp)
        Spacer(Modifier.width(12.dp))
        Text(text, Modifier.weight(1f))
        trailing?.invoke()
    }

@Composable
private fun TaskDialog(task: Task, today: LocalDate, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var title by rememberSaveable { mutableStateOf(task.title) }
    var priority by rememberSaveable { mutableIntStateOf(task.priority.coerceIn(0, 2)) }
    val edited = task.copy(title = title, priority = priority)
    fun save(t: Task) { context.write { updateTask(t) }; onDismiss() }
    FormDialog("Task", onDismiss) {
        PixelTextField(title, { title = it.replace('\n', ' ').take(MAX_TITLE) }, "What needs doing?", minLines = 2, keyboardOptions = SENTENCES)
        Hint("Priority")
        Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(8.dp)) {
            PRIORITIES.forEachIndexed { i, name ->
                Row(
                    Modifier.weight(1f).heightIn(min = 48.dp).choice(i == priority)
                        .selectable(i == priority, role = Role.RadioButton) { priority = i }.padding(horizontal = 4.dp),
                    Arrangement.Center, Alignment.CenterVertically,
                ) {
                    prioritySprite(i)?.let { PixelIcon(it, null, size = 16.dp); Spacer(Modifier.width(6.dp)) }
                    Text(name, style = MaterialTheme.typography.labelLarge, color = if (i == priority) Pixel.Text else Pixel.TextSoft, maxLines = 1)
                }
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

/** One of several options: outlined, or filled when chosen. */
private fun Modifier.choice(on: Boolean) =
    clip(Round.Small).background(if (on) Pixel.Primary else Pixel.Input).border(1.dp, if (on) Pixel.Light else Pixel.Border, Round.Small)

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
            else if (active.isEmpty()) "No habits yet. Add one with the plus."
            else "No habits due today.",
        )
        day.habits.forEach { (habit, done) ->
            // An archived habit stays on its old days, but can no longer be changed.
            val edit: (@Composable () -> Unit)? = if (active.none { it.id == habit.id }) null else {
                { PixelIconButton(Sprite.EDIT, "Edit habit ${habit.name}", { editing = habit.id }, tint = Pixel.TextSoft) }
            }
            if (day.date > today) PlainRow(Sprite.of(habit.icon), habit.name, edit)
            else PixelCheckRow(
                habit.name, done, { context.write { setHabitDone(habit.id, day.date, it) } },
                icon = Sprite.of(habit.icon), trailing = edit,
            )
        }
        if (isToday && resting.isNotEmpty()) {
            TextLink(if (showResting) "Hide the others" else "Not due today: ${resting.size}", { showResting = !showResting }, Modifier.fillMaxWidth())
            if (showResting) resting.forEach { h ->
                PlainRow(Sprite.of(h.icon), "${h.name} (${daysText(h.daysMask)})") { PixelIconButton(Sprite.EDIT, "Edit habit ${h.name}", { editing = h.id }, tint = Pixel.TextSoft) }
            }
        }
    }
    if (editing == NEW_HABIT) HabitDialog(null, day.date) { editing = null }
    else active.firstOrNull { it.id == editing }?.let { HabitDialog(it, day.date) { editing = null } }
}

/** What a habit icon shows; the names are older than the pictures. */
private val Sprite.picture: String get() = when (this) {
    Sprite.SWORD -> "dumbbell"
    Sprite.BOOK -> "notebook"
    Sprite.POTION -> "water drop"
    Sprite.BOOT -> "running shoe"
    Sprite.QUILL -> "pencil"
    Sprite.SHIELD -> "check badge"
    Sprite.CROWN -> "trophy"
    Sprite.KEY -> "download"
    Sprite.CANDLE -> "light bulb"
    Sprite.RAVEN -> "bird"
    Sprite.GEM -> "sparkle"
    Sprite.SKULL -> "flag"
    else -> name.lowercase()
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
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
            WEEKDAYS.forEachIndexed { i, d ->
                val on = days shr i and 1 == 1
                Box(
                    Modifier.weight(1f).height(48.dp).choice(on)
                        .toggleable(on, role = Role.Checkbox) { days = days xor (1 shl i) }.semantics { contentDescription = d },
                    Alignment.Center,
                ) { Text(d.take(1), style = MaterialTheme.typography.labelLarge, color = if (on) Pixel.Text else Pixel.TextSoft) }
            }
        }
        Hint("Icon")
        FlowRow(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            Sprite.HABIT_ICONS.forEach { s ->
                val on = s.name == icon
                Box(
                    Modifier.size(48.dp).choice(on)
                        .selectable(on, role = Role.RadioButton) { icon = s.name },
                    Alignment.Center,
                ) { PixelIcon(s, s.picture, size = 24.dp) }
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
/** No card: the page to write on is the field itself. */
@Composable
private fun Writing(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(4.dp), content = content)

@Composable
internal fun LearnedBlock(day: DayData, isToday: Boolean, minLines: Int = 3) = Writing {
    SectionHeader(if (isToday) "What did I learn today?" else "What did I learn?", icon = Sprite.QUILL)
    SavedTextField(day.date, day.learned, "Even one small thing counts.", minLines, Repository::setLearned)
}

@Composable
internal fun NoteBlock(day: DayData) = Writing {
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
