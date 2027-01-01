package com.tima.planer2027.ui.year

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tima.planer2027.data.Goal
import com.tima.planer2027.data.PLAN_YEAR
import com.tima.planer2027.data.Scoring
import com.tima.planer2027.data.YEAR_END
import com.tima.planer2027.data.YEAR_START
import com.tima.planer2027.planer
import com.tima.planer2027.tr
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.Nav
import com.tima.planer2027.ui.capital
import com.tima.planer2027.ui.monthName
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelBar
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelIcon
import com.tima.planer2027.ui.pixel.PixelPanel
import com.tima.planer2027.ui.pixel.PixelScene
import com.tima.planer2027.ui.pixel.Round
import com.tima.planer2027.ui.pixel.Scene
import com.tima.planer2027.ui.pixel.SectionHeader
import com.tima.planer2027.ui.pixel.Sprite
import com.tima.planer2027.ui.shortDate
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.combine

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
    val columns = galleryColumns(LocalConfiguration.current.screenWidthDp, LocalDensity.current.fontScale)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PagePadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("cover") { YearCover(today) }
        item("summary") { YearSummary(view, nav) }
        item("pixels") { YearInPixels(view, today, nav) }
        item("goals") {
            val none = tr("No goals yet. What should 2027 be remembered for?", "Nie ma jeszcze celów. Z czego zapamiętasz rok 2027?")
            GoalsPanel(tr("Year goals", "Cele roku"), 0, data.goals[0], none, CardSide)
        }
        item("gallery") { SectionHeader(tr("The twelve months", "Dwanaście miesięcy"), CardSide.padding(top = 12.dp), icon = Sprite.CALENDAR) }
        items(view.months.chunked(columns), key = { it.first().month }) { row ->
            Row(CardSide, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { MonthCardView(it, data.goals[it.month], YearMonth.from(today) == YearMonth.of(PLAN_YEAR, it.month), Modifier.weight(1f)) { nav.open(Dest.Month(it.month)) } }
            }
        }
    }
}

@Composable
private fun YearCover(today: LocalDate) {
    val begun = daysBegun(today)
    val fraction = begun / YEAR_START.lengthOfYear().toFloat()
    PixelPanel(CardSide.fillMaxWidth()) {
        Box(Modifier.coverOfPanel(208.dp)) {
            PixelScene(Scene.HORIZON, Modifier.fillMaxSize())
            // The picture sinks into the card, and the year stands on its quiet part.
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.4f to Pixel.Card.copy(alpha = 0f), 0.8f to Pixel.Card.copy(alpha = 0.85f), 1f to Pixel.Card)))
            Text("$PLAN_YEAR", Modifier.align(Alignment.BottomStart).padding(horizontal = 16.dp).semantics { heading() }, style = MaterialTheme.typography.displayLarge)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(yearProgressText(today), Modifier.weight(1f), color = Pixel.TextSoft)
            Text("${(fraction * 100).toInt()}%", style = MaterialTheme.typography.titleSmall)
        }
        Spacer(Modifier.height(10.dp))
        PixelBar(fraction, color = Pixel.Accent)
    }
}

/** Two by two, set apart by space alone. */
@Composable
private fun YearSummary(view: YearOverview, nav: Nav) {
    PixelPanel(CardSide.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Figure(
                Sprite.SHIELD, tr("Average score", "Średni wynik"), view.average?.toString() ?: "--", view.average?.let { Scoring.rank(it).second },
                scoredText(view.scores.size), Modifier.weight(1f),
            )
            Figure(
                Sprite.CROWN, tr("Best day", "Najlepszy dzień"), view.best?.second?.toString() ?: "--",
                view.best?.let { shortDate(it.first).capital() } ?: tr("No scored day yet", "Brak dni z wynikiem"), null,
                Modifier.weight(1f), if (view.best == null) Pixel.Text else Pixel.Pink, view.best?.let { { nav.open(Dest.Day(it.first)) } },
            )
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Figure(
                Sprite.FLAME, tr("Current streak", "Obecna seria"), daysText(view.streaks.current),
                tr("Days in a row with $STREAK_SCORE or more", "Dni z rzędu z wynikiem od $STREAK_SCORE"), null, Modifier.weight(1f),
            )
            Figure(Sprite.STAR, tr("Longest streak", "Najdłuższa seria"), daysText(view.streaks.longest), null, null, Modifier.weight(1f))
        }
    }
}

/** A number to remember, with what it is above and what it means below. */
@Composable
private fun Figure(icon: Sprite, label: String, value: String, hint: String?, more: String?, modifier: Modifier, color: Color = Pixel.Text, onClick: (() -> Unit)? = null) {
    Column(
        modifier.then(if (onClick != null) Modifier.clip(Round.Small).clickable(role = Role.Button, onClick = onClick) else Modifier.semantics(mergeDescendants = true) { }),
        Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelIcon(icon, null, size = 16.dp)
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = Pixel.TextSoft)
        }
        Text(value, style = MaterialTheme.typography.headlineMedium, color = color)
        listOfNotNull(hint, more).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft) }
    }
}

@Composable
private fun YearInPixels(view: YearOverview, today: LocalDate, nav: Nav) {
    // The first day shown is today; after that the one the user picked.
    var picked by rememberSaveable { mutableStateOf<Long?>(null) }
    val selected = picked?.let(LocalDate::ofEpochDay) ?: today.takeIf { it.year == PLAN_YEAR }
    PixelPanel(CardSide.fillMaxWidth()) {
        SectionHeader(tr("Year in pixels", "Rok w pikselach"), icon = Sprite.GEM)
        Spacer(Modifier.height(8.dp))
        Heatmap(view, today, selected, { picked = it.toEpochDay() }, { nav.open(Dest.Month(it)) })
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selected == null) Text(tr("Tap a pixel to see its day.", "Dotknij piksela, aby zobaczyć dzień."), color = Pixel.TextSoft)
            else {
                val score = view.scores[selected]
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                    Text(shortDate(selected).capital(), style = MaterialTheme.typography.titleSmall)
                    Text(
                        when {
                            score != null -> "$score  ${Scoring.rank(score).second}"
                            selected > today -> tr("Still to come", "Jeszcze przed Tobą")
                            selected == today -> tr("No score yet", "Jeszcze bez wyniku")
                            else -> tr("No score", "Brak wyniku")
                        },
                        color = Pixel.TextSoft,
                    )
                }
                Spacer(Modifier.width(12.dp))
                PixelButton(tr("Open day", "Otwórz dzień"), { nav.open(Dest.Day(selected)) }, kind = ButtonKind.SECONDARY)
            }
        }
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Swatch(Pixel.Background, tr("to come", "przyszłe"))
            Swatch(Pixel.score(null), tr("no score", "bez wyniku"))
            Swatch(Pixel.score(0), tr("under 30", "poniżej 30"))
            listOf(30, 50, 65, 80, 95).forEach { Swatch(Pixel.score(it), "$it+") }
        }
    }
}

/** A cell is too small for a finger: tap or slide picks the nearest day, and the line below opens it. */
@Composable
private fun Heatmap(view: YearOverview, today: LocalDate, selected: LocalDate?, onPick: (LocalDate) -> Unit, onOpenMonth: (Int) -> Unit) {
    val density = LocalDensity.current
    val name = MaterialTheme.typography.labelMedium
    val pick by rememberUpdatedState(onPick)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = constraints.maxWidth
        val columns = if (maxWidth >= 480.dp) 6 else 3
        val grid = remember(width, columns, density) {
            with(density) { YearGrid(width, columns, gutter = 18.dp.roundToPx(), label = name.lineHeight.roundToPx() + 6.dp.roundToPx(), between = 18.dp.roundToPx()) }
        }
        Canvas(
            Modifier.fillMaxWidth().height(with(density) { grid.height.toDp() })
                .pointerInput(grid) { detectTapGestures { pick(grid.day(it.x, it.y)) } }
                .pointerInput(grid) { detectHorizontalDragGestures { c, _ -> c.consume(); pick(grid.day(c.position.x, c.position.y)) } },
        ) {
            val cell = Size(grid.cell.toFloat(), grid.cell.toFloat())
            val ring = grid.gap.toFloat()
            fun at(d: LocalDate) = Offset(grid.x(d).toFloat(), grid.y(d).toFloat())
            // In the gap around its cell, so no colour is covered.
            if (selected != null) drawRect(Pixel.Text, at(selected) - Offset(ring, ring), Size(cell.width + 2 * ring, cell.height + 2 * ring))
            var day = YEAR_START
            while (day <= YEAR_END) {
                drawRect(if (day > today) Pixel.Background else Pixel.score(view.scores[day]), at(day), cell)
                day = day.plusDays(1)
            }
        }
        // For screen readers: one node per month, which opens the month where every day is a button.
        view.months.forEach { m ->
            val now = YearMonth.from(today) == YearMonth.of(PLAN_YEAR, m.month)
            Box(
                Modifier.offset { IntOffset(grid.left(m.month), grid.top(m.month)) }
                    .size(with(density) { grid.monthWidth.toDp() }, with(density) { grid.monthHeight(m.month).toDp() })
                    .semantics {
                        contentDescription = "${monthName(m.month)}: " + (m.average?.let { tr("average score $it, ", "średni wynik $it, ") + scoredText(m.scored) } ?: tr("no scores", "brak wyników"))
                        onClick(tr("Open ${monthName(m.month)}", "Otwórz: ${monthName(m.month)}")) { onOpenMonth(m.month); true }
                    },
            ) {
                Text(monthName(m.month).take(3), Modifier.clearAndSetSemantics { }, style = name, color = if (now) Pixel.Text else Pixel.TextSoft, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun MonthCardView(card: MonthCard, goals: List<Goal>, current: Boolean, modifier: Modifier, onClick: () -> Unit) {
    // Every line is exactly one line high, so neighbours are equally tall.
    PixelPanel(modifier, accent = if (current) Pixel.Accent else Pixel.Border, onClick = onClick) {
        PixelScene(Scene.month(card.month), Modifier.coverOfPanel(96.dp))
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(monthName(card.month), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (current) Text(tr("Now", "Teraz"), style = MaterialTheme.typography.labelSmall, color = Pixel.Pink, maxLines = 1)
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Average", "Średnia"), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft, maxLines = 1)
            Text(
                card.average?.toString() ?: "--", Modifier.background(Pixel.score(card.average), Round.Small).padding(horizontal = 8.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelLarge, color = Pixel.onScore(card.average), maxLines = 1,
            )
        }
        Spacer(Modifier.height(6.dp))
        listOf(
            scoredText(card.scored),
            if (goals.isEmpty()) tr("No goals", "Brak celów") else goals.count { it.done }.let { tr("$it/${goals.size} goals done", "Cele: $it/${goals.size}") },
        ).forEach { Text(it, style = MaterialTheme.typography.labelMedium, color = Pixel.TextSoft, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}
