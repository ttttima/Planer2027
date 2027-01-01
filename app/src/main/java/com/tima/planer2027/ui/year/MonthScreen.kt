package com.tima.planer2027.ui.year

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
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
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.MonthPage
import com.tima.planer2027.data.PLAN_YEAR
import com.tima.planer2027.data.Scoring
import com.tima.planer2027.data.Task
import com.tima.planer2027.ui.pixel.PixelIcon
import com.tima.planer2027.planer
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.Nav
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
import com.tima.planer2027.ui.pixel.PixelIconButton
import com.tima.planer2027.ui.pixel.PixelPanel
import com.tima.planer2027.ui.pixel.PixelScene
import com.tima.planer2027.ui.pixel.PixelTextField
import com.tima.planer2027.ui.pixel.Scene
import com.tima.planer2027.ui.pixel.ScreenHeader
import com.tima.planer2027.ui.pixel.SectionHeader
import com.tima.planer2027.ui.pixel.Sprite
import com.tima.planer2027.ui.shortDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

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
    val (upcoming, missed) = remember(days, today) { openQuests(ym, days, today) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val plannable = remember(ym, today) { plannableDays(ym, today) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("cover") { MonthCover(month, nav) }
        item("calendar") {
            Column {
                CalendarGrid(ym, today, { d ->
                    val day = days[d]
                    CellInfo(scores[d], day?.tasks?.count { !it.done } ?: 0, !day?.learned.isNullOrBlank())
                }, { nav.open(Dest.Day(it)) })
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Swatch(Pixel.Warm, "open quests")
                    Swatch(Pixel.Royal, "learned")
                }
            }
        }
        item("summary") { SummaryPanel(now, last, monthName(before.monthValue), nav) }
        item("goals") { GoalsPanel("Month goals", month, goals, "No goals for ${monthName(month)} yet.") }
        item("pages") {
            PixelPanel(Modifier.fillMaxWidth()) {
                SectionHeader("Intention", icon = Sprite.CANDLE)
                PixelTextField(
                    page.intention, { draft.page = page.copy(intention = it) }, "What is this month for?", minLines = 3,
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
                )
                Spacer(Modifier.height(12.dp))
                SectionHeader("Reflection", icon = Sprite.QUILL)
                PixelTextField(
                    page.reflection, { draft.page = page.copy(reflection = it) }, "How did it go? What will you carry on?", minLines = 3,
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
                )
            }
        }
        item("quests") {
            PixelPanel(Modifier.fillMaxWidth()) {
                SectionHeader("Upcoming quests", icon = Sprite.SCROLL)
                if (upcoming.isEmpty()) Text(
                    if (plannable.isEmpty()) "This month is over." else "Nothing planned for the days ahead.",
                    Modifier.padding(vertical = 8.dp), color = Pixel.TextSoft,
                )
                upcoming.forEach { QuestRow(it, app, nav) }
                if (plannable.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    PixelButton("Add a quest", { adding = true }, Modifier.fillMaxWidth(), icon = Sprite.PLUS)
                }
                if (missed.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    SectionHeader("Left unfinished", icon = Sprite.SKULL)
                    missed.forEach { QuestRow(it, app, nav) }
                }
            }
        }
    }
    if (adding && plannable.isNotEmpty()) AddQuestDialog(plannable, { adding = false }) { day, title ->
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
        Box(Modifier.fillMaxWidth().height(160.dp).border(Pixel.Unit, Pixel.Primary).padding(Pixel.Unit)) {
            PixelScene(Scene.month(month), Modifier.fillMaxSize())
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Pixel.Ink.copy(alpha = 0.75f)), verticalAlignment = Alignment.CenterVertically) {
                PixelIconButton(Sprite.LEFT, "Previous month", { nav.replace(Dest.Month(month - 1)) }, enabled = month > 1)
                Text(
                    monthName(month), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.displaySmall,
                    textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
                )
                PixelIconButton(Sprite.RIGHT, "Next month", { nav.replace(Dest.Month(month + 1)) }, enabled = month < 12)
            }
        }
    }
}

private data class CellInfo(val score: Int?, val openQuests: Int, val learned: Boolean)

/** Without a panel around it: on a 360dp phone each day is then exactly 48dp wide. */
@Composable
private fun CalendarGrid(month: YearMonth, today: LocalDate, info: (LocalDate) -> CellInfo, onOpen: (LocalDate) -> Unit) {
    val height = 20.dp + 38.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.clearAndSetSemantics { }) {
            DayOfWeek.entries.forEach {
                Text(
                    it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), Modifier.weight(1f).padding(vertical = 4.dp),
                    style = MaterialTheme.typography.labelSmall, color = Pixel.TextSoft, textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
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
    val spoken = buildList {
        add(dateText(day))
        if (day == today) add("today")
        if (info.score != null) add("score ${info.score}") else if (day <= today) add("no score")
        if (info.openQuests > 0) add(counted(info.openQuests, "open quest"))
        if (info.learned) add("learned something")
    }.joinToString()
    Box(
        modifier.clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = spoken }.padding(1.dp)
            .then(if (day == today) Modifier.border(Pixel.Unit, Pixel.Text) else Modifier).padding(if (day == today) 4.dp else 1.dp),
    ) {
        val bg = if (info.score != null) Pixel.score(info.score) else if (day > today) Pixel.Card else Pixel.Elevated
        val ink = if (info.score != null) onScore(info.score) else if (day > today) Pixel.TextSoft else Pixel.Text
        Column(Modifier.fillMaxSize().background(bg).clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${day.dayOfMonth}", style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1)
            if (info.score != null) Text("${info.score}", style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1, softWrap = false)
            Spacer(Modifier.weight(1f))
            // On a dark strip, so the marks show on every score colour.
            if (info.openQuests > 0 || info.learned) Row(Modifier.fillMaxWidth().background(Pixel.Ink).padding(2.dp), Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                if (info.openQuests > 0) Box(Modifier.size(6.dp).background(Pixel.Warm))
                if (info.learned) Box(Modifier.size(6.dp).background(Pixel.Royal))
            }
        }
    }
}

@Composable
private fun SummaryPanel(now: MonthSummary, last: MonthSummary, lastName: String, nav: Nav) {
    fun colour(c: Change?) = when (c?.better) { true -> Pixel.Pink; false -> Pixel.Warm; null -> Pixel.TextSoft }
    PixelPanel(Modifier.fillMaxWidth()) {
        SectionHeader("Month summary", icon = Sprite.CHART)
        val score = change(now.average, last.average, lastName) { counted(it, "point") }
        PropertyRow(
            Sprite.SHIELD, "Average score", now.average?.toString() ?: "--", hint = score?.text, hintColor = colour(score),
            valueHint = "${counted(now.scored, "day")} scored",
        )
        PropertyRow(
            Sprite.CROWN, "Best day", now.best?.second?.toString() ?: "--", valueColor = if (now.best == null) Pixel.Text else Pixel.Accent,
            hint = now.best?.let { shortDate(it.first) } ?: "No scored day yet", onClick = now.best?.let { { nav.open(Dest.Day(it.first)) } },
        )
        @Composable
        fun metric(icon: Sprite, label: String, m: Metric, lessIsBetter: Boolean = false, format: (Int) -> String) {
            val s = now.metrics[m]
            val c = change(s?.average, last.metrics[m]?.average, lastName, lessIsBetter, format)
            PropertyRow(
                icon, label, s?.let { "${format(it.average)} a day" } ?: "--", hint = c?.text, hintColor = colour(c),
                valueHint = s?.let { "${format(it.total)} in all" },
            )
        }
        metric(Sprite.EYE, "Screen time", Metric.SCREEN_MIN, lessIsBetter = true, format = ::minutesText)
        metric(Sprite.TREE, "Outdoors", Metric.OUTDOOR_MIN, format = ::minutesText)
        metric(Sprite.POTION, "Water", Metric.WATER_ML, format = ::litresText)
        PropertyRow(
            Sprite.SWORD, "Workouts", now.workouts?.toString() ?: "--", hint = last.workouts?.let { "$it in $lastName" },
            valueHint = now.metrics[Metric.WORKOUT_MIN]?.let { "${minutesText(it.total)} in all" },
        )
        metric(Sprite.BOOT, "Steps", Metric.STEPS, format = ::numberText)
        metric(Sprite.BED, "Sleep", Metric.SLEEP_MIN, format = ::minutesText)
        Text("Averages count only days with a value.", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
    }
}

@Composable
private fun QuestRow(task: Task, app: PlanerApp, nav: Nav) {
    // A quest planned for later is opened, not ticked off by a stray tap.
    if (task.day > LocalDate.now()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Open day", role = Role.Button) { nav.open(Dest.Day(task.day)) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PixelIcon(Sprite.SCROLL, null, size = 24.dp)
            Text(task.title, Modifier.weight(1f).padding(horizontal = 12.dp))
            Text(shortDate(task.day), style = MaterialTheme.typography.labelMedium, color = Pixel.Light, maxLines = 1)
        }
        return
    }
    PixelCheckRow(task.title, task.done, { done -> app.writeInOrder { updateTask(task.copy(done = done)) } }, trailing = {
        Box(
            Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clickable(onClickLabel = "Open day", role = Role.Button) { nav.open(Dest.Day(task.day)) }.padding(start = 8.dp),
            Alignment.CenterEnd,
        ) { Text(shortDate(task.day), style = MaterialTheme.typography.labelMedium, color = Pixel.Light, maxLines = 1) }
    })
}

@Composable
private fun AddQuestDialog(days: List<LocalDate>, onDismiss: () -> Unit, onAdd: (LocalDate, String) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf(days.first().toEpochDay()) }
    // Midnight may pass while the dialog is open.
    val day = days.firstOrNull { it.toEpochDay() == chosen } ?: days.first()
    PixelDialog("New quest", onDismiss) {
        DialogBody {
            PixelTextField(title, { title = it }, "What must be done?", singleLine = false, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences))
            Text(dateText(day), color = Pixel.Light)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(days, key = { it.toEpochDay() }) { d ->
                    val on = d == day
                    Column(
                        Modifier.width(48.dp).heightIn(min = 56.dp).background(if (on) Pixel.Primary else Pixel.Elevated).border(Pixel.Unit, if (on) Pixel.Accent else Pixel.Border)
                            .selectable(on, role = Role.RadioButton) { chosen = d.toEpochDay() }.semantics { contentDescription = dateText(d) },
                        Arrangement.Center, Alignment.CenterHorizontally,
                    ) {
                        val ink = if (on) Pixel.Ink else Pixel.Text
                        Text(d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1)
                        Text("${d.dayOfMonth}", Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.titleSmall, color = ink)
                    }
                }
            }
            PixelButton("Add", { onAdd(day, title.trim()) }, Modifier.fillMaxWidth(), enabled = title.isNotBlank())
            PixelButton("Cancel", onDismiss, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
        }
    }
}
