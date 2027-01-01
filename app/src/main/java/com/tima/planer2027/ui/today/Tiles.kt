package com.tima.planer2027.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tima.planer2027.data.DayData
import com.tima.planer2027.data.DayScore
import com.tima.planer2027.data.Goals
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.PartScore
import com.tima.planer2027.data.ScorePart
import com.tima.planer2027.data.Settings
import com.tima.planer2027.ui.minutesText
import com.tima.planer2027.ui.numberText
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelBar
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelIcon
import com.tima.planer2027.ui.pixel.PixelIconButton
import com.tima.planer2027.ui.pixel.PixelPanel
import com.tima.planer2027.ui.pixel.SectionHeader
import com.tima.planer2027.ui.pixel.Sprite

internal val ScorePart.sprite: Sprite get() = when (this) {
    ScorePart.SCREEN -> Sprite.EYE
    ScorePart.OUTDOOR -> Sprite.TREE
    ScorePart.WATER -> Sprite.POTION
    ScorePart.WORKOUT -> Sprite.SWORD
    ScorePart.STEPS -> Sprite.BOOT
    ScorePart.SLEEP -> Sprite.BED
    ScorePart.TASKS -> Sprite.SCROLL
    ScorePart.HABITS -> Sprite.FLAME
    ScorePart.LEARNED -> Sprite.QUILL
}
internal val ScorePart.color: Color get() = when (this) {
    ScorePart.SCREEN, ScorePart.LEARNED -> Pixel.Light
    ScorePart.OUTDOOR -> Pixel.Pink
    ScorePart.WATER -> Pixel.Royal
    ScorePart.WORKOUT -> Pixel.Danger
    ScorePart.STEPS, ScorePart.HABITS -> Pixel.Warm
    ScorePart.SLEEP -> Pixel.Primary
    ScorePart.TASKS -> Pixel.Accent
}

/** Every part of the score with its points, and the sum. */
@Composable
internal fun PartRows(day: DayData, score: DayScore, goals: Goals) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    score.parts.forEach { PartRow(it, partText(it.part, day, goals)) }
    scoreSum(score)?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = Pixel.Accent) }
    if (score.parts.any { it.fraction == null && it.weight > 0 }) Hint("Parts without data do not count against you.")
}

@Composable
private fun PartRow(p: PartScore, detail: String) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    PixelIcon(p.part.sprite, null, size = 32.dp)
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(p.part.label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            val counts = p.fraction != null && p.weight > 0
            Text(
                if (p.weight == 0) "off" else if (p.fraction == null) "no data" else "+${pointsText(p.points)} / ${p.weight}",
                style = MaterialTheme.typography.labelLarge, color = if (counts) Pixel.Accent else Pixel.TextSoft,
            )
        }
        Hint(detail)
        PixelBar(p.fraction, color = p.part.color)
    }
}

/** The tracked numbers, two per row, with screen time in full width on top. [onEdit] opens the correction dialog. */
@Composable
internal fun TrackedTiles(
    day: DayData, settings: Settings, states: Map<Metric, TrackerState>?, isToday: Boolean,
    onEdit: (Metric) -> Unit, onEnable: () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val g = settings.goals
    // Access can only change what is tracked from now on, so a past day does not ask for it.
    fun needsAccess(m: Metric) = isToday && states?.get(m) == TrackerState.OFF && day.metrics[m]?.manual == null
    ScreenTile(day, g.screenMin, needsAccess(Metric.SCREEN_MIN), onEdit, onEnable)

    val tiles = listOf(
        Triple(Metric.OUTDOOR_MIN, ScorePart.OUTDOOR, g.outdoorMin), Triple(Metric.STEPS, ScorePart.STEPS, g.steps),
        Triple(Metric.SLEEP_MIN, ScorePart.SLEEP, g.sleepMin),
    ) + listOf(Metric.DISTANCE_M, Metric.CALORIES).filter { day[it] != null }.map { Triple(it, null, null) }
    tiles.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
            row.forEach { (m, part, goal) ->
                PixelPanel(Modifier.weight(1f).fillMaxHeight(), onClick = { onEdit(m) }) {
                    TileHead(part?.sprite ?: if (m == Metric.DISTANCE_M) Sprite.RAVEN else Sprite.FLAME, m.label)
                    Text(metricText(m, day[m]), style = MaterialTheme.typography.titleLarge, color = if (day[m] == null) Pixel.TextSoft else Pixel.Text)
                    if (part != null && goal != null) {
                        PixelBar(day[m]?.let { it.toFloat() / goal.coerceAtLeast(1) }, color = part.color)
                        Hint("Goal ${metricText(m, goal)}")
                    }
                    TileFoot(day, m, needsAccess(m), isToday && states?.get(m) == TrackerState.UNSUPPORTED, onEnable)
                }
            }
        }
    }
}

@Composable
private fun TileHead(icon: Sprite, label: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    PixelIcon(icon, null, size = 24.dp)
    Spacer(Modifier.width(8.dp))
    Text(label, style = MaterialTheme.typography.labelLarge, color = Pixel.Light)
}

/** Where the number comes from, or why there is none. */
@Composable
private fun TileFoot(day: DayData, m: Metric, needsAccess: Boolean, unsupported: Boolean, onEnable: () -> Unit) {
    when {
        needsAccess -> { Spacer(Modifier.height(4.dp)); PixelButton("Enable", onEnable, Modifier.fillMaxWidth()) }
        day.metrics[m]?.manual != null -> Hint("Typed by hand")
        day[m] == null -> Hint(if (unsupported) "Not on this phone. Tap to type." else "No data. Tap to type.")
    }
}

@Composable
private fun ScreenTile(day: DayData, goal: Int, needsAccess: Boolean, onEdit: (Metric) -> Unit, onEnable: () -> Unit) {
    val minutes = day[Metric.SCREEN_MIN]
    var all by rememberSaveable { mutableStateOf(false) }
    PixelPanel(Modifier.fillMaxWidth(), onClick = { onEdit(Metric.SCREEN_MIN) }) {
        TileHead(Sprite.EYE, Metric.SCREEN_MIN.label)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(metricText(Metric.SCREEN_MIN, minutes), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = if (minutes == null) Pixel.TextSoft else Pixel.Text)
            Box(Modifier.heightIn(min = 48.dp).clickable(onClickLabel = "Correct unlocks", role = Role.Button) { onEdit(Metric.UNLOCKS) }, Alignment.Center) {
                Text("Unlocks ${metricText(Metric.UNLOCKS, day[Metric.UNLOCKS])}", color = Pixel.Light)
            }
        }
        PixelBar(minutes?.let { it.toFloat() / goal.coerceAtLeast(1) }, color = if (minutes != null && minutes > goal) Pixel.Danger else ScorePart.SCREEN.color)
        Hint(if (minutes != null && minutes > goal) "${minutesText(minutes - goal)} over the limit of ${minutesText(goal)}" else "Limit ${minutesText(goal)}")
        TileFoot(day, Metric.SCREEN_MIN, needsAccess, false, onEnable)
        (if (all) day.apps else day.apps.take(3)).forEach { app ->
            Row(Modifier.fillMaxWidth().heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(app.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(8.dp))
                Text(minutesText(app.minutes), color = Pixel.Light)
            }
        }
        if (day.apps.size > 3) Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { all = !all }, Alignment.CenterStart) {
            Text(if (all) "Show fewer" else "Show all ${day.apps.size} apps", style = MaterialTheme.typography.labelLarge, color = Pixel.Primary)
        }
    }
}

@Composable
internal fun WaterTile(day: DayData, settings: Settings, onEdit: (Metric) -> Unit) {
    val context = LocalContext.current
    val ml = day[Metric.WATER_ML]
    val cup = settings.cupMl
    fun add(delta: Int) = context.write { addManual(day.date, Metric.WATER_ML, delta) }
    PixelPanel(Modifier.fillMaxWidth(), onClick = { onEdit(Metric.WATER_ML) }) {
        TileValue(Metric.WATER_ML, ScorePart.WATER, ml, settings.goals.waterMl)
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelIconButton(Sprite.MINUS, "Remove $cup ml", { add(-cup) }, enabled = (ml ?: 0) > 0)
            PixelButton("+${numberText(cup)} ml", { add(cup) }, Modifier.weight(1f), icon = Sprite.POTION, enabled = (ml ?: 0) + cup <= Metric.WATER_ML.maxValue)
            PixelIconButton(Sprite.EDIT, "Other amount", { onEdit(Metric.WATER_ML) })
        }
    }
}

@Composable
internal fun WorkoutTile(day: DayData, settings: Settings, onEdit: (Metric) -> Unit) {
    val context = LocalContext.current
    val minutes = day[Metric.WORKOUT_MIN]
    val goal = settings.goals.workoutMin.coerceAtLeast(1)
    fun set(v: Int?) = context.write { setManual(day.date, Metric.WORKOUT_MIN, v) }
    PixelPanel(Modifier.fillMaxWidth(), onClick = { onEdit(Metric.WORKOUT_MIN) }) {
        TileValue(Metric.WORKOUT_MIN, ScorePart.WORKOUT, minutes, goal)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if ((minutes ?: 0) < goal) PixelButton("Done", { set(goal) }, Modifier.weight(1f), icon = Sprite.SWORD)
            else Text("Workout done", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Pixel.Accent)
            if (day.metrics[Metric.WORKOUT_MIN]?.manual != null) PixelButton("Undo", { set(null) }, kind = ButtonKind.SECONDARY)
            PixelIconButton(Sprite.EDIT, "Type workout minutes", { onEdit(Metric.WORKOUT_MIN) })
        }
    }
}

@Composable
private fun TileValue(m: Metric, part: ScorePart, value: Int?, goal: Int) {
    TileHead(part.sprite, m.label)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(metricText(m, value), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = if (value == null) Pixel.TextSoft else Pixel.Text)
        Hint("Goal ${metricText(m, goal)}")
    }
    PixelBar(value?.let { it.toFloat() / goal.coerceAtLeast(1) }, color = part.color)
    Spacer(Modifier.height(8.dp))
}

private val MOODS = listOf(Sprite.MOOD_1 to "Awful", Sprite.MOOD_2 to "Bad", Sprite.MOOD_3 to "Okay", Sprite.MOOD_4 to "Good", Sprite.MOOD_5 to "Great")

/** Tapping the chosen face again takes it back. */
@Composable
internal fun MoodBlock(day: DayData) {
    val context = LocalContext.current
    PixelPanel(Modifier.fillMaxWidth()) {
        SectionHeader("Mood", icon = Sprite.HEART)
        Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(4.dp)) {
            MOODS.forEachIndexed { i, (face, name) ->
                val chosen = day[Metric.MOOD] == i + 1
                Column(
                    Modifier.weight(1f).background(if (chosen) Pixel.Elevated else Pixel.Card).border(Pixel.Unit, if (chosen) Pixel.Accent else Pixel.Card)
                        .selectable(chosen, role = Role.RadioButton) { context.write { setManual(day.date, Metric.MOOD, if (chosen) null else i + 1) } }
                        .heightIn(min = 64.dp),
                    Arrangement.Center, Alignment.CenterHorizontally,
                ) {
                    PixelIcon(face, null, size = 32.dp)
                    Text(name, style = MaterialTheme.typography.labelSmall, color = if (chosen) Pixel.Accent else Pixel.TextSoft, maxLines = 1)
                }
            }
        }
    }
}
