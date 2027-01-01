package com.tima.planer2027.ui.journal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tima.planer2027.data.JournalEntry
import com.tima.planer2027.data.PLAN_YEAR
import com.tima.planer2027.planer
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.Nav
import com.tima.planer2027.ui.dateText
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelIcon
import com.tima.planer2027.ui.pixel.PixelIconButton
import com.tima.planer2027.ui.pixel.PixelPanel
import com.tima.planer2027.ui.pixel.PixelTextField
import com.tima.planer2027.ui.pixel.ScreenHeader
import com.tima.planer2027.ui.pixel.SectionHeader
import com.tima.planer2027.ui.pixel.Sprite
import kotlinx.coroutines.launch
import java.time.LocalDate

/** "Grimoire": everything learned, newest first. */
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
    val groups = remember(entries, query) { sections(search(entries, query)) }
    val memory = remember(entries, today) { memoryOf(entries, today) }
    val streak = remember(entries, today) { learningStreak(entries, today) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("title") { ScreenHeader("Grimoire", null) }

        if (!searching && (draft.isNotBlank() || entries.none { it.date == promptDay && it.learned.isNotBlank() })) item("prompt") {
            PixelPanel(Modifier.fillMaxWidth(), accent = Pixel.Primary) {
                SectionHeader(if (promptDay == today) "What did you learn today?" else "What did you learn on ${dateText(promptDay)}?", icon = Sprite.QUILL)
                Spacer(Modifier.height(8.dp))
                PixelTextField(
                    draft, { draft = it; draftDay = if (it.isBlank()) null else draftDay ?: today.toEpochDay() }, "One thing worth keeping",
                    minLines = 3, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                Spacer(Modifier.height(8.dp))
                PixelButton(
                    "Write it down",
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
            item("empty") { Empty(Sprite.BOOK, "An unwritten book", "Each day you can keep one thing you learned. Written here or at the day results, it stays in this book.") }
            return@LazyColumn
        }

        item("counts") {
            val learned = entries.count { it.learned.isNotBlank() }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                Count("$learned", if (learned == 1) "day with a lesson" else "days with a lesson", Sprite.SCROLL, Modifier.weight(1f))
                Count("$streak", if (streak == 1) "day in a row" else "days in a row", Sprite.FLAME, Modifier.weight(1f))
            }
        }
        item("search") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelTextField(
                    query, { query = it }, "Search the book", Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                )
                if (query.isNotEmpty()) PixelIconButton(Sprite.CROSS, "Clear search", { query = "" })
            }
        }
        if (searching) {
            val n = groups.sumOf { it.entries.size }
            if (n == 0) item("none") { Empty(Sprite.RAVEN, "No such spell", "Nothing in the book matches \"${query.trim()}\".") }
            else item("found") { Text(if (n == 1) "1 day found" else "$n days found", color = Pixel.TextSoft, style = MaterialTheme.typography.bodyMedium) }
        } else if (memory != null) item("memory") {
            val e = memory.entry
            PixelPanel(Modifier.fillMaxWidth(), accent = Pixel.Accent, onClick = { nav.open(destOf(e.date)) }) {
                SectionHeader("A memory", icon = Sprite.CANDLE)
                Text((if (memory.monthAgo) "About a month ago, " else "") + fullDate(e.date), color = Pixel.TextSoft, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(4.dp))
                Text(e.learned.trim(), style = MaterialTheme.typography.bodyLarge, maxLines = 6, overflow = TextOverflow.Ellipsis)
            }
        }

        groups.forEach { group ->
            stickyHeader("month ${group.month}") {
                Row(Modifier.fillMaxWidth().background(Pixel.Background).padding(vertical = 6.dp).semantics(mergeDescendants = true) { heading() }, verticalAlignment = Alignment.CenterVertically) {
                    Text(group.title, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, color = Pixel.Light)
                    Text(if (group.entries.size == 1) "1 day" else "${group.entries.size} days", style = MaterialTheme.typography.labelMedium, color = Pixel.TextSoft)
                }
            }
            items(group.entries, key = { it.date.toEpochDay() }) { EntryCard(it, query) { nav.open(destOf(it.date)) } }
        }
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
            Text(marked(fullDate(entry.date), query), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Pixel.Light)
            Spacer(Modifier.width(8.dp))
            ScoreBadge(entry.score)
        }
        if (entry.learned.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Clipped(entry.learned, query, if (full) Int.MAX_VALUE else 5, MaterialTheme.typography.bodyLarge, Pixel.Text) { if (!full) learnedCut = it }
        }
        if (entry.note.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text("Note", style = MaterialTheme.typography.labelMedium, color = Pixel.TextSoft)
            Clipped(entry.note, query, if (full) Int.MAX_VALUE else 3, MaterialTheme.typography.bodyMedium, Pixel.TextSoft) { if (!full) noteCut = it }
        }
        if (query.isBlank() && (learnedCut || noteCut || open)) {
            Box(Modifier.heightIn(min = 48.dp).widthIn(min = 96.dp).clickable(role = Role.Button) { open = !open }, Alignment.CenterStart) {
                Text(if (open) "Show less" else "Show more", style = MaterialTheme.typography.labelLarge, color = Pixel.Accent)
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
        matches(text, query).forEach { addStyle(SpanStyle(color = Pixel.Ink, background = Pixel.Accent), it.first, it.last + 1) }
    }
}

@Composable
private fun ScoreBadge(score: Int?) {
    Box(
        Modifier.widthIn(min = 40.dp).background(Pixel.Elevated).border(Pixel.Unit, if (score == null) Pixel.Border else Pixel.score(score)).padding(horizontal = 8.dp, vertical = 4.dp)
            .clearAndSetSemantics { contentDescription = if (score == null) "No score" else "Score $score" },
        Alignment.Center,
    ) { Text(score?.toString() ?: "--", style = MaterialTheme.typography.titleSmall, color = if (score == null) Pixel.TextSoft else Pixel.Text) }
}

@Composable
private fun Count(value: String, label: String, icon: Sprite, modifier: Modifier) = PixelPanel(modifier.semantics(mergeDescendants = true) {}) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PixelIcon(icon, null, size = 24.dp)
        Spacer(Modifier.width(8.dp))
        Text(value, style = MaterialTheme.typography.titleLarge)
    }
    Text(label, style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
}

@Composable
private fun Empty(icon: Sprite, title: String, text: String) = Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    PixelIcon(icon, null, size = 64.dp)
    Spacer(Modifier.height(12.dp))
    Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Spacer(Modifier.height(4.dp))
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Pixel.TextSoft, textAlign = TextAlign.Center)
}
