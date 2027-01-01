package com.tima.planer2027.ui.today

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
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
import com.tima.planer2027.ui.pixel.Round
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

/** One colour for every bar: what it measures is said next to it. */
private val BarColor = Pixel.Light

/** Every part of the score with its points, and the sum. */
@Composable
internal fun PartRows(day: DayData, score: DayScore, goals: Goals) = Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    score.parts.forEach { PartRow(it, partText(it.part, day, goals)) }
    scoreSum(score)?.let {
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(Pixel.Border))
        Text(it, style = MaterialTheme.typography.titleSmall)
    }
    if (score.parts.any { it.fraction == null && it.weight > 0 }) Hint("Parts without data do not count against you.")
}

@Composable
private fun PartRow(p: PartScore, detail: String) = Row(Modifier.fillMaxWidth()) {
    PixelIcon(p.part.sprite, null, size = 20.dp)
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(p.part.label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            val counts = p.fraction != null && p.weight > 0
            Text(
                if (p.weight == 0) "off" else if (p.fraction == null) "no data" else "+${pointsText(p.points)} / ${p.weight}",
                style = MaterialTheme.typography.bodySmall, color = if (counts) Pixel.Text else Pixel.TextSoft,
            )
        }
        Hint(detail)
        PixelBar(p.fraction, Modifier.padding(top = 2.dp).height(6.dp), BarColor)
    }
}

/** The tracked numbers, two per row on a phone, with screen time in full width on top. [onEdit] opens the correction dialog. */
@Composable
internal fun TrackedTiles(
    day: DayData, settings: Settings, states: Map<Metric, TrackerState>?, isToday: Boolean,
    onEdit: (Metric) -> Unit, onEnable: () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val g = settings.goals
    // Access can only change what is tracked from now on, so a past day does not ask for it.
    fun needsAccess(m: Metric) = isToday && states?.get(m) == TrackerState.OFF && day.metrics[m]?.manual == null
    ScreenTile(day, g.screenMin, needsAccess(Metric.SCREEN_MIN), onEdit, onEnable)

    val tiles = listOf(
        Triple(Metric.OUTDOOR_MIN, ScorePart.OUTDOOR, g.outdoorMin), Triple(Metric.STEPS, ScorePart.STEPS, g.steps),
        Triple(Metric.SLEEP_MIN, ScorePart.SLEEP, g.sleepMin),
    ) + listOf(Metric.DISTANCE_M, Metric.CALORIES).filter { day[it] != null }.map { Triple(it, null, null) }
    tiles.chunked(if (wideWindow()) 3 else 2).forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
            row.forEach { (m, part, goal) ->
                PixelPanel(Modifier.weight(1f).fillMaxHeight(), onClick = { onEdit(m) }) {
                    TileHead(part?.sprite ?: if (m == Metric.DISTANCE_M) Sprite.BOOT else Sprite.FLAME, m.label)
                    Spacer(Modifier.height(8.dp))
                    BigValue(m, day[m])
                    if (part != null && goal != null) {
                        PixelBar(day[m]?.let { it.toFloat() / goal.coerceAtLeast(1) }, Modifier.padding(vertical = 8.dp), BarColor)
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
    PixelIcon(icon, null, size = 20.dp)
    Spacer(Modifier.width(10.dp))
    Text(label, style = MaterialTheme.typography.titleSmall, color = Pixel.TextSoft)
}

@Composable
private fun BigValue(m: Metric, value: Int?, modifier: Modifier = Modifier) =
    Text(metricText(m, value), modifier, style = MaterialTheme.typography.headlineMedium, color = if (value == null) Pixel.TextSoft else Pixel.Text)

@Composable
private fun wideWindow() = LocalConfiguration.current.screenWidthDp >= 600

/** Where the number comes from, or why there is none. */
@Composable
private fun ColumnScope.TileFoot(day: DayData, m: Metric, needsAccess: Boolean, unsupported: Boolean, onEnable: () -> Unit) {
    when {
        needsAccess -> {
            Spacer(Modifier.height(12.dp))
            // At the bottom, so that the buttons of two tiles line up.
            Spacer(Modifier.weight(1f))
            PixelButton("Enable", onEnable, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
        }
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
            BigValue(Metric.SCREEN_MIN, minutes, Modifier.weight(1f))
            TextLink("Unlocks ${metricText(Metric.UNLOCKS, day[Metric.UNLOCKS])}", { onEdit(Metric.UNLOCKS) }, label = "Correct unlocks")
        }
        PixelBar(minutes?.let { it.toFloat() / goal.coerceAtLeast(1) }, Modifier.padding(top = 4.dp, bottom = 8.dp), if (minutes != null && minutes > goal) Pixel.Danger else BarColor)
        Hint(if (minutes != null && minutes > goal) "${minutesText(minutes - goal)} over the limit of ${minutesText(goal)}" else "Limit ${minutesText(goal)}")
        TileFoot(day, Metric.SCREEN_MIN, needsAccess, false, onEnable)
        if (day.apps.isNotEmpty()) Spacer(Modifier.height(12.dp))
        (if (all) day.apps else day.apps.take(3)).forEach { app ->
            Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(app.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(8.dp))
                Text(minutesText(app.minutes), color = Pixel.TextSoft)
            }
        }
        if (day.apps.size > 3) TextLink(if (all) "Show fewer" else "Show all ${day.apps.size} apps", { all = !all }, Modifier.fillMaxWidth())
    }
}

/** What people add themselves, one tap away: under each other on a phone, side by side on a wide window. */
@Composable
internal fun QuickActions(day: DayData, settings: Settings, water: Boolean = true, workout: Boolean = true, onEdit: (Metric) -> Unit) {
    if (water && workout && wideWindow()) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
        WaterTile(day, settings, Modifier.weight(1f).fillMaxHeight(), onEdit)
        WorkoutTile(day, settings, Modifier.weight(1f).fillMaxHeight(), onEdit)
    } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (water) WaterTile(day, settings, Modifier.fillMaxWidth(), onEdit)
        if (workout) WorkoutTile(day, settings, Modifier.fillMaxWidth(), onEdit)
    }
}

@Composable
private fun WaterTile(day: DayData, settings: Settings, modifier: Modifier, onEdit: (Metric) -> Unit) {
    val context = LocalContext.current
    val ml = day[Metric.WATER_ML]
    val cup = settings.cupMl
    fun add(delta: Int) = context.write { addManual(day.date, Metric.WATER_ML, delta) }
    PixelPanel(modifier, onClick = { onEdit(Metric.WATER_ML) }) {
        TileValue(Metric.WATER_ML, ScorePart.WATER, ml, settings.goals.waterMl)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            PixelIconButton(Sprite.MINUS, "Remove $cup ml", { add(-cup) }, enabled = (ml ?: 0) > 0)
            PixelButton("+${numberText(cup)} ml", { add(cup) }, Modifier.weight(1f), icon = Sprite.POTION, enabled = (ml ?: 0) + cup <= Metric.WATER_ML.maxValue)
            PixelIconButton(Sprite.EDIT, "Other amount", { onEdit(Metric.WATER_ML) })
        }
    }
}

@Composable
private fun WorkoutTile(day: DayData, settings: Settings, modifier: Modifier, onEdit: (Metric) -> Unit) {
    val context = LocalContext.current
    val minutes = day[Metric.WORKOUT_MIN]
    val goal = settings.goals.workoutMin.coerceAtLeast(1)
    fun set(v: Int?) = context.write { setManual(day.date, Metric.WORKOUT_MIN, v) }
    PixelPanel(modifier, onClick = { onEdit(Metric.WORKOUT_MIN) }) {
        TileValue(Metric.WORKOUT_MIN, ScorePart.WORKOUT, minutes, goal)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if ((minutes ?: 0) < goal) PixelButton("Done", { set(goal) }, Modifier.weight(1f), icon = Sprite.SWORD)
            else Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                PixelIcon(Sprite.CHECK, null, size = 20.dp, tint = Pixel.Pink)
                Spacer(Modifier.width(8.dp))
                Text("Workout done", style = MaterialTheme.typography.titleSmall)
            }
            if (day.metrics[Metric.WORKOUT_MIN]?.manual != null) PixelButton("Undo", { set(null) }, kind = ButtonKind.SECONDARY)
            PixelIconButton(Sprite.EDIT, "Type workout minutes", { onEdit(Metric.WORKOUT_MIN) })
        }
    }
}

@Composable
private fun TileValue(m: Metric, part: ScorePart, value: Int?, goal: Int) {
    TileHead(part.sprite, m.label)
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        BigValue(m, value, Modifier.weight(1f))
        Hint("Goal ${metricText(m, goal)}")
    }
    PixelBar(value?.let { it.toFloat() / goal.coerceAtLeast(1) }, Modifier.padding(top = 8.dp, bottom = 16.dp), BarColor)
}

private val MOODS = listOf(Sprite.MOOD_1 to "Awful", Sprite.MOOD_2 to "Bad", Sprite.MOOD_3 to "Okay", Sprite.MOOD_4 to "Good", Sprite.MOOD_5 to "Great")

/** Tapping the chosen face again takes it back. */
@Composable
internal fun MoodBlock(day: DayData) {
    val context = LocalContext.current
    PixelPanel(Modifier.fillMaxWidth()) {
        SectionHeader("Mood", icon = Sprite.HEART)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(4.dp)) {
            MOODS.forEachIndexed { i, (face, name) ->
                val chosen = day[Metric.MOOD] == i + 1
                val fill by animateColorAsState(Pixel.Primary.copy(alpha = if (chosen) 0.5f else 0f), tween(150), label = "mood")
                Column(
                    Modifier.weight(1f).clip(Round.Control).background(fill)
                        .selectable(chosen, role = Role.RadioButton) { context.write { setManual(day.date, Metric.MOOD, if (chosen) null else i + 1) } }
                        .heightIn(min = 72.dp).padding(vertical = 8.dp),
                    Arrangement.Center, Alignment.CenterHorizontally,
                ) {
                    PixelIcon(face, null, size = 32.dp)
                    Spacer(Modifier.height(6.dp))
                    Text(name, style = MaterialTheme.typography.labelSmall, color = if (chosen) Pixel.Text else Pixel.TextSoft, maxLines = 1)
                }
            }
        }
    }
}
