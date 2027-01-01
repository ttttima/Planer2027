package com.tima.planer2027.ui.settings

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tima.planer2027.data.Habit
import com.tima.planer2027.data.Settings
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelDialog
import com.tima.planer2027.ui.pixel.PixelIcon
import com.tima.planer2027.ui.pixel.PixelStepper
import com.tima.planer2027.ui.pixel.PixelTextField
import com.tima.planer2027.ui.pixel.Sprite

/** Icon, label with a line under it, and a stepper. */
@Composable
internal fun StepperRow(label: String, hint: String?, icon: Sprite?, value: String, onMove: (up: Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { PixelIcon(icon, null, size = 24.dp); Spacer(Modifier.width(8.dp)) }
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
        }
        PixelStepper(value, { onMove(false) }, { onMove(true) }, label = label.lowercase())
    }
}

@Composable
internal fun GoalSteppers(settings: Settings, update: ((Settings) -> Settings) -> Unit) {
    GoalStep.entries.forEach { g ->
        StepperRow(g.label, g.hint, g.icon, g.text(g.get(settings))) { up -> update { g.move(it, up) } }
    }
}

/** The outcome of something the user started; read out by screen readers. */
@Composable
internal fun StatusText(text: String, color: Color = Pixel.TextSoft) =
    Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, color = color)

@Composable
internal fun Divider() = Box(Modifier.fillMaxWidth().height(Pixel.Unit).background(Pixel.Elevated))

/** Dialog content that scrolls, so its buttons stay on small screens and above the keyboard. */
@Composable
internal fun DialogBody(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.5f).dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), content = content)

private const val MAX_NAME = 60

/** Creates a habit, or edits [habit]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HabitDialog(habit: Habit?, onDismiss: () -> Unit, onSave: (name: String, icon: String, days: Int) -> Unit, onArchive: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(habit?.name.orEmpty()) }
    var icon by rememberSaveable { mutableStateOf(habit?.icon ?: Sprite.HABIT_ICONS.first().name) }
    var days by rememberSaveable { mutableIntStateOf(habit?.daysMask ?: 127) }
    var archiving by rememberSaveable { mutableStateOf(false) }
    PixelDialog(if (archiving) "Archive habit" else if (habit == null) "New habit" else "Edit habit", onDismiss) {
        if (archiving) {
            Text("\"${habit?.name}\" disappears from today on. Past days and their scores keep it.")
            Spacer(Modifier.height(12.dp))
            PixelButton("Archive", onArchive, Modifier.fillMaxWidth(), ButtonKind.DANGER)
            Spacer(Modifier.height(8.dp))
            PixelButton("Keep it", { archiving = false }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
            return@PixelDialog
        }
        DialogBody {
            PixelTextField(name, { name = it.take(MAX_NAME) }, "Name, like \"Read 10 pages\"", singleLine = true)
            Text("Icon", style = MaterialTheme.typography.labelLarge)
            FlowRow {
                Sprite.HABIT_ICONS.forEach { s ->
                    val on = s.name == icon
                    Box(
                        Modifier.size(48.dp).background(if (on) Pixel.Elevated else Color.Transparent).border(Pixel.Unit, if (on) Pixel.Accent else Color.Transparent)
                            .selectable(on, role = Role.RadioButton) { icon = s.name },
                        Alignment.Center,
                    ) { PixelIcon(s, s.name.lowercase(), size = 32.dp) }
                }
            }
            Text("Days: ${daysText(days)}", style = MaterialTheme.typography.labelLarge, color = if (days == 0) Pixel.Accent else Pixel.Text)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DAY_NAMES.forEachIndexed { i, day ->
                    val on = days shr i and 1 == 1
                    Box(
                        Modifier.size(56.dp, 48.dp).background(if (on) Pixel.Primary else Pixel.Elevated).border(Pixel.Unit, Pixel.Border)
                            .toggleable(on, role = Role.Checkbox) { days = days xor (1 shl i) },
                        Alignment.Center,
                    ) { Text(day, style = MaterialTheme.typography.labelLarge, color = if (on) Pixel.Ink else Pixel.Text, maxLines = 1) }
                }
            }
            if (habit != null && days != habit.daysMask) Text("The new days also apply to past days.", style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
            if (habit != null) PixelButton("Archive", { archiving = true }, Modifier.fillMaxWidth(), ButtonKind.DANGER, Sprite.TRASH)
        }
        Spacer(Modifier.height(12.dp))
        PixelButton("Save", { onSave(name.trim(), icon, days) }, Modifier.fillMaxWidth(), enabled = name.isNotBlank() && days != 0)
        Spacer(Modifier.height(8.dp))
        PixelButton("Cancel", onDismiss, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
    }
}
