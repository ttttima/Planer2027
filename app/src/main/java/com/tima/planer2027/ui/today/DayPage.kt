package com.tima.planer2027.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tima.planer2027.data.DayData
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.Scoring
import com.tima.planer2027.data.Settings
import com.tima.planer2027.planer
import com.tima.planer2027.tr
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.Nav
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelPanel
import com.tima.planer2027.ui.pixel.ScoreEmblem
import java.time.LocalDate
import kotlinx.coroutines.flow.flowOf

/**
 * Everything about one day, shared by the Today tab and the day pages. Call it inside `key(date)`, so that
 * text typed before midnight stays with the day it was typed on.
 */
@Composable
internal fun DayPage(date: LocalDate, today: LocalDate, nav: Nav, taskDraft: MutableState<String> = rememberSaveable { mutableStateOf("") }, afterScore: @Composable () -> Unit = {}) {
    val app = LocalContext.current.planer
    val settings by app.settings.settings.collectAsStateWithLifecycle()
    val loaded by remember(date) { app.repo.day(date) }.collectAsStateWithLifecycle(null)
    val day = loaded ?: run {
        // Tall while loading, or coming back to the page would lose the scroll position.
        Spacer(Modifier.height(4000.dp))
        return
    }
    val isToday = date == today
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        if (date > today) {
            Hint(tr("This day has not come yet. Plan it now; its score begins at midnight.", "Ten dzień dopiero nadejdzie. Zaplanuj go już teraz; wynik ruszy o północy."))
            TasksBlock(day, today, taskDraft)
            HabitsBlock(day, today)
            NoteBlock(day)
            return@Column
        }
        if (isToday) KeepSynced()
        val before by remember(date, isToday) { if (isToday) app.repo.day(date.minusDays(1)) else flowOf(null) }.collectAsStateWithLifecycle(null)
        val states = rememberTrackerStates(settings)
        var editing by rememberSaveable { mutableStateOf<Metric?>(null) }
        ScoreBlock(day, settings, isToday) { nav.open(Dest.Results(date)) }
        afterScore()
        QuickActions(day, settings) { editing = it }
        if (isToday) AlarmBlock(settings.goals.sleepMin)
        TrackedTiles(day, settings, states, isToday, { editing = it }, { nav.open(Dest.Settings) })
        TasksBlock(day, today, taskDraft, before?.tasks.orEmpty().filter { !it.done })
        HabitsBlock(day, today)
        MoodBlock(day)
        LearnedBlock(day, isToday)
        NoteBlock(day)
        editing?.let { MetricDialog(it, day) { editing = null } }
    }
}

/** The score, as the first and biggest thing on the page, straight on the [HeroBackdrop]. */
@Composable
private fun ScoreBlock(day: DayData, settings: Settings, isToday: Boolean, onResults: () -> Unit) {
    val score = remember(day, settings) { Scoring.score(day, settings.goals, settings.weights) }
    var open by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // A soft shade instead of an edge keeps the number readable on any landscape.
        val shade = Pixel.Background
        Box(
            Modifier.size(248.dp).drawBehind {
                val reach = size.minDimension * 0.66f
                drawCircle(Brush.radialGradient(0f to shade.copy(alpha = 0.8f), 0.6f to shade.copy(alpha = 0.66f), 1f to shade.copy(alpha = 0f), radius = reach), reach)
            },
            Alignment.Center,
        ) { ScoreEmblem(score.total, Modifier.size(224.dp)) }
        Column(
            Modifier.padding(top = 4.dp).drawBehind {
                // Flat and wide: an oval of the same soft shade.
                scale(1f, size.height * 1.5f / size.width) { drawCircle(Brush.radialGradient(listOf(shade.copy(alpha = 0.75f), shade.copy(alpha = 0f)), radius = size.width * 0.62f), size.width * 0.62f) }
            },
            Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally,
        ) {
            Text(if (isToday) tr("Score so far", "Wynik do tej pory") else tr("Day score", "Wynik dnia"), style = MaterialTheme.typography.headlineSmall)
            val line = if (score.total == null) (if (isToday) tr("Nothing recorded yet. Drink a cup of water to begin.", "Nic tu jeszcze nie ma. Zacznij od kubka wody.")
                else tr("Nothing was recorded on this day.", "Tego dnia nic nie zapisano."))
            else if (isToday) tr("Everything you do today still counts.", "Wszystko, co dziś robisz, wciąż się liczy.") else rankLine(Scoring.rank(score.total).first, day.date)
            Text(line, style = MaterialTheme.typography.bodySmall, color = Pixel.Text, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
            PixelButton(if (open) tr("Hide points", "Ukryj punkty") else tr("Show points", "Pokaż punkty"), { open = !open }, Modifier.weight(1f).fillMaxHeight(), ButtonKind.SECONDARY)
            PixelButton(tr("Day results", "Wyniki dnia"), onResults, Modifier.weight(1f).fillMaxHeight(), ButtonKind.SECONDARY)
        }
        if (open) PixelPanel(Modifier.fillMaxWidth().padding(top = 16.dp)) { PartRows(day, score, settings.goals) }
    }
}
