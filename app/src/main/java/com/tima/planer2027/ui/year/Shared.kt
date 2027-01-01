package com.tima.planer2027.ui.year

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.tima.planer2027.PlanerApp
import com.tima.planer2027.data.Goal
import com.tima.planer2027.data.Repository
import com.tima.planer2027.planer
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelBar
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelCheckRow
import com.tima.planer2027.ui.pixel.PixelDialog
import com.tima.planer2027.ui.pixel.PixelIcon
import com.tima.planer2027.ui.pixel.PixelIconButton
import com.tima.planer2027.ui.pixel.PixelPanel
import com.tima.planer2027.ui.pixel.PixelStepper
import com.tima.planer2027.ui.pixel.PixelTextField
import com.tima.planer2027.ui.pixel.SectionHeader
import com.tima.planer2027.ui.pixel.Sprite
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/** Follows midnight and time zone changes while the screen is visible. */
@Composable
internal fun rememberToday(): State<LocalDate> {
    val today = remember { mutableStateOf(LocalDate.now()) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { today.value = LocalDate.now(); delay(15_000) }
        }
    }
    return today
}

internal val writes = Mutex()

/** Outlives the screen and keeps the order of the calls: the mutex is fair and is queued for right away. */
internal fun PlanerApp.writeInOrder(block: suspend Repository.() -> Unit) {
    scope.launch(start = CoroutineStart.UNDISPATCHED) { writes.withLock { repo.block() } }
}

/** Changes the stored goal, not the one on screen, so quick taps all count. */
private fun PlanerApp.changeGoal(goal: Goal, change: (Goal) -> Goal) = writeInOrder {
    goals(goal.month).first().firstOrNull { it.id == goal.id }?.let { updateGoal(change(it)) }
}

/** Dark text on the light score colours, light text on the dark ones. */
internal fun onScore(score: Int?): Color = if (score != null && score >= 50) Pixel.Ink else Pixel.Text

/** One line of a Notion-like property table. */
@Composable
internal fun PropertyRow(
    icon: Sprite, label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = Pixel.Text,
    hint: String? = null, hintColor: Color = Pixel.TextSoft, valueHint: String? = null, onClick: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 48.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(icon, null, size = 24.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = hintColor)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(value, style = MaterialTheme.typography.titleSmall, color = valueColor, textAlign = TextAlign.End)
            if (valueHint != null) Text(valueHint, style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft, textAlign = TextAlign.End)
        }
    }
}

/** Goals of a month, or of the year when [month] is 0. */
@Composable
internal fun GoalsPanel(title: String, month: Int, goals: List<Goal>, emptyText: String, modifier: Modifier = Modifier) {
    val app = LocalContext.current.planer
    var draft by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    fun add() {
        val t = draft.trim()
        if (t.isNotEmpty()) { app.writeInOrder { addGoal(month, t) }; draft = "" }
    }
    PixelPanel(modifier.fillMaxWidth()) {
        SectionHeader(title, icon = Sprite.CROWN) {
            if (goals.isNotEmpty()) Text("${goals.count { it.done }} of ${goals.size} done", style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
        }
        if (goals.isEmpty()) Text(emptyText, Modifier.padding(vertical = 8.dp), color = Pixel.TextSoft)
        goals.forEach { g ->
            PixelCheckRow(
                g.title, g.done, { done -> app.changeGoal(g) { it.copy(progress = if (done) 100 else 90) } },
                trailing = { PixelIconButton(Sprite.EDIT, "Edit goal ${g.title}", { editing = g.id }) },
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PixelBar(g.progress / 100f, Modifier.weight(1f), if (g.done) Pixel.Accent else Pixel.Primary)
                PixelStepper(
                    "${g.progress}%",
                    { app.changeGoal(g) { it.copy(progress = (it.progress - 10).coerceAtLeast(0)) } },
                    { app.changeGoal(g) { it.copy(progress = (it.progress + 10).coerceAtMost(100)) } },
                    label = "progress on ${g.title}",
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelTextField(
                draft, { draft = it }, "New goal", Modifier.weight(1f), singleLine = true,
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
            )
            PixelIconButton(Sprite.PLUS, "Add goal", ::add, enabled = draft.isNotBlank())
        }
    }
    goals.firstOrNull { it.id == editing }?.let { g ->
        EditGoalDialog(
            g, { editing = null },
            onSave = { t -> app.changeGoal(g) { it.copy(title = t) }; editing = null },
            onDelete = { app.writeInOrder { deleteGoal(g.id) }; editing = null },
        )
    }
}

@Composable
private fun EditGoalDialog(goal: Goal, onDismiss: () -> Unit, onSave: (String) -> Unit, onDelete: () -> Unit) {
    var title by rememberSaveable(goal.id) { mutableStateOf(goal.title) }
    var sure by rememberSaveable(goal.id) { mutableStateOf(false) }
    PixelDialog("Edit goal", onDismiss) {
        DialogBody {
            PixelTextField(title, { title = it }, "Goal", singleLine = false, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences))
            PixelButton("Save", { onSave(title.trim()) }, Modifier.fillMaxWidth(), enabled = title.isNotBlank())
            PixelButton(if (sure) "Tap again to delete" else "Delete", { if (sure) onDelete() else sure = true }, Modifier.fillMaxWidth(), ButtonKind.DANGER)
            PixelButton("Cancel", onDismiss, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
        }
    }
}

/** Scrolls when the keyboard or a big font leaves little room. */
@Composable
internal fun ColumnScope.DialogBody(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), content = content)

@Composable
internal fun Swatch(color: Color, text: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(12.dp).height(12.dp).background(color).border(1.dp, Pixel.Border))
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = Pixel.TextSoft)
    }
}
