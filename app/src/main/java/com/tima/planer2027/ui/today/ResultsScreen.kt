package com.tima.planer2027.ui.today

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tima.planer2027.data.DayData
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.Scoring
import com.tima.planer2027.data.Settings
import com.tima.planer2027.planer
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.Nav
import com.tima.planer2027.ui.dateText
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelPanel
import com.tima.planer2027.ui.pixel.PixelScene
import com.tima.planer2027.ui.pixel.Scene
import com.tima.planer2027.ui.pixel.ScoreEmblem
import com.tima.planer2027.ui.pixel.ScreenHeader
import com.tima.planer2027.ui.pixel.SectionHeader
import com.tima.planer2027.ui.pixel.Sprite
import java.time.LocalDate
import kotlin.math.roundToInt

/** The 23:00 ritual. It stays on [date] after midnight, and is not limited to the planner's year. */
@Composable
fun ResultsScreen(date: LocalDate, nav: Nav) {
    val app = LocalContext.current.planer
    val today by rememberToday()
    val settings by app.settings.settings.collectAsStateWithLifecycle()
    val day by remember(date) { app.repo.day(date) }.collectAsStateWithLifecycle(null)
    val scores by remember(date) { app.repo.scores(date.minusDays(7), date.minusDays(1)) }.collectAsStateWithLifecycle(null)
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Day results", nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            PixelScene(Scene.MIDNIGHT, Modifier.fillMaxWidth().height(160.dp))
            Column(Modifier.padding(12.dp), Arrangement.spacedBy(12.dp)) {
                Text(dateText(date), Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                val d = day
                if (date > today) {
                    Text("This day has not come yet. Its results wait in the dark.", Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    PixelButton("Go back", nav::back, Modifier.fillMaxWidth())
                } else if (d != null) Results(d, today, settings, scores, nav)
            }
        }
    }
}

@Composable
private fun Results(day: DayData, today: LocalDate, settings: Settings, scores: Map<LocalDate, Int>?, nav: Nav) {
    val score = remember(day, settings) { Scoring.score(day, settings.goals, settings.weights) }
    Verdict(score.total, day.date)
    Comparison(score.total, day.date, scores)
    PixelPanel(Modifier.fillMaxWidth()) {
        SectionHeader("Loot of the day", icon = Sprite.GEM)
        PartRows(day, score, settings.goals)
    }

    // What was missing on arrival stays, or a tile would vanish after the first cup.
    val waterMissing = rememberSaveable { day[Metric.WATER_ML] == null }
    val workoutMissing = rememberSaveable { day[Metric.WORKOUT_MIN] == null }
    var editing by rememberSaveable { mutableStateOf<Metric?>(null) }
    if (waterMissing || workoutMissing) {
        SectionHeader("Before you rest", icon = Sprite.CANDLE)
        if (waterMissing) WaterTile(day, settings) { editing = it }
        if (workoutMissing) WorkoutTile(day, settings) { editing = it }
    }
    MoodBlock(day)
    LearnedBlock(day, day.date == today, minLines = 6)
    editing?.let { MetricDialog(it, day) { editing = null } }

    // Only tomorrow, or today when the ritual runs past midnight, and only if it has a page.
    val next = day.date.plusDays(1)
    if (next >= today && next == clampToYear(next)) {
        PixelButton(if (next == today) "Plan today's quests" else "Plan tomorrow's quests", { nav.open(Dest.Day(next)) }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY, Sprite.SCROLL)
    }
    PixelButton("Seal the day", nav::back, Modifier.fillMaxWidth(), icon = Sprite.LOCK)
}

@Composable
private fun Verdict(total: Int?, date: LocalDate) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
    // Compose ends animations at once when the system has them switched off.
    val shown = remember { Animatable(0f) }
    LaunchedEffect(total) { if (total != null) shown.animateTo(total.toFloat(), tween(900, easing = LinearEasing)) }
    ScoreEmblem(if (total == null) null else shown.value.roundToInt())
    if (total == null) {
        Text("No deeds recorded", style = MaterialTheme.typography.headlineSmall)
        Text("Add what you did below and the score appears.", color = Pixel.TextSoft, textAlign = TextAlign.Center)
    } else {
        val (rank, name) = Scoring.rank(total)
        Text("Rank $rank: $name", style = MaterialTheme.typography.headlineMedium, color = Pixel.Accent, textAlign = TextAlign.Center)
        Text(rankLine(rank, date), color = Pixel.Light, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Comparison(total: Int?, date: LocalDate, scores: Map<LocalDate, Int>?) = PixelPanel(Modifier.fillMaxWidth()) {
    val known = scores.orEmpty()
    listOf("The day before" to known[date.minusDays(1)], "7 day average" to averageBefore(date, known)).forEach { (label, other) ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f))
            differenceText(total, other)?.let { Text(it, color = if (it.startsWith("-")) Pixel.Danger else Pixel.Pink) }
            Text(other?.toString() ?: "--", style = MaterialTheme.typography.titleMedium, color = if (other == null) Pixel.TextSoft else Pixel.Text)
        }
    }
    if (known.isEmpty() && scores != null) { Spacer(Modifier.height(4.dp)); Hint("No earlier days to compare with yet.") }
}
