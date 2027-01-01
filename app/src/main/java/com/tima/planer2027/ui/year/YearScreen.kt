package com.tima.planer2027.ui.year

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tima.planer2027.data.Goal
import com.tima.planer2027.data.PLAN_YEAR
import com.tima.planer2027.data.Scoring
import com.tima.planer2027.data.YEAR_END
import com.tima.planer2027.data.YEAR_START
import com.tima.planer2027.planer
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.Nav
import com.tima.planer2027.ui.monthName
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelBar
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelPanel
import com.tima.planer2027.ui.pixel.PixelScene
import com.tima.planer2027.ui.pixel.Scene
import com.tima.planer2027.ui.pixel.SectionHeader
import com.tima.planer2027.ui.pixel.Sprite
import com.tima.planer2027.ui.shortDate
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.time.YearMonth

private data class YearData(val scores: Map<LocalDate, Int>, /** Index 0 is the whole year. */ val goals: List<List<Goal>>)

@Composable
fun YearScreen(nav: Nav) {
    val repo = LocalContext.current.planer.repo
    val today by rememberToday()
    val flow = remember(repo) {
        combine(repo.scores(YEAR_START, YEAR_END), combine((0..12).map(repo::goals)) { it.toList() }, ::YearData)
    }
    // Nothing is drawn until the data is there, so "no goals yet" never flashes and the scroll position survives.
    val data = flow.collectAsStateWithLifecycle(null).value ?: return
    val view = remember(data.scores, today) { yearOverview(data.scores, today) }
    val columns = if (LocalConfiguration.current.screenWidthDp >= 600) 4 else 2

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("cover") { YearCover(today) }
        item("summary") { YearSummary(view, nav) }
        item("pixels") { YearInPixels(view, today, nav) }
        item("goals") { GoalsPanel("Year goals", 0, data.goals[0], "No goals yet. What should 2027 be remembered for?") }
        item("gallery") { SectionHeader("The twelve months", icon = Sprite.CALENDAR) }
        items(view.months.chunked(columns), key = { it.first().month }) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { MonthCardView(it, data.goals[it.month], YearMonth.from(today) == YearMonth.of(PLAN_YEAR, it.month), Modifier.weight(1f)) { nav.open(Dest.Month(it.month)) } }
            }
        }
    }
}

@Composable
private fun YearCover(today: LocalDate) {
    val begun = daysBegun(today)
    val fraction = begun / YEAR_START.lengthOfYear().toFloat()
    PixelPanel(Modifier.fillMaxWidth(), accent = Pixel.Primary) {
        Box(Modifier.fillMaxWidth().height(168.dp)) {
            PixelScene(Scene.HORIZON, Modifier.fillMaxSize())
            Text(
                "$PLAN_YEAR", Modifier.align(Alignment.BottomStart).background(Pixel.Ink.copy(alpha = 0.75f)).padding(horizontal = 12.dp).semantics { heading() },
                style = MaterialTheme.typography.displayLarge,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            Text(yearProgressText(today), Modifier.weight(1f))
            Text("${(fraction * 100).toInt()}%", color = Pixel.Accent, style = MaterialTheme.typography.titleSmall)
        }
        Spacer(Modifier.height(4.dp))
        PixelBar(fraction, color = Pixel.Accent)
    }
}

@Composable
private fun YearSummary(view: YearOverview, nav: Nav) {
    PixelPanel(Modifier.fillMaxWidth()) {
        PropertyRow(
            Sprite.SHIELD, "Average score", view.average?.toString() ?: "--", hint = view.average?.let { Scoring.rank(it).second },
            valueHint = counted(view.scores.size, "day") + " scored",
        )
        PropertyRow(
            Sprite.CROWN, "Best day", view.best?.second?.toString() ?: "--", hint = view.best?.let { shortDate(it.first) } ?: "No scored day yet",
            valueColor = if (view.best == null) Pixel.Text else Pixel.Accent, onClick = view.best?.let { { nav.open(Dest.Day(it.first)) } },
        )
        PropertyRow(Sprite.FLAME, "Current streak", counted(view.streaks.current, "day"), hint = "Days in a row with $STREAK_SCORE or more")
        PropertyRow(Sprite.STAR, "Longest streak", counted(view.streaks.longest, "day"))
    }
}

@Composable
private fun YearInPixels(view: YearOverview, today: LocalDate, nav: Nav) {
    // The first day shown is today; after that the one the user picked.
    var picked by rememberSaveable { mutableStateOf<Long?>(null) }
    val selected = picked?.let(LocalDate::ofEpochDay) ?: today.takeIf { it.year == PLAN_YEAR }
    PixelPanel(Modifier.fillMaxWidth()) {
        SectionHeader("Year in pixels", icon = Sprite.GEM)
        Heatmap(view, today, selected, { picked = it.toEpochDay() }, { nav.open(Dest.Month(it)) })
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selected == null) Text("Tap a pixel to see its day.", color = Pixel.TextSoft)
            else {
                val score = view.scores[selected]
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                    Text(shortDate(selected), style = MaterialTheme.typography.titleSmall)
                    Text(
                        when {
                            score != null -> "$score  ${Scoring.rank(score).second}"
                            selected > today -> "Still to come"
                            selected == today -> "No score yet"
                            else -> "No score"
                        },
                        color = Pixel.TextSoft,
                    )
                }
                PixelButton("Open day", { nav.open(Dest.Day(selected)) }, kind = ButtonKind.SECONDARY)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(80, 65, 50, 30).forEach { Swatch(Pixel.score(it), "$it+") }
            Swatch(Pixel.score(0), "under 30")
            Swatch(Pixel.score(null), "no score")
            Swatch(Pixel.Background, "to come")
        }
    }
}

/** A cell is too small for a finger: tap or slide picks the nearest day, and the line below opens it. */
@Composable
private fun Heatmap(view: YearOverview, today: LocalDate, selected: LocalDate?, onPick: (LocalDate) -> Unit, onOpenMonth: (Int) -> Unit) {
    val density = LocalDensity.current
    val rowHeight = with(density) { 19.sp.toDp() }.coerceAtLeast(20.dp)
    val labelWidth = with(density) { 28.sp.toDp() }
    val pick by rememberUpdatedState(onPick)
    Row(Modifier.fillMaxWidth().height(rowHeight * 12)) {
        Column(Modifier.width(labelWidth).clearAndSetSemantics { }) {
            (1..12).forEach { Box(Modifier.height(rowHeight), Alignment.CenterStart) { Text(monthName(it).take(3), style = MaterialTheme.typography.labelSmall, color = Pixel.TextSoft, maxLines = 1, softWrap = false) } }
        }
        Box(Modifier.weight(1f)) {
            Canvas(
                Modifier.fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures { pick(heatmapDay(it.x, it.y, size.width / 31f, size.height / 12f)) } }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { c, _ -> c.consume(); pick(heatmapDay(c.position.x, c.position.y, size.width / 31f, size.height / 12f)) }
                    },
            ) {
                val w = size.width / 31
                val h = size.height / 12
                val gap = 1.dp.toPx()
                var day = YEAR_START
                while (day <= YEAR_END) {
                    val at = Offset((day.dayOfMonth - 1) * w, (day.monthValue - 1) * h)
                    if (day == selected) drawRect(Pixel.Text, at - Offset(gap, gap), Size(w + gap, h + gap))
                    drawRect(if (day > today) Pixel.Background else Pixel.score(view.scores[day]), at + Offset(gap / 2, gap / 2), Size(w - gap * 1.5f, h - gap * 1.5f))
                    day = day.plusDays(1)
                }
            }
            // For screen readers: one node per month, which opens the month where every day is a button.
            Column(Modifier.matchParentSize()) {
                view.months.forEach { m ->
                    Box(Modifier.weight(1f).fillMaxWidth().semantics {
                        contentDescription = "${monthName(m.month)}: " + (m.average?.let { "average score $it, ${counted(m.scored, "day")} scored" } ?: "no scores")
                        onClick("Open ${monthName(m.month)}") { onOpenMonth(m.month); true }
                    })
                }
            }
        }
    }
}

@Composable
private fun MonthCardView(card: MonthCard, goals: List<Goal>, current: Boolean, modifier: Modifier, onClick: () -> Unit) {
    // Every line is exactly one line high, so neighbours are equally tall.
    PixelPanel(modifier, accent = if (current) Pixel.Accent else Pixel.Border, onClick = onClick) {
        PixelScene(Scene.month(card.month), Modifier.fillMaxWidth().height(72.dp))
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(monthName(card.month), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (current) Text("Now", style = MaterialTheme.typography.labelSmall, color = Pixel.Accent, maxLines = 1)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Average", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft, maxLines = 1)
            Text(
                card.average?.toString() ?: "--", Modifier.background(Pixel.score(card.average)).padding(horizontal = 6.dp),
                style = MaterialTheme.typography.labelLarge, color = onScore(card.average), maxLines = 1,
            )
        }
        Spacer(Modifier.height(4.dp))
        listOf(
            "${counted(card.scored, "day")} scored",
            if (goals.isEmpty()) "No goals" else "${goals.count { it.done }}/${goals.size} goals done",
        ).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}
