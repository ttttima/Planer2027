package com.tima.planer2027.ui.stats

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tima.planer2027.Words
import com.tima.planer2027.data.YEAR_END
import com.tima.planer2027.data.YEAR_START
import com.tima.planer2027.planer
import com.tima.planer2027.tr
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.Nav
import com.tima.planer2027.ui.capital
import com.tima.planer2027.ui.journal.rememberToday
import com.tima.planer2027.ui.minutesText
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelBar
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelIcon
import com.tima.planer2027.ui.pixel.PixelIconButton
import com.tima.planer2027.ui.pixel.PixelPanel
import com.tima.planer2027.ui.pixel.PixelScene
import com.tima.planer2027.ui.pixel.Round
import com.tima.planer2027.ui.pixel.Scene
import com.tima.planer2027.ui.pixel.ScreenHeader
import com.tima.planer2027.ui.pixel.SectionHeader
import com.tima.planer2027.ui.pixel.Sprite
import com.tima.planer2027.ui.shortDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import java.time.LocalDate

/** Charts and averages for a week, a month or the year. */
@Composable
fun StatsScreen(nav: Nav) {
    val app = LocalContext.current.planer
    val today = rememberToday()
    var periodName by rememberSaveable { mutableStateOf(Period.WEEK.name) }
    // null follows today.
    var anchor by rememberSaveable { mutableStateOf<Long?>(null) }
    val period = Period.valueOf(periodName)
    val range = rangeOf(period, anchor?.let(LocalDate::ofEpochDay) ?: today)
    val flow = remember(period, range, today, Words.lang) {
        val load = neededDays(period, range, today)
        combine(app.repo.days(load.from, load.to), app.settings.settings) { days, s -> buildStats(period, range, days, s.goals, s.weights, today) }
            .flowOn(Dispatchers.Default)
    }
    val stats by flow.collectAsStateWithLifecycle(null)
    fun show(r: DateRange) { anchor = if (today in r) null else r.from.toEpochDay() }

    // Nothing before the first data: a shorter list would forget where the user had scrolled to.
    val s = stats ?: return
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("title") { ScreenHeader(tr("Stats", "Statystyki"), null) }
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
                    Text(tr("Nothing recorded here", "Tu nic nie zapisano"), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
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
    Row(Modifier.fillMaxWidth().background(Pixel.Input, Round.Control).border(1.dp, Pixel.Border, Round.Control).selectableGroup()) {
        Period.entries.forEach { p -> Segment(p.label, p == period, Modifier.weight(1f)) { onPeriod(p) } }
    }
    Spacer(Modifier.height(8.dp))
    val name = period.label.lowercase()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PixelIconButton(Sprite.LEFT, tr("Previous $name", "Poprzedni $name"), { onShift(-1) }, enabled = back)
        Text(title, Modifier.weight(1f).semantics { heading(); liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        PixelIconButton(Sprite.RIGHT, tr("Next $name", "Następny $name"), { onShift(1) }, enabled = forward)
    }
    if (!isNow) PixelButton(tr("Back to this $name", "Pokaż bieżący $name"), onNow, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
}

/** One choice of the period control: the whole height takes the touch, the pill inside shows the state. */
@Composable
private fun Segment(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState(); val hovered by touch.collectIsHoveredAsState(); val focused by touch.collectIsFocusedAsState()
    val warmth = if (pressed) 1f else if (hovered) 0.5f else 0f
    val fill by animateColorAsState(if (on) lerp(Pixel.Primary, Pixel.Royal, warmth) else Pixel.Deep.copy(alpha = warmth * 0.5f), tween(150), label = "segment")
    val ink by animateColorAsState(if (on) Pixel.Text else Pixel.TextSoft, tween(150), label = "label")
    Box(modifier.heightIn(min = 48.dp).selectable(on, touch, null, role = Role.Tab, onClick = onClick).padding(4.dp)) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 40.dp).background(fill, Round.Small)
                .then(if (focused) Modifier.border(2.dp, Pixel.Light, Round.Small) else Modifier).padding(horizontal = 8.dp, vertical = 6.dp),
            Alignment.Center,
        ) { Text(label, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1) }
    }
}

private val StatKind.icon get() = when (this) {
    StatKind.SCORE -> Sprite.CROWN; StatKind.SCREEN -> Sprite.EYE; StatKind.OUTDOOR -> Sprite.TREE; StatKind.WATER -> Sprite.POTION
    StatKind.WORKOUT -> Sprite.SWORD; StatKind.STEPS -> Sprite.BOOT; StatKind.SLEEP -> Sprite.BED; StatKind.MOOD -> Sprite.HEART
}
/** The violet of every chart, just bright enough to stand out at 3:1 on a card. */
private val Bars get() = lerp(Pixel.Royal, Pixel.Light, 0.6f)

@Composable
private fun SeriesPanel(period: Period, range: DateRange, series: Series, onOpen: (Point) -> Unit) {
    val kind = series.kind
    val sum = series.summary ?: return
    var selected by rememberSaveable(period, range.from.toEpochDay()) { mutableStateOf<Int?>(null) }
    val goalText = series.goal?.let { kind.text(it.toDouble()) }
    PixelPanel(Modifier.fillMaxWidth()) {
        SectionHeader(kind.title, icon = kind.icon)
        Spacer(Modifier.height(8.dp))
        // The average is what the card is about; everything else is quieter.
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            Text(kind.text(sum.average), style = MaterialTheme.typography.displaySmall)
            Text(averageOver(sum.days), style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
        }
        Spacer(Modifier.height(8.dp))
        val change = changeOf(kind, sum, period)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (change?.better != null) {
                PixelIcon(if (change.better) Sprite.STAR else Sprite.SKULL, if (change.better) tr("Better", "Lepiej") else tr("Worse", "Gorzej"), size = 16.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                change?.text ?: tr("Nothing recorded the ${period.label.lowercase()} before to compare with", "${period.label} wcześniej: brak danych do porównania"),
                style = MaterialTheme.typography.bodySmall, color = if (change == null) Pixel.TextSoft else Pixel.Text,
            )
        }
        Spacer(Modifier.height(16.dp))
        PixelChart(period, series, Bars, selected, { selected = it })
        PointDetail(period, series, selected, { selected = it }, onOpen)
        Spacer(Modifier.height(8.dp))
        Figures(
            buildList {
                add(Triple(if (kind.atMost) tr("Lowest", "Najmniej") else tr("Best", "Najlepiej"), kind.text(sum.best), shortDate(sum.bestDate).capital()))
                if (sum.goalDays != null) {
                    val label = if (kind == StatKind.SCORE) tr("Great days", "Świetne dni") else tr("Goal met", "Cel osiągnięty")
                    add(Triple(label, tr("${sum.goalDays} of ${sum.days}", "${sum.goalDays} z ${sum.days}"), tr("recorded days", "dni z danymi")))
                }
                if (kind.hasTotal) add(Triple(tr("Total", "Razem"), kind.text(sum.total), null))
            },
        )
        val notes = listOfNotNull(
            goalText?.let {
                when {
                    kind == StatKind.SCORE -> tr("Dashed line: $it, a great day", "Linia przerywana: $it, świetny dzień")
                    kind.atMost -> tr("Dashed line: goal, $it or less", "Linia przerywana: cel, $it lub mniej")
                    else -> tr("Dashed line: goal, $it", "Linia przerywana: cel, $it")
                }
            },
            if (period == Period.YEAR) tr("Each mark is an average day of that month", "Każdy znacznik to średni dzień danego miesiąca") else null,
            when {
                sum.onlyToday -> tr("Only today so far, and it is still running.", "Na razie tylko dziś, a dzień jeszcze trwa.")
                sum.todayLeftOut -> tr("Today is still running, so these figures leave it out.", "Dzisiejszy dzień jeszcze trwa, więc te liczby go pomijają.")
                else -> null
            },
        )
        if (notes.isNotEmpty()) Spacer(Modifier.height(16.dp))
        notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft) }
    }
}

/** Label, value and detail side by side: three in a row, or two where large letters or a small phone leave no room. */
@Composable
private fun Figures(all: List<Triple<String, String, String?>>) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val columns = if (maxWidth / LocalDensity.current.fontScale >= 280.dp) 3 else 2
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        all.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                row.forEach { (label, value, detail) -> Figure(label, value, detail, Modifier.weight(1f)) }
                // Keeps the columns of all rows and cards in line.
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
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
        PixelIconButton(Sprite.LEFT, tr("Previous bar", "Poprzedni słupek"), { onSelect(if (index == null) newest else index - 1) }, enabled = index == null || index > 0)
        Column(
            Modifier.weight(1f).heightIn(min = 48.dp)
                .then(if (point == null || !opens) Modifier else Modifier.clip(Round.Small).clickable(role = Role.Button) { onOpen(point) })
                .semantics { liveRegion = LiveRegionMode.Polite },
            Arrangement.Center, Alignment.CenterHorizontally,
        ) {
            if (point == null) Text(tr("Tap a bar for its value", "Dotknij słupka, by zobaczyć wartość"), style = MaterialTheme.typography.bodyMedium, color = Pixel.TextSoft, textAlign = TextAlign.Center)
            else {
                Text("${pointName(period, point)}: ${pointValue(period, series.kind, point)}", style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
                if (opens) Text(if (period == Period.YEAR) tr("See this month", "Zobacz ten miesiąc") else tr("Open this day", "Otwórz ten dzień"), style = MaterialTheme.typography.labelMedium, color = Pixel.Pink)
            }
        }
        PixelIconButton(Sprite.RIGHT, tr("Next bar", "Następny słupek"), { onSelect(if (index == null) newest else index + 1) }, enabled = index == null || index < last)
    }
}

@Composable
private fun Figure(label: String, value: String, detail: String?, modifier: Modifier) = Column(modifier.semantics(mergeDescendants = true) {}) {
    Text(label, style = MaterialTheme.typography.labelMedium, color = Pixel.TextSoft)
    Spacer(Modifier.height(2.dp))
    Text(value, style = MaterialTheme.typography.titleMedium)
    if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
}

@Composable
private fun AppsPanel(apps: List<AppTotal>) = PixelPanel(Modifier.fillMaxWidth()) {
    SectionHeader(tr("Top apps", "Najczęściej używane"), icon = Sprite.HOURGLASS)
    val most = apps.first().minutes
    apps.forEach { a ->
        Column(Modifier.fillMaxWidth().padding(top = 12.dp).semantics(mergeDescendants = true) {}) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    Text(tr("on ${daysText(a.days)}", if (a.days == 1) "w 1 dniu" else "w ${a.days} dniach"), style = MaterialTheme.typography.labelMedium, color = Pixel.TextSoft)
                }
                Spacer(Modifier.width(12.dp))
                Text(minutesText(a.minutes), style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(8.dp))
            PixelBar(a.minutes.toFloat() / most, color = Bars)
        }
    }
}

@Composable
private fun InsightsPanel(s: PeriodStats) = PixelPanel(Modifier.fillMaxWidth()) {
    SectionHeader(tr("Insights", "Wnioski"), icon = Sprite.CANDLE)
    Text(tr("From all finished days of ${s.insightYear}", "Ze wszystkich zakończonych dni roku ${s.insightYear}"), style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
    Spacer(Modifier.height(16.dp))
    if (s.insights.isEmpty()) {
        Text(
            tr(
                "Insights appear once there are at least $MIN_GROUP days on both sides of a comparison, such as workout days and other days. Scored so far: ${daysText(s.scoredDays)}.",
                "Wnioski pojawią się, gdy po obu stronach porównania będzie co najmniej $MIN_GROUP dni, na przykład z treningiem i bez. Dni z wynikiem do tej pory: ${s.scoredDays}.",
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        return@PixelPanel
    }
    s.insights.forEach { i ->
        Row(Modifier.padding(bottom = 16.dp).semantics(mergeDescendants = true) {}) {
            PixelIcon(when (i.topic) { Topic.WORKOUT -> Sprite.SWORD; Topic.WEEKDAY -> Sprite.CALENDAR; Topic.SLEEP -> Sprite.BED; Topic.OUTDOOR -> Sprite.TREE }, null, size = 20.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(i.finding, style = MaterialTheme.typography.bodyMedium)
                if (i.detail.isNotEmpty()) Text(i.detail, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
            }
        }
    }
    Text(tr("Averages only: they do not show what caused what.", "To tylko średnie: nie pokazują, co z czego wynika."), style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
}

@Composable
private fun EmptyPeriod(period: Period, isNow: Boolean) = Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    PixelScene(Scene.MIDNIGHT, Modifier.fillMaxWidth().height(148.dp).clip(Round.Card))
    Spacer(Modifier.height(20.dp))
    Text(if (isNow) tr("Nothing here yet", "Jeszcze nic tu nie ma") else tr("Nothing to show", "Brak danych"), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Spacer(Modifier.height(8.dp))
    Text(
        if (isNow) {
            val inThis = when (period) { Period.WEEK -> "w tym tygodniu"; Period.MONTH -> "w tym miesiącu"; Period.YEAR -> "w tym roku" }
            tr("Charts appear as soon as something is tracked or entered this ${period.label.lowercase()}.", "Wykresy pojawią się, gdy tylko coś się $inThis zapisze.")
        } else tr("Nothing was recorded in this ${period.label.lowercase()}.", "W tym okresie nic nie zapisano."),
        Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyMedium, color = Pixel.TextSoft, textAlign = TextAlign.Center,
    )
}
