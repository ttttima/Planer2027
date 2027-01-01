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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tima.planer2027.data.DayData
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.Scoring
import com.tima.planer2027.data.Settings
import com.tima.planer2027.planer
import com.tima.planer2027.tr
import com.tima.planer2027.track.Trail
import com.tima.planer2027.track.TrailStats
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.Nav
import com.tima.planer2027.ui.dateText
import com.tima.planer2027.ui.kmText
import com.tima.planer2027.ui.minutesText
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelPanel
import com.tima.planer2027.ui.pixel.Scene
import com.tima.planer2027.ui.pixel.ScoreEmblem
import com.tima.planer2027.ui.pixel.ScreenHeader
import com.tima.planer2027.ui.pixel.SectionHeader
import com.tima.planer2027.ui.pixel.Sprite
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The 23:00 look back at the day. It stays on [date] after midnight, and is not limited to the planner's year. */
@Composable
fun ResultsScreen(date: LocalDate, nav: Nav) {
    val app = LocalContext.current.planer
    val today by rememberToday()
    val settings by app.settings.settings.collectAsStateWithLifecycle()
    val day by remember(date) { app.repo.day(date) }.collectAsStateWithLifecycle(null)
    val scores by remember(date) { app.repo.scores(date.minusDays(7), date.minusDays(1)) }.collectAsStateWithLifecycle(null)
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(tr("Day results", "Wyniki dnia"), nav::back, Modifier.padding(horizontal = 4.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
                Cover(Scene.MIDNIGHT, 176.dp)
                Text(dateText(date), Modifier.fillMaxWidth().padding(top = 4.dp), style = MaterialTheme.typography.titleMedium, color = Pixel.TextSoft, textAlign = TextAlign.Center)
                val d = day
                if (date > today) {
                    Text(tr("This day has not come yet. Its results will be here when it is over.", "Ten dzień dopiero nadejdzie. Wyniki pojawią się tu, gdy się skończy."), Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    PixelButton(tr("Go back", "Wróć"), nav::back, Modifier.fillMaxWidth())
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
        SectionHeader(tr("What made your score", "Skąd ten wynik"), icon = Sprite.GEM)
        Spacer(Modifier.height(8.dp))
        PartRows(day, score, settings.goals)
    }

    val context = LocalContext.current
    val trail by produceState<TrailStats?>(null, day) { value = withContext(Dispatchers.IO) { runCatching { Trail.stats(context, day.date) }.getOrNull() } }
    trail?.let { t ->
        PixelPanel(Modifier.fillMaxWidth()) {
            SectionHeader(tr("Where the day went", "Gdzie minął dzień"), icon = Sprite.BOOT)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
                listOfNotNull(tr("Moved", "Ruch") to kmText(t.metres), t.homeMin?.let { tr("At home", "W domu") to minutesText(it) },
                    tr("Places", "Miejsca") to t.places.toString()).forEach { (label, value) ->
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(4.dp)) { Hint(label); Text(value, style = MaterialTheme.typography.titleLarge) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Hint(tr("Where you were is erased once the day results are out. Only these numbers stay.", "Odwiedzone miejsca znikają, gdy wyniki dnia są gotowe. Zostają tylko te liczby."))
        }
    }

    // What was missing on arrival stays, or a tile would vanish after the first cup.
    val waterMissing = rememberSaveable { day[Metric.WATER_ML] == null }
    val workoutMissing = rememberSaveable { day[Metric.WORKOUT_MIN] == null }
    var editing by rememberSaveable { mutableStateOf<Metric?>(null) }
    if (waterMissing || workoutMissing) {
        SectionHeader(tr("Before you rest", "Zanim odpoczniesz"), Modifier.padding(top = 12.dp), icon = Sprite.CANDLE)
        QuickActions(day, settings, waterMissing, workoutMissing) { editing = it }
    }
    MoodBlock(day)
    LearnedBlock(day, day.date == today, minLines = 6)
    editing?.let { MetricDialog(it, day) { editing = null } }

    Spacer(Modifier.height(4.dp))
    // Only tomorrow, or today when it is opened past midnight, and only if it has a page.
    val next = day.date.plusDays(1)
    if (next >= today && next == clampToYear(next)) {
        PixelButton(
            if (next == today) tr("Plan today's tasks", "Zaplanuj zadania na dziś") else tr("Plan tomorrow's tasks", "Zaplanuj zadania na jutro"),
            { nav.open(Dest.Day(next)) }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY, Sprite.SCROLL)
    }
    PixelButton(tr("Done", "Gotowe"), nav::back, Modifier.fillMaxWidth(), icon = Sprite.CHECK)
}

@Composable
private fun Verdict(total: Int?, date: LocalDate) = Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
    // Compose ends animations at once when the system has them switched off.
    val shown = remember { Animatable(0f) }
    LaunchedEffect(total) { if (total != null) shown.animateTo(total.toFloat(), tween(900, easing = LinearEasing)) }
    ScoreEmblem(if (total == null) null else shown.value.roundToInt(), Modifier.size(184.dp))
    Spacer(Modifier.height(8.dp))
    if (total == null) {
        Text(tr("Nothing recorded yet", "Nic jeszcze nie zapisano"), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text(tr("Add what you did below and the score appears.", "Uzupełnij dzień poniżej, a pojawi się wynik."), color = Pixel.TextSoft, textAlign = TextAlign.Center)
    } else {
        val (rank, name) = Scoring.rank(total)
        // The ring already shows the letter.
        Text(rankDay(rank, name), style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        Text(rankLine(rank, date), style = MaterialTheme.typography.bodyLarge, color = Pixel.TextSoft, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Comparison(total: Int?, date: LocalDate, scores: Map<LocalDate, Int>?) = PixelPanel(Modifier.fillMaxWidth()) {
    val known = scores.orEmpty()
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
        listOf(tr("The day before", "Dzień wcześniej") to known[date.minusDays(1)], tr("7 day average", "Średnia z 7 dni") to averageBefore(date, known)).forEach { (label, other) ->
            // Read out as one: label, value, difference.
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(4.dp)) {
                Hint(label)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(other?.toString() ?: "--", Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineMedium, color = if (other == null) Pixel.TextSoft else Pixel.Text)
                    differenceText(total, other)?.let {
                        Text(it, Modifier.alignByBaseline(), style = MaterialTheme.typography.labelLarge, color = if (it.startsWith("-")) Pixel.Danger else Pixel.Pink)
                    }
                }
            }
        }
    }
    if (known.isEmpty() && scores != null) { Spacer(Modifier.height(8.dp)); Hint(tr("No earlier days to compare with yet.", "Nie ma jeszcze wcześniejszych dni do porównania.")) }
}
