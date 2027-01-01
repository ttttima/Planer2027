package com.tima.planer2027.ui.journal

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tima.planer2027.Words
import com.tima.planer2027.data.JournalEntry
import com.tima.planer2027.data.PLAN_YEAR
import com.tima.planer2027.forms
import com.tima.planer2027.planer
import com.tima.planer2027.tr
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.Nav
import com.tima.planer2027.ui.dateText
import com.tima.planer2027.ui.pixel.Lavender
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelButton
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
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Everything learned, newest first. */
@Composable
fun JournalScreen(nav: Nav) {
    val app = LocalContext.current.planer
    val focus = LocalFocusManager.current
    val today = rememberToday()
    val loaded by remember { app.repo.journal() }.collectAsStateWithLifecycle(null)
    var query by rememberSaveable { mutableStateOf("") }
    var draft by rememberSaveable { mutableStateOf("") }
    // A draft begun before midnight still belongs to the day it was begun.
    var draftDay by rememberSaveable { mutableStateOf<Long?>(null) }
    val promptDay = draftDay?.let(LocalDate::ofEpochDay) ?: today

    // Nothing before the first data: a shorter list would forget where the user had scrolled to.
    val entries = loaded ?: return
    val searching = query.isNotBlank()
    val groups = remember(entries, query, Words.lang) { sections(search(entries, query)) }
    val memory = remember(entries, today) { memoryOf(entries, today) }
    val streak = remember(entries, today) { learningStreak(entries, today) }

    val list = rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(start = Side, end = Side, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("title") { ScreenHeader(tr("Journal", "Dziennik"), null) }

        if (!searching && (draft.isNotBlank() || entries.none { it.date == promptDay && it.learned.isNotBlank() })) item("prompt") {
            PixelPanel(Modifier.fillMaxWidth(), accent = Pixel.Primary) {
                SectionHeader(
                    if (promptDay == today) tr("What did you learn today?", "Co nowego dziś wiesz?")
                    else tr("What did you learn on ${dateText(promptDay)}?", "${dateText(promptDay)}: co nowego wiesz?"),
                    icon = Sprite.QUILL,
                )
                Spacer(Modifier.height(12.dp))
                PixelTextField(
                    draft, { draft = it; draftDay = if (it.isBlank()) null else draftDay ?: today.toEpochDay() }, tr("One thing worth keeping", "Coś wartego zapamiętania"),
                    minLines = 3, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                Spacer(Modifier.height(12.dp))
                PixelButton(
                    tr("Write it down", "Zapisz"),
                    {
                        val text = draft
                        draft = ""; draftDay = null
                        focus.clearFocus()
                        app.scope.launch { app.repo.setLearned(promptDay, mergeLearned(app.repo.dayNow(promptDay).learned, text)) }
                    },
                    Modifier.fillMaxWidth(), enabled = draft.isNotBlank(),
                )
            }
        }

        if (entries.isEmpty()) {
            item("empty") { 
                Empty(
                    tr("Your journal is empty", "Twój dziennik jest pusty"),
                    tr(
                        "Keep one thing you learned each day. Written here or in the day results, it stays in your journal.",
                        "Zapisuj codziennie jedną nową rzecz. Wpisana tutaj lub w wynikach dnia, zostanie w dzienniku.",
                    ),
                ) {
                    PixelScene(Scene.HORIZON, Modifier.fillMaxWidth().height(148.dp).clip(Round.Card))
                }
             }
            return@LazyColumn
        }

        item("counts") {
            val learned = entries.count { it.learned.isNotBlank() }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(bottom = 8.dp)) {
                Count("$learned", tr(if (learned == 1) "day with a lesson" else "days with a lesson", forms(learned, "dzień z nauką", "dni z nauką", "dni z nauką")), Sprite.BOOK, Modifier.weight(1f))
                Box(Modifier.padding(horizontal = 16.dp).width(1.dp).fillMaxHeight().background(Pixel.Border))
                Count("$streak", tr(if (streak == 1) "day in a row" else "days in a row", forms(streak, "dzień z rzędu", "dni z rzędu", "dni z rzędu")), Sprite.FLAME, Modifier.weight(1f))
            }
        }
        item("search") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelTextField(
                    query, { query = it }, tr("Search your journal", "Szukaj w dzienniku"), Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                )
                if (query.isNotEmpty()) PixelIconButton(Sprite.CROSS, tr("Clear search", "Wyczyść wyszukiwanie"), { query = "" })
            }
        }
        if (searching) {
            val n = groups.sumOf { it.entries.size }
            if (n == 0) item("none") {
                val q = query.trim()
                Empty(tr("No matches", "Nic nie znaleziono"), tr("Nothing in your journal matches \"$q\".", "W dzienniku nie ma nic dla „$q”.")) {
                    PixelIcon(Sprite.BOOK, null, size = 48.dp)
                }
            }
            else item("found") { Text(tr(if (n == 1) "1 day found" else "$n days found", "Znaleziono $n ${forms(n, "dzień", "dni", "dni")}"), color = Pixel.TextSoft, style = MaterialTheme.typography.bodyMedium) }
        } else if (memory != null) item("memory") {
            val e = memory.entry
            PixelPanel(Modifier.fillMaxWidth(), onClick = { nav.open(destOf(e.date)) }) {
                SectionHeader(tr("A memory", "Wspomnienie"), icon = Sprite.HOURGLASS)
                val date = fullDate(e.date)
                val age = if (memory.monthAgo) tr("About a month ago, $date", "Około miesiąca temu, ${date.replaceFirstChar { it.lowercase() }}") else date
                Text(age, color = Pixel.TextSoft, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Text(e.learned.trim(), style = reading(), maxLines = 6, overflow = TextOverflow.Ellipsis)
            }
        }

        groups.forEach { group ->
            stickyHeader(monthKey(group)) {
                MonthHeader(group, list)
            }
            items(group.entries, key = { it.date.toEpochDay() }) { EntryCard(it, query) { nav.open(destOf(it.date)) } }
        }
    }
}

private val Side = 16.dp
private fun monthKey(group: MonthSection) = "month ${group.month}"

/** Comfortable lines for the texts people come here to read. */
@Composable
private fun reading() = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp)

/** Gets a surface only while entries scroll under it, so that it does not cut a strip out of the backdrop. */
@Composable
private fun MonthHeader(group: MonthSection, list: LazyListState) {
    val key = monthKey(group)
    val stuck by remember(list, key) { derivedStateOf { list.layoutInfo.visibleItemsInfo.any { it.key == key && it.offset <= 0 } && list.canScrollBackward } }
    val fill by animateColorAsState(if (stuck) Pixel.BackgroundSoft else Pixel.BackgroundSoft.copy(alpha = 0f), tween(150), label = "month")
    val line by animateColorAsState(if (stuck) Pixel.Border else Pixel.Border.copy(alpha = 0f), tween(150), label = "line")
    Row(
        Modifier.fillMaxWidth().drawBehind {
            val out = Side.toPx(); val wide = size.width + 2 * out
            drawRect(fill, Offset(-out, 0f), Size(wide, size.height))
            drawRect(line, Offset(-out, size.height - 1.dp.toPx()), Size(wide, 1.dp.toPx()))
        }.heightIn(min = 48.dp).padding(vertical = 8.dp).semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(group.title, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.width(12.dp))
        Text(group.entries.size.let { n -> tr(if (n == 1) "1 day" else "$n days", "$n ${forms(n, "dzień", "dni", "dni")}") }, style = MaterialTheme.typography.labelMedium, color = Pixel.TextSoft)
    }
}

/** Day pages cover only the planner's year; the results screen takes any day. */
private fun destOf(d: LocalDate) = if (d.year == PLAN_YEAR) Dest.Day(d) else Dest.Results(d)

private fun fullDate(d: LocalDate) = dateText(d) + if (d.year == PLAN_YEAR) "" else " ${d.year}"

@Composable
private fun EntryCard(entry: JournalEntry, query: String, onOpen: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    var learnedCut by remember(entry.learned) { mutableStateOf(false) }
    var noteCut by remember(entry.note) { mutableStateOf(false) }
    // A match must not hide below the fold.
    val full = open || query.isNotBlank()
    PixelPanel(Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(marked(fullDate(entry.date), query), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = Pixel.TextSoft)
            Spacer(Modifier.width(12.dp))
            ScoreBadge(entry.score)
        }
        if (entry.learned.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Clipped(entry.learned, query, if (full) Int.MAX_VALUE else 5, reading(), Pixel.Text) { if (!full) learnedCut = it }
        }
        if (entry.note.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(tr("Note", "Notatka"), style = MaterialTheme.typography.labelMedium, color = Lavender)
            Spacer(Modifier.height(2.dp))
            Clipped(entry.note, query, if (full) Int.MAX_VALUE else 3, MaterialTheme.typography.bodyMedium, Pixel.TextSoft) { if (!full) noteCut = it }
        }
        if (query.isBlank() && (learnedCut || noteCut || open)) {
            Box(Modifier.heightIn(min = 48.dp).widthIn(min = 96.dp).clip(Round.Small).clickable(role = Role.Button) { open = !open }, Alignment.CenterStart) {
                Text(if (open) tr("Show less", "Pokaż mniej") else tr("Show more", "Pokaż więcej"), style = MaterialTheme.typography.labelLarge, color = Lavender)
            }
        }
    }
}

@Composable
private fun Clipped(text: String, query: String, lines: Int, style: TextStyle, color: Color, onCut: (Boolean) -> Unit) =
    Text(marked(text.trim(), query), style = style, color = color, maxLines = lines, overflow = TextOverflow.Ellipsis, onTextLayout = { onCut(it.hasVisualOverflow) })

@Composable
private fun marked(text: String, query: String) = remember(text, query) {
    buildAnnotatedString {
        append(text)
        matches(text, query).forEach { addStyle(SpanStyle(color = Pixel.Text, background = Pixel.Primary), it.first, it.last + 1) }
    }
}

@Composable
private fun ScoreBadge(score: Int?) {
    Box(
        Modifier.widthIn(min = 40.dp).background(Pixel.Elevated, Round.Small).padding(horizontal = 10.dp, vertical = 4.dp)
            .clearAndSetSemantics { contentDescription = if (score == null) tr("No score", "Brak wyniku") else tr("Score $score", "Wynik $score") },
        Alignment.Center,
    ) { Text(score?.toString() ?: "--", style = MaterialTheme.typography.titleSmall, color = Pixel.scoreText(score)) }
}

@Composable
private fun Count(value: String, label: String, icon: Sprite, modifier: Modifier) = Column(modifier.semantics(mergeDescendants = true) {}) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(value, style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.width(10.dp))
        PixelIcon(icon, null, size = 20.dp)
    }
    Text(label, style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
}

@Composable
private fun Empty(title: String, text: String, picture: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    picture()
    Spacer(Modifier.height(20.dp))
    Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Spacer(Modifier.height(8.dp))
    Text(text, Modifier.widthIn(max = 420.dp).padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyMedium, color = Pixel.TextSoft, textAlign = TextAlign.Center)
}
