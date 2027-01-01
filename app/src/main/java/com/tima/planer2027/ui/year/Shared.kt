package com.tima.planer2027.ui.year

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.tima.planer2027.PlanerApp
import com.tima.planer2027.data.Goal
import com.tima.planer2027.data.Repository
import com.tima.planer2027.planer
import com.tima.planer2027.tr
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
import com.tima.planer2027.ui.pixel.Round
import com.tima.planer2027.ui.pixel.SectionHeader
import com.tima.planer2027.ui.pixel.Sprite
import java.time.LocalDate
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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

/** Around the cards of a page; the calendar takes [SIDE_IN] more on both sides, or its days would be less than 48dp wide on a 360dp phone. */
internal val PagePadding = PaddingValues(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 24.dp)
private val SIDE_IN = 4.dp
internal val CardSide = Modifier.padding(horizontal = SIDE_IN)

/** A picture as the top of a [PixelPanel]: out to its edges, under its border. Put it first. */
internal fun Modifier.coverOfPanel(height: Dp): Modifier = layout { measurable, constraints ->
    val out = PanelPadding.roundToPx()
    val p = measurable.measure(Constraints.fixed(constraints.maxWidth + 2 * out, height.roundToPx()))
    layout(constraints.maxWidth, p.height - out) { p.place(-out, -out) }
}.clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
/** What [PixelPanel] puts around its content. */
private val PanelPadding = 16.dp

/** One line of a Notion-like property table. */
@Composable
internal fun PropertyRow(
    icon: Sprite, label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = Pixel.Text,
    hint: String? = null, hintColor: Color = Pixel.TextSoft, valueHint: String? = null, onClick: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.clip(Round.Small).clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 52.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(icon, null, size = 20.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = hintColor)
        }
        Spacer(Modifier.width(12.dp))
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
            if (goals.isNotEmpty()) Text(
                goals.count { it.done }.let { tr("$it of ${goals.size} done", "Zrobione: $it z ${goals.size}") },
                style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft,
            )
        }
        if (goals.isEmpty()) Text(emptyText, Modifier.padding(top = 4.dp, bottom = 8.dp), color = Pixel.TextSoft)
        goals.forEachIndexed { i, g ->
            if (i > 0) Spacer(Modifier.height(12.dp))
            PixelCheckRow(
                g.title, g.done, { done -> app.changeGoal(g) { it.copy(progress = if (done) 100 else 90) } },
                trailing = { PixelIconButton(Sprite.EDIT, tr("Edit goal ${g.title}", "Edytuj cel ${g.title}"), { editing = g.id }) },
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PixelBar(g.progress / 100f, Modifier.weight(1f), if (g.done) Pixel.Light else if (Pixel.look.mono) Pixel.ControlEdge else Pixel.Primary)
                Spacer(Modifier.width(16.dp))
                PixelStepper(
                    "${g.progress}%",
                    { app.changeGoal(g) { it.copy(progress = (it.progress - 10).coerceAtLeast(0)) } },
                    { app.changeGoal(g) { it.copy(progress = (it.progress + 10).coerceAtMost(100)) } },
                    label = tr("progress on ${g.title}", "postęp: ${g.title}"),
                )
            }
        }
        Spacer(Modifier.height(if (goals.isEmpty()) 8.dp else 16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelTextField(
                draft, { draft = it }, tr("New goal", "Nowy cel"), Modifier.weight(1f), singleLine = true,
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
            )
            PixelIconButton(Sprite.PLUS, tr("Add goal", "Dodaj cel"), ::add, enabled = draft.isNotBlank())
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
    PixelDialog(tr("Edit goal", "Edytuj cel"), onDismiss) {
        DialogBody {
            PixelTextField(title, { title = it }, tr("Goal", "Cel"), singleLine = false, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences))
            PixelButton(tr("Save", "Zapisz"), { onSave(title.trim()) }, Modifier.fillMaxWidth(), enabled = title.isNotBlank())
            PixelButton(if (sure) tr("Tap again to delete", "Dotknij znowu, aby usunąć") else tr("Delete", "Usuń"), { if (sure) onDelete() else sure = true }, Modifier.fillMaxWidth(), ButtonKind.DANGER)
            PixelButton(tr("Cancel", "Anuluj"), onDismiss, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
        }
    }
}

/** Scrolls when the keyboard or a big font leaves little room. */
@Composable
internal fun ColumnScope.DialogBody(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp), content = content)

/** An entry of a legend, a square like the ones it explains. */
@Composable
internal fun Swatch(color: Color, text: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = Pixel.TextSoft)
    }
}
