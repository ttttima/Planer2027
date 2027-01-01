package com.tima.planer2027.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tima.planer2027.data.DayData
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.Scoring
import com.tima.planer2027.data.Settings
import com.tima.planer2027.planer
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.Nav
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelPanel
import com.tima.planer2027.ui.pixel.ScoreEmblem
import com.tima.planer2027.ui.pixel.Sprite
import kotlinx.coroutines.flow.flowOf
import java.time.LocalDate

/**
 * Everything about one day, shared by the Today tab and the day pages. Call it inside `key(date)`, so that
 * text typed before midnight stays with the day it was typed on.
 */
@Composable
internal fun DayPage(date: LocalDate, today: LocalDate, nav: Nav, questDraft: MutableState<String> = rememberSaveable { mutableStateOf("") }) {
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
            Hint("This day has not come yet. Plan it; the score begins at midnight.")
            QuestsBlock(day, today, questDraft)
            HabitsBlock(day, today)
            NoteBlock(day)
            return@Column
        }
        if (isToday) KeepSynced()
        val before by remember(date, isToday) { if (isToday) app.repo.day(date.minusDays(1)) else flowOf(null) }.collectAsStateWithLifecycle(null)
        val states = rememberTrackerStates(settings)
        var editing by rememberSaveable { mutableStateOf<Metric?>(null) }
        ScoreBlock(day, settings, isToday) { nav.open(Dest.Results(date)) }
        TrackedTiles(day, settings, states, isToday, { editing = it }, { nav.open(Dest.Settings) })
        WaterTile(day, settings) { editing = it }
        WorkoutTile(day, settings) { editing = it }
        MoodBlock(day)
        QuestsBlock(day, today, questDraft, before?.tasks.orEmpty().filter { !it.done })
        HabitsBlock(day, today)
        LearnedBlock(day, isToday)
        NoteBlock(day)
        editing?.let { MetricDialog(it, day) { editing = null } }
    }
}

@Composable
private fun ScoreBlock(day: DayData, settings: Settings, isToday: Boolean, onResults: () -> Unit) {
    val score = remember(day, settings) { Scoring.score(day, settings.goals, settings.weights) }
    var open by rememberSaveable { mutableStateOf(false) }
    PixelPanel(Modifier.fillMaxWidth(), accent = if (score.total == null) Pixel.Border else Pixel.score(score.total), onClick = { open = !open }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScoreEmblem(score.total)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (isToday) "Score so far" else "Day score", style = MaterialTheme.typography.titleMedium)
                if (score.total == null) Hint(if (isToday) "Nothing recorded yet. Drink a cup of water to begin." else "Nothing was recorded on this day.")
                else if (isToday) Hint("The day is not over. Every deed still counts.")
                else Hint(rankLine(Scoring.rank(score.total).first, day.date))
                Spacer(Modifier.height(4.dp))
                Text(if (open) "Hide breakdown" else "Show breakdown", style = MaterialTheme.typography.labelLarge, color = Pixel.Light)
            }
        }
        if (open) {
            Spacer(Modifier.height(12.dp))
            PartRows(day, score, settings.goals)
        }
        Spacer(Modifier.height(12.dp))
        PixelButton("Day results", onResults, Modifier.fillMaxWidth(), ButtonKind.SECONDARY, Sprite.MOON)
    }
}
