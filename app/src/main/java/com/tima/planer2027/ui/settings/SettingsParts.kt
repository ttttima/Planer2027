package com.tima.planer2027.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tima.planer2027.data.Habit
import com.tima.planer2027.data.Settings
import com.tima.planer2027.tr
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelDialog
import com.tima.planer2027.ui.pixel.PixelIcon
import com.tima.planer2027.ui.pixel.PixelPanel
import com.tima.planer2027.ui.pixel.PixelStepper
import com.tima.planer2027.ui.pixel.PixelTextField
import com.tima.planer2027.ui.pixel.Round
import com.tima.planer2027.ui.pixel.SectionHeader
import com.tima.planer2027.ui.pixel.Sprite

/** A group of the settings list: its name, and a card with its rows. */
@Composable
internal fun SettingsGroup(title: String, icon: Sprite, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
    SectionHeader(title, Modifier.padding(horizontal = 4.dp), icon)
    PixelPanel(Modifier.fillMaxWidth(), content = content)
}

/** What a group is about, above its rows. */
@Composable
internal fun GroupNote(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = Pixel.TextSoft)

/** Icon, label with a line under it, and a stepper. Steppers are equally wide, so they line up from row to row. */
@Composable
internal fun StepperRow(label: String, hint: String?, icon: Sprite?, value: String, onMove: (up: Boolean) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val density = LocalDensity.current
    // Two 48dp buttons and a value like "7h 45m". Measured in the value's own size: Android enlarges small text more than large.
    val stepper = 106.dp + with(density) { MaterialTheme.typography.titleSmall.fontSize.toDp() } * 3.8f
    val iconSpace = if (icon != null) 30.dp else 0.dp
    // "Outdoors" is the longest word: where it would break, the stepper goes below.
    val beside = maxWidth - stepper - iconSpace >= with(density) { MaterialTheme.typography.bodyLarge.fontSize.toDp() } * 4.45f
    val text: @Composable (Modifier) -> Unit = { m ->
        Row(m, verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { PixelIcon(icon, null, size = 20.dp); Spacer(Modifier.width(10.dp)) }
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodyLarge)
                if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
            }
        }
    }
    val control: @Composable (Modifier) -> Unit = { m -> PixelStepper(value, { onMove(false) }, { onMove(true) }, m, label.lowercase()) }
    if (beside) Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        text(Modifier.weight(1f))
        control(Modifier.width(stepper))
    } else Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        text(Modifier.fillMaxWidth())
        control(Modifier.fillMaxWidth())
    }
}

@Composable
internal fun GoalSteppers(settings: Settings, update: ((Settings) -> Settings) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    GoalStep.entries.forEach { g ->
        StepperRow(g.label, g.hint, g.icon, g.text(g.get(settings))) { up -> update { g.move(it, up) } }
    }
}

/** The outcome of something the user started; read out by screen readers. */
@Composable
internal fun StatusText(text: String, color: Color = Pixel.TextSoft) =
    Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, color = color)

@Composable
internal fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(Pixel.Border))

/** A quiet word about how something stands. [good] adds a tick and a fill. */
@Composable
internal fun StatusChip(text: String, good: Boolean = false) = Row(
    Modifier.heightIn(min = 24.dp).background(if (good) Pixel.Elevated else Color.Transparent, Round.Small).border(1.dp, Pixel.Border, Round.Small).padding(horizontal = 8.dp, vertical = 3.dp),
    Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
) {
    if (good) PixelIcon(Sprite.CHECK, null, size = 12.dp, tint = Pixel.Pink)
    Text(text, style = MaterialTheme.typography.labelMedium, color = if (good) Pixel.Text else Pixel.TextSoft)
}

/** Dialog content that scrolls, so its buttons stay on small screens and above the keyboard. */
@Composable
internal fun DialogBody(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.5f).dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp), content = content)

private const val MAX_NAME = 60

/** Creates a habit, or edits [habit]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HabitDialog(habit: Habit?, onDismiss: () -> Unit, onSave: (name: String, icon: String, days: Int) -> Unit, onArchive: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(habit?.name.orEmpty()) }
    var icon by rememberSaveable { mutableStateOf(habit?.icon ?: Sprite.HABIT_ICONS.first().name) }
    var days by rememberSaveable { mutableIntStateOf(habit?.daysMask ?: 127) }
    var archiving by rememberSaveable { mutableStateOf(false) }
    PixelDialog(if (archiving) tr("Archive habit", "Archiwizuj nawyk") else if (habit == null) tr("New habit", "Nowy nawyk") else tr("Edit habit", "Edytuj nawyk"), onDismiss) {
        if (archiving) {
            Text(tr(
                "\"${habit?.name}\" disappears from today on. Past days and their scores keep it.",
                "„${habit?.name}” zniknie od dziś. Minione dni i ich wyniki go zachowają.",
            ), color = Pixel.TextSoft)
            Spacer(Modifier.height(16.dp))
            PixelButton(tr("Archive", "Archiwizuj"), onArchive, Modifier.fillMaxWidth(), ButtonKind.DANGER)
            Spacer(Modifier.height(8.dp))
            PixelButton(tr("Keep it", "Zostaw"), { archiving = false }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
            return@PixelDialog
        }
        DialogBody {
            PixelTextField(name, { name = it.take(MAX_NAME) }, tr("Name, like \"Read 10 pages\"", "Nazwa, np. „10 stron książki”"), singleLine = true)
            Text(tr("Icon", "Ikona"), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Sprite.HABIT_ICONS.forEach { s ->
                    val on = s.name == icon
                    Box(
                        Modifier.size(48.dp).clip(Round.Control).background(if (on) Pixel.Elevated else Color.Transparent).border(1.5.dp, if (on) Pixel.Light else Color.Transparent, Round.Control)
                            .selectable(on, role = Role.RadioButton) { icon = s.name },
                        Alignment.Center,
                    ) { PixelIcon(s, iconName(s), size = 24.dp) }
                }
            }
            Text(tr("Days: ${daysText(days)}", "Dni: ${daysText(days)}"), style = MaterialTheme.typography.labelLarge, color = if (days == 0) Pixel.Pink else Pixel.Text)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DAY_NAMES.forEachIndexed { i, day ->
                    val on = days shr i and 1 == 1
                    Box(
                        Modifier.widthIn(min = 56.dp).height(48.dp).clip(Round.Control).background(if (on) Pixel.Primary else Pixel.Input)
                            .border(1.dp, if (on) Pixel.Royal else Pixel.Border, Round.Control)
                            .toggleable(on, role = Role.Checkbox) { days = days xor (1 shl i) }.padding(horizontal = 8.dp),
                        Alignment.Center,
                    ) { Text(day, style = MaterialTheme.typography.labelLarge, color = if (on) Pixel.Text else Pixel.TextSoft, maxLines = 1) }
                }
            }
            if (habit != null && days != habit.daysMask) Text(tr("The new days also apply to past days.", "Nowe dni dotyczą też minionych dni."), style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
            if (habit != null) PixelButton(tr("Archive", "Archiwizuj"), { archiving = true }, Modifier.fillMaxWidth(), ButtonKind.DANGER, Sprite.TRASH)
        }
        Spacer(Modifier.height(16.dp))
        PixelButton(tr("Save", "Zapisz"), { onSave(name.trim(), icon, days) }, Modifier.fillMaxWidth(), enabled = name.isNotBlank() && days != 0)
        Spacer(Modifier.height(8.dp))
        PixelButton(tr("Cancel", "Anuluj"), onDismiss, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
    }
}
