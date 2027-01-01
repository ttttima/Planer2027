package com.tima.planer2027.ui.year

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tima.planer2027.PlanerApp
import com.tima.planer2027.Words
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.MonthPage
import com.tima.planer2027.data.PLAN_YEAR
import com.tima.planer2027.data.Scoring
import com.tima.planer2027.data.Task
import com.tima.planer2027.planer
import com.tima.planer2027.tr
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.Nav
import com.tima.planer2027.ui.capital
import com.tima.planer2027.ui.dateText
import com.tima.planer2027.ui.litresText
import com.tima.planer2027.ui.minutesText
import com.tima.planer2027.ui.monthName
import com.tima.planer2027.ui.numberText
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelCheckRow
import com.tima.planer2027.ui.pixel.PixelDialog
import com.tima.planer2027.ui.pixel.PixelIcon
import com.tima.planer2027.ui.pixel.PixelIconButton
import com.tima.planer2027.ui.pixel.PixelPanel
import com.tima.planer2027.ui.pixel.PixelScene
import com.tima.planer2027.ui.pixel.PixelTextField
import com.tima.planer2027.ui.pixel.Round
import com.tima.planer2027.ui.pixel.Scene
import com.tima.planer2027.ui.pixel.ScreenHeader
import com.tima.planer2027.ui.pixel.SectionHeader
import com.tima.planer2027.ui.pixel.Sprite
import com.tima.planer2027.ui.shortDate
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock

@Composable
fun MonthScreen(month: Int, nav: Nav) {
    val app = LocalContext.current.planer
    val ym = remember(month) { YearMonth.of(PLAN_YEAR, month) }
    val before = remember(ym) { ym.minusMonths(1) }
    val today by rememberToday()
    val settings by app.settings.settings.collectAsStateWithLifecycle()
    val draft = rememberDraft(month, app)
    // The month before comes along in the same query, for the comparison.
    val flow = remember(ym) { combine(app.repo.days(before.atDay(1), ym.atEndOfMonth()), app.repo.goals(month), ::Pair) }
    val (days, goals) = flow.collectAsStateWithLifecycle(null).value ?: return
    val page = draft.page ?: return

    val scores = remember(days, settings.goals, settings.weights, today) {
        days.filterKeys { it <= today }.mapNotNull { (d, v) -> Scoring.score(v, settings.goals, settings.weights).total?.let { d to it } }.toMap()
    }
    val now = remember(days, scores) { monthSummary(ym, days, scores, today) }
    val last = remember(days, scores) { monthSummary(before, days, scores, today) }
    val (upcoming, missed) = remember(days, today) { openTasks(ym, days, today) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val plannable = remember(ym, today) { plannableDays(ym, today) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PagePadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("cover") { MonthCover(month, nav) }
        item("calendar") {
            Column {
                CalendarGrid(ym, today, { d ->
                    val day = days[d]
                    CellInfo(scores[d], day?.tasks?.count { !it.done } ?: 0, !day?.learned.isNullOrBlank())
                }, { nav.open(Dest.Day(it)) })
                FlowRow(CardSide.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Swatch(OpenMark, tr("open tasks", "otwarte zadania"))
                    Swatch(LearnedMark, tr("learned", "nauka"))
                }
            }
        }
        item("summary") { SummaryPanel(now, last, inMonth(before.monthValue), nav) }
        item("goals") {
            val none = tr("No goals for ${monthName(month)} yet.", "Nie ma jeszcze celów na ${monthName(month).lowercase(Words.locale)}.")
            GoalsPanel(tr("Month goals", "Cele miesiąca"), month, goals, none, CardSide)
        }
        item("pages") {
            PixelPanel(CardSide.fillMaxWidth()) {
                SectionHeader(tr("Intention", "Zamiar"), icon = Sprite.CANDLE)
                PixelTextField(
                    page.intention, { draft.page = page.copy(intention = it) }, tr("What is this month for?", "Jaki plan na ten miesiąc?"), minLines = 3,
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
                )
                Spacer(Modifier.height(20.dp))
                SectionHeader(tr("Reflection", "Refleksja"), icon = Sprite.QUILL)
                PixelTextField(
                    page.reflection, { draft.page = page.copy(reflection = it) }, tr("How did it go? What will you carry on?", "Jak poszło? Co zostaje na dłużej?"), minLines = 3,
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
                )
            }
        }
        item("tasks") {
            PixelPanel(CardSide.fillMaxWidth()) {
                SectionHeader(tr("Upcoming tasks", "Nadchodzące zadania"), icon = Sprite.SCROLL)
                if (upcoming.isEmpty()) Text(
                    if (plannable.isEmpty()) tr("This month is over.", "Ten miesiąc już minął.") else tr("Nothing planned for the days ahead.", "Na kolejne dni nic nie ma w planach."),
                    Modifier.padding(top = 4.dp, bottom = 8.dp), color = Pixel.TextSoft,
                )
                upcoming.forEach { TaskRow(it, app, nav) }
                if (plannable.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    PixelButton(tr("Add a task", "Dodaj zadanie"), { adding = true }, Modifier.fillMaxWidth(), icon = Sprite.PLUS)
                }
                if (missed.isNotEmpty()) {
                    Spacer(Modifier.height(20.dp))
                    SectionHeader(tr("Left unfinished", "Niedokończone"), icon = Sprite.SKULL)
                    missed.forEach { TaskRow(it, app, nav) }
                }
            }
        }
    }
    if (adding && plannable.isNotEmpty()) AddTaskDialog(plannable, { adding = false }) { day, title ->
        app.writeInOrder { addTask(day, title) }
        adding = false
    }
}

// ---- text that is never lost ----

/** What the user is typing. Kept above the list, which drops items that scroll away. */
@Stable
private class MonthDraft(private val app: PlanerApp) {
    /** null until loaded. */
    var page by mutableStateOf<MonthPage?>(null)
    private var saved: MonthPage? = null

    /** Waits for writes of a screen that was just left, or its text would be read too early. */
    suspend fun load(month: Int) {
        if (page == null) page = writes.withLock { app.repo.monthPage(month).first() }.also { saved = it }
    }
    fun save() {
        val p = page ?: return
        if (p == saved) return
        saved = p
        app.writeInOrder { setMonthPage(p) }
    }
}

@Composable
private fun rememberDraft(month: Int, app: PlanerApp): MonthDraft {
    val draft = remember(month) { MonthDraft(app) }
    LaunchedEffect(draft) { draft.load(month) }
    LaunchedEffect(draft, draft.page) { delay(600); draft.save() }
    LifecycleStartEffect(draft) { onStopOrDispose { draft.save() } }
    return draft
}

// ---- parts ----

@Composable
private fun MonthCover(month: Int, nav: Nav) {
    Column {
        ScreenHeader("$PLAN_YEAR", nav::back)
        Box(CardSide.fillMaxWidth().height(192.dp).clip(Round.Card).border(1.dp, Pixel.Border, Round.Card)) {
            PixelScene(Scene.month(month), Modifier.fillMaxSize())
            // Dark enough for the name and the arrows even over snow.
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.35f to Pixel.Ink.copy(alpha = 0f), 0.7f to Pixel.Ink.copy(alpha = 0.8f), 1f to Pixel.Ink.copy(alpha = 0.95f))))
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                PixelIconButton(Sprite.LEFT, tr("Previous month", "Poprzedni miesiąc"), { nav.replace(Dest.Month(month - 1)) }, enabled = month > 1)
                Text(
                    monthName(month), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.displaySmall,
                    textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
                )
                PixelIconButton(Sprite.RIGHT, tr("Next month", "Następny miesiąc"), { nav.replace(Dest.Month(month + 1)) }, enabled = month < 12)
            }
        }
    }
}

/** The small marks under a day. */
private val OpenMark get() = Pixel.Warm
private val LearnedMark get() = Pixel.Light

private data class CellInfo(val score: Int?, val openTasks: Int, val learned: Boolean)

/** Without a panel around it: on a 360dp phone each day is then exactly 48dp wide. */
@Composable
private fun CalendarGrid(month: YearMonth, today: LocalDate, info: (LocalDate) -> CellInfo, onOpen: (LocalDate) -> Unit) {
    val height = 24.dp + 40.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.clearAndSetSemantics { }) {
            DayOfWeek.entries.forEach {
                Text(
                    weekdayText(it), Modifier.weight(1f).padding(vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium, color = Pixel.TextSoft, textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
                )
            }
        }
        calendarWeeks(month).forEach { week ->
            Row {
                week.forEach { d ->
                    if (d == null) Spacer(Modifier.weight(1f).height(height))
                    else DayCell(d, today, info(d), Modifier.weight(1f).height(height)) { onOpen(d) }
                }
            }
        }
    }
}

@Composable
private fun DayCell(day: LocalDate, today: LocalDate, info: CellInfo, modifier: Modifier, onClick: () -> Unit) {
    val isToday = day == today
    val spoken = buildList {
        add(dateText(day))
        if (isToday) add(tr("today", "dziś"))
        if (info.score != null) add(tr("score ${info.score}", "wynik ${info.score}")) else if (day <= today) add(tr("no score", "brak wyniku"))
        if (info.openTasks > 0) add(counted(info.openTasks, "open task", "otwarte zadanie", "otwarte zadania", "otwartych zadań"))
        if (info.learned) add(tr("learned something", "nauka zapisana"))
    }.joinToString()
    Box(
        // Together 48dp wide on a 360dp phone; the space between two days belongs to the target.
        modifier.clip(Round.Control).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = spoken }.padding(2.dp)
            .then(if (isToday) Modifier.border(2.dp, Pixel.Accent, Round.Control).padding(4.dp) else Modifier),
    ) {
        val bg = if (info.score != null) Pixel.score(info.score) else if (day > today) Pixel.Card else Pixel.Elevated
        val ink = if (info.score != null) Pixel.onScore(info.score) else if (day > today) Pixel.TextSoft else Pixel.Text
        Column(
            Modifier.fillMaxSize().background(bg, Round.Small).padding(top = if (isToday) 1.dp else 5.dp, bottom = if (isToday) 2.dp else 5.dp).clearAndSetSemantics { },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("${day.dayOfMonth}", style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1, softWrap = false)
            if (info.score != null) Text("${info.score}", style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1, softWrap = false)
            Spacer(Modifier.weight(1f))
            // On a dark pill, so the marks show on every score colour.
            if (info.openTasks > 0 || info.learned) Row(Modifier.background(Pixel.Ink, CircleShape).padding(horizontal = 6.dp, vertical = 2.dp), Arrangement.spacedBy(4.dp)) {
                if (info.openTasks > 0) Box(Modifier.size(5.dp).background(OpenMark))
                if (info.learned) Box(Modifier.size(5.dp).background(LearnedMark))
            }
        }
    }
}

@Composable
private fun SummaryPanel(now: MonthSummary, last: MonthSummary, lastName: String, nav: Nav) {
    fun colour(c: Change?) = when (c?.better) { true -> Pixel.scoreText(STREAK_SCORE); false -> Pixel.Warm; null -> Pixel.TextSoft }
    PixelPanel(CardSide.fillMaxWidth()) {
        SectionHeader(tr("Month summary", "Podsumowanie miesiąca"), icon = Sprite.CHART)
        val score = change(now.average, last.average, lastName) { counted(it, "point", "punkt", "punkty", "punktów") }
        PropertyRow(
            Sprite.SHIELD, tr("Average score", "Średni wynik"), now.average?.toString() ?: "--", hint = score?.text, hintColor = colour(score),
            valueHint = scoredText(now.scored),
        )
        PropertyRow(
            Sprite.CROWN, tr("Best day", "Najlepszy dzień"), now.best?.second?.toString() ?: "--", valueColor = if (now.best == null) Pixel.Text else Pixel.Pink,
            hint = now.best?.let { shortDate(it.first).capital() } ?: tr("No scored day yet", "Brak dni z wynikiem"), onClick = now.best?.let { { nav.open(Dest.Day(it.first)) } },
        )
        @Composable
        fun metric(icon: Sprite, label: String, m: Metric, lessIsBetter: Boolean = false, format: (Int) -> String) {
            val s = now.metrics[m]
            val c = change(s?.average, last.metrics[m]?.average, lastName, lessIsBetter, format)
            PropertyRow(
                icon, label, s?.let { format(it.average) + tr(" a day", " dziennie") } ?: "--", hint = c?.text, hintColor = colour(c),
                valueHint = s?.let { format(it.total).let { t -> tr("$t in all", "Razem $t") } },
            )
        }
        metric(Sprite.EYE, tr("Screen time", "Czas ekranu"), Metric.SCREEN_MIN, lessIsBetter = true, format = ::minutesText)
        metric(Sprite.TREE, tr("Outdoors", "Na dworze"), Metric.OUTDOOR_MIN, format = ::minutesText)
        metric(Sprite.POTION, tr("Water", "Woda"), Metric.WATER_ML, format = ::litresText)
        PropertyRow(
            Sprite.SWORD, tr("Workouts", "Treningi"), now.workouts?.toString() ?: "--", hint = last.workouts?.let { tr("$it in $lastName", "$it $lastName") },
            valueHint = now.metrics[Metric.WORKOUT_MIN]?.let { minutesText(it.total).let { t -> tr("$t in all", "Razem $t") } },
        )
        metric(Sprite.BOOT, tr("Steps", "Kroki"), Metric.STEPS, format = ::numberText)
        metric(Sprite.BED, tr("Sleep", "Sen"), Metric.SLEEP_MIN, format = ::minutesText)
        Text(tr("Averages count only days with a value.", "Średnie obejmują tylko dni z danymi."), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
    }
}

@Composable
private fun TaskRow(task: Task, app: PlanerApp, nav: Nav) {
    // A task planned for later is opened, not ticked off by a stray tap.
    if (task.day > LocalDate.now()) {
        Row(
            Modifier.fillMaxWidth().clip(Round.Small).heightIn(min = 48.dp).clickable(onClickLabel = tr("Open day", "Otwórz dzień"), role = Role.Button) { nav.open(Dest.Day(task.day)) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PixelIcon(Sprite.SCROLL, null, size = 20.dp)
            Text(task.title, Modifier.weight(1f).padding(horizontal = 12.dp))
            Text(shortDate(task.day), style = MaterialTheme.typography.labelMedium, color = Pixel.TextSoft, maxLines = 1)
        }
        return
    }
    PixelCheckRow(task.title, task.done, { done -> app.writeInOrder { updateTask(task.copy(done = done)) } }, trailing = {
        Box(
            Modifier.clip(Round.Small).heightIn(min = 48.dp).widthIn(min = 48.dp).clickable(onClickLabel = tr("Open day", "Otwórz dzień"), role = Role.Button) { nav.open(Dest.Day(task.day)) }.padding(start = 8.dp),
            Alignment.CenterEnd,
        ) { Text(shortDate(task.day), style = MaterialTheme.typography.labelMedium, color = Pixel.TextSoft, maxLines = 1) }
    })
}

@Composable
private fun AddTaskDialog(days: List<LocalDate>, onDismiss: () -> Unit, onAdd: (LocalDate, String) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf(days.first().toEpochDay()) }
    // Midnight may pass while the dialog is open.
    val day = days.firstOrNull { it.toEpochDay() == chosen } ?: days.first()
    PixelDialog(tr("New task", "Nowe zadanie"), onDismiss) {
        DialogBody {
            PixelTextField(title, { title = it }, tr("What must be done?", "Co jest do zrobienia?"), singleLine = false, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences))
            Text(dateText(day), color = Pixel.TextSoft)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(days, key = { it.toEpochDay() }) { d ->
                    val on = d == day
                    Column(
                        Modifier.width(48.dp).heightIn(min = 60.dp).clip(Round.Control).background(if (on) Pixel.Primary else Pixel.Elevated)
                            .border(1.dp, if (on) Pixel.Light else Pixel.Border, Round.Control)
                            .selectable(on, role = Role.RadioButton) { chosen = d.toEpochDay() }.semantics { contentDescription = dateText(d) },
                        Arrangement.Center, Alignment.CenterHorizontally,
                    ) {
                        Text(weekdayText(d.dayOfWeek), Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.labelSmall, color = if (on) Pixel.Text else Pixel.TextSoft, maxLines = 1)
                        Text("${d.dayOfMonth}", Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            PixelButton(tr("Add", "Dodaj"), { onAdd(day, title.trim()) }, Modifier.fillMaxWidth(), enabled = title.isNotBlank())
            PixelButton(tr("Cancel", "Anuluj"), onDismiss, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
        }
    }
}
