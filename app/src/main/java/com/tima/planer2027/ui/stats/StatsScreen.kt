package com.tima.planer2027.ui.stats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tima.planer2027.data.YEAR_START
import com.tima.planer2027.data.YEAR_END
import com.tima.planer2027.planer
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.Nav
import com.tima.planer2027.ui.journal.rememberToday
import com.tima.planer2027.ui.minutesText
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelBar
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelIcon
import com.tima.planer2027.ui.pixel.PixelIconButton
import com.tima.planer2027.ui.pixel.PixelPanel
import com.tima.planer2027.ui.pixel.ScreenHeader
import com.tima.planer2027.ui.pixel.SectionHeader
import com.tima.planer2027.ui.pixel.Sprite
import com.tima.planer2027.ui.shortDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import java.time.LocalDate

/** "Chronicle": charts and averages for a week, a month or the year. */
@Composable
fun StatsScreen(nav: Nav) {
    val app = LocalContext.current.planer
    val today = rememberToday()
    var periodName by rememberSaveable { mutableStateOf(Period.WEEK.name) }
    // null follows today.
    var anchor by rememberSaveable { mutableStateOf<Long?>(null) }
    val period = Period.valueOf(periodName)
    val range = rangeOf(period, anchor?.let(LocalDate::ofEpochDay) ?: today)
    val flow = remember(period, range, today) {
        val load = neededDays(period, range, today)
        combine(app.repo.days(load.from, load.to), app.settings.settings) { days, s -> buildStats(period, range, days, s.goals, s.weights, today) }
            .flowOn(Dispatchers.Default)
    }
    val stats by flow.collectAsStateWithLifecycle(null)
    fun show(r: DateRange) { anchor = if (today in r) null else r.from.toEpochDay() }

    // Nothing before the first data: a shorter list would forget where the user had scrolled to.
    val s = stats ?: return
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("title") { ScreenHeader("Chronicle", null) }
        item("period") {
            PeriodPicker(
                period, rangeTitle(period, range), canGoBack(range, today), canGoForward(range, today), isNow = today in range,
                // The first week begins in 2026: its month and year would be empty ones.
                onPeriod = { p -> anchor = anchor?.coerceAtLeast(minOf(YEAR_START, today).toEpochDay()); periodName = p.name }, onShift = { show(shiftRange(period, range, it)) }, onNow = { anchor = null },
            )
        }
        if (s.isEmpty) item("empty") { EmptyPeriod(s.period, today in s.range) }
        else {
            val (filled, blank) = s.series.partition { it.summary != null }
            items(filled, key = { it.kind.name }) { series ->
                SeriesPanel(
                    s.period, s.range, series,
                    onOpen = { p ->
                        if (s.period == Period.YEAR) { periodName = Period.MONTH.name; show(rangeOf(Period.MONTH, p.from)) } else nav.open(Dest.Day(p.from))
                    },
                )
            }
            if (blank.isNotEmpty()) item("blank") {
                PixelPanel(Modifier.fillMaxWidth()) {
                    Text("Nothing recorded here", style = MaterialTheme.typography.titleSmall)
                    Text(blank.joinToString { it.kind.title }, style = MaterialTheme.typography.bodyMedium, color = Pixel.TextSoft)
                }
            }
            if (s.apps.isNotEmpty()) item("apps") { AppsPanel(s.apps) }
        }
        item("insights") { InsightsPanel(s) }
    }
}

@Composable
private fun PeriodPicker(
    period: Period, title: String, back: Boolean, forward: Boolean, isNow: Boolean,
    onPeriod: (Period) -> Unit, onShift: (Long) -> Unit, onNow: () -> Unit,
) = Column {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Period.entries.forEach { p ->
            PixelButton(p.label, { onPeriod(p) }, Modifier.weight(1f).semantics { selected = p == period }, if (p == period) ButtonKind.PRIMARY else ButtonKind.SECONDARY)
        }
    }
    Spacer(Modifier.height(4.dp))
    val name = period.label.lowercase()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PixelIconButton(Sprite.LEFT, "Previous $name", { onShift(-1) }, enabled = back)
        Text(title, Modifier.weight(1f).semantics { heading(); liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        PixelIconButton(Sprite.RIGHT, "Next $name", { onShift(1) }, enabled = forward)
    }
    if (!isNow) PixelButton("Back to this $name", onNow, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
}

private val StatKind.icon get() = when (this) {
    StatKind.SCORE -> Sprite.CROWN; StatKind.SCREEN -> Sprite.EYE; StatKind.OUTDOOR -> Sprite.TREE; StatKind.WATER -> Sprite.POTION
    StatKind.WORKOUT -> Sprite.SWORD; StatKind.STEPS -> Sprite.BOOT; StatKind.SLEEP -> Sprite.BED; StatKind.MOOD -> Sprite.HEART
}
private val StatKind.color: Color get() = when (this) {
    StatKind.SCORE, StatKind.MOOD -> Pixel.Light; StatKind.SCREEN -> Pixel.Warm; StatKind.OUTDOOR -> Pixel.Pink; StatKind.WATER -> Pixel.Royal
    StatKind.WORKOUT -> Pixel.Danger; StatKind.STEPS -> Pixel.Accent; StatKind.SLEEP -> Pixel.Primary
}

@Composable
private fun SeriesPanel(period: Period, range: DateRange, series: Series, onOpen: (Point) -> Unit) {
    val kind = series.kind
    val sum = series.summary ?: return
    var selected by rememberSaveable(period, range.from.toEpochDay()) { mutableStateOf<Int?>(null) }
    val goalText = series.goal?.let { kind.text(it.toDouble()) }
    PixelPanel(Modifier.fillMaxWidth()) {
        SectionHeader(kind.title, Modifier.semantics { heading() }, kind.icon)
        if (goalText != null) {
            val rule = when { kind == StatKind.SCORE -> "$goalText, a heroic day"; kind.atMost -> "goal, $goalText or less"; else -> "goal, $goalText" }
            Text("Dashed line: $rule", style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
        }
        if (period == Period.YEAR) Text("Each mark is an average day of that month", style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
        Spacer(Modifier.height(8.dp))
        PixelChart(period, series, kind.color, selected, { selected = it })
        PointDetail(period, series, selected, { selected = it }, onOpen)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            Figure("Average", kind.text(sum.average), "over ${daysText(sum.days)}", Modifier.weight(1f))
            Figure(if (kind.atMost) "Lowest" else "Best", kind.text(sum.best), shortDate(sum.bestDate), Modifier.weight(1f))
        }
        if (kind.hasTotal || sum.goalDays != null) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                if (kind.hasTotal) Figure("Total", kind.text(sum.total), null, Modifier.weight(1f))
                if (sum.goalDays != null) Figure(if (kind == StatKind.SCORE) "Heroic days" else "Goal met", "${sum.goalDays} of ${sum.days}", "recorded days", Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(8.dp))
        val change = changeOf(kind, sum, period)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (change?.better != null) {
                PixelIcon(if (change.better) Sprite.STAR else Sprite.SKULL, if (change.better) "Better" else "Worse", size = 16.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                change?.text ?: "Nothing recorded the ${period.label.lowercase()} before to compare with",
                style = MaterialTheme.typography.bodyMedium, color = if (change == null) Pixel.TextSoft else Pixel.Text,
            )
        }
        val note = when {
            sum.onlyToday -> "Only today so far, and it is still running."
            sum.todayLeftOut -> "Today is still running, so these figures leave it out."
            else -> null
        }
        if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
    }
}

/** The exact value of one bar. The arrows reach bars too thin for a finger, and work with a screen reader. */
@Composable
private fun PointDetail(period: Period, series: Series, selected: Int?, onSelect: (Int) -> Unit, onOpen: (Point) -> Unit) {
    val last = series.points.lastIndex
    val newest = series.points.indexOfLast { it.value != null }
    val index = selected?.coerceIn(0, last)
    val point = index?.let { series.points[it] }
    // The day pages cover only the planner's year.
    val opens = point != null && (period == Period.YEAR || point.from in YEAR_START..YEAR_END)
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        PixelIconButton(Sprite.LEFT, "Previous bar", { onSelect(if (index == null) newest else index - 1) }, enabled = index == null || index > 0)
        Column(
            Modifier.weight(1f).heightIn(min = 48.dp)
                .then(if (point == null || !opens) Modifier else Modifier.clickable(role = Role.Button) { onOpen(point) })
                .semantics { liveRegion = LiveRegionMode.Polite },
            Arrangement.Center, Alignment.CenterHorizontally,
        ) {
            if (point == null) Text("Tap a bar for its value", style = MaterialTheme.typography.bodyMedium, color = Pixel.TextSoft, textAlign = TextAlign.Center)
            else {
                Text("${pointName(period, point)}: ${pointValue(period, series.kind, point)}", style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
                if (opens) Text(if (period == Period.YEAR) "See this month" else "Open this day", style = MaterialTheme.typography.labelMedium, color = Pixel.Accent)
            }
        }
        PixelIconButton(Sprite.RIGHT, "Next bar", { onSelect(if (index == null) newest else index + 1) }, enabled = index == null || index < last)
    }
}

@Composable
private fun Figure(label: String, value: String, detail: String?, modifier: Modifier) = Column(modifier.semantics(mergeDescendants = true) {}) {
    Text(label, style = MaterialTheme.typography.labelMedium, color = Pixel.TextSoft)
    Text(value, style = MaterialTheme.typography.titleMedium)
    if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
}

@Composable
private fun AppsPanel(apps: List<AppTotal>) = PixelPanel(Modifier.fillMaxWidth()) {
    SectionHeader("Top apps", Modifier.semantics { heading() }, Sprite.HOURGLASS)
    val most = apps.first().minutes
    apps.forEach { a ->
        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(a.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.width(12.dp))
                Text(minutesText(a.minutes), style = MaterialTheme.typography.titleSmall)
            }
            PixelBar(a.minutes.toFloat() / most, color = Pixel.Warm)
            Text("on ${daysText(a.days)}", style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
        }
    }
}

@Composable
private fun InsightsPanel(s: PeriodStats) = PixelPanel(Modifier.fillMaxWidth()) {
    SectionHeader("Insights", Modifier.semantics { heading() }, Sprite.RAVEN)
    Text("From all finished days of ${s.insightYear}", style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
    Spacer(Modifier.height(8.dp))
    if (s.insights.isEmpty()) {
        Text(
            "The raven speaks once there are at least $MIN_GROUP days on both sides of a comparison, such as workout days and other days. Scored so far: ${daysText(s.scoredDays)}.",
            style = MaterialTheme.typography.bodyMedium,
        )
        return@PixelPanel
    }
    s.insights.forEach { i ->
        Row(Modifier.padding(vertical = 6.dp)) {
            PixelIcon(when (i.topic) { Topic.WORKOUT -> Sprite.SWORD; Topic.WEEKDAY -> Sprite.CALENDAR; Topic.SLEEP -> Sprite.BED; Topic.OUTDOOR -> Sprite.TREE }, null, size = 24.dp)
            Spacer(Modifier.width(12.dp))
            Text(i.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        }
    }
    Text("Averages only: they do not show what caused what.", style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
}

@Composable
private fun EmptyPeriod(period: Period, isNow: Boolean) = PixelPanel(Modifier.fillMaxWidth()) {
    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        PixelIcon(Sprite.CANDLE, null, size = 64.dp)
        Spacer(Modifier.height(12.dp))
        Text("The pages are blank", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(
            if (isNow) "Charts appear as soon as something is tracked or entered this ${period.label.lowercase()}." else "Nothing was recorded in this ${period.label.lowercase()}.",
            style = MaterialTheme.typography.bodyMedium, color = Pixel.TextSoft, textAlign = TextAlign.Center,
        )
    }
}
