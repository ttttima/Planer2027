package com.tima.planer2027.ui.journal

import com.tima.planer2027.data.JournalEntry
import com.tima.planer2027.data.PLAN_YEAR
import com.tima.planer2027.ui.dateText
import com.tima.planer2027.ui.monthName
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

data class MonthSection(val month: YearMonth, val entries: List<JournalEntry>) {
    val title get() = monthName(month.monthValue) + if (month.year == PLAN_YEAR) "" else " ${month.year}"
}

/** Newest first. */
fun sections(entries: List<JournalEntry>): List<MonthSection> =
    entries.sortedByDescending { it.date }.groupBy { YearMonth.from(it.date) }.map { (m, e) -> MonthSection(m, e) }

/** Looks in both texts and the written-out date, so "march" works too. Polish dates say "marca": the bare month name makes "marzec" work. */
fun search(entries: List<JournalEntry>, query: String): List<JournalEntry> {
    val q = query.trim()
    return if (q.isEmpty()) entries else entries.filter { e -> listOf(e.learned, e.note, dateText(e.date), monthName(e.date.monthValue)).any { it.contains(q, ignoreCase = true) } }
}

/** Where [query] stands in [text], without overlaps. */
fun matches(text: String, query: String): List<IntRange> {
    val q = query.trim()
    if (q.isEmpty()) return emptyList()
    return generateSequence(text.indexOf(q, 0, true)) { text.indexOf(q, it + q.length, true) }.takeWhile { it >= 0 }.map { it until it + q.length }.toList()
}

/** Days in a row with something learned. Today may still be missing without breaking it. */
fun learningStreak(entries: List<JournalEntry>, today: LocalDate): Int {
    val days = entries.filter { it.learned.isNotBlank() }.map { it.date }.toSet()
    val last = if (today in days) today else today.minusDays(1)
    return generateSequence(last) { it.minusDays(1) }.takeWhile { it in days }.count()
}

data class Memory(val entry: JournalEntry, val monthAgo: Boolean)

/** An entry from about a month ago, else one pick per day from older ones, else nothing. */
fun memoryOf(entries: List<JournalEntry>, today: LocalDate): Memory? {
    val learned = entries.filter { it.learned.isNotBlank() }
    val target = today.minusMonths(1)
    fun off(e: JournalEntry) = abs(ChronoUnit.DAYS.between(target, e.date))
    learned.filter { off(it) <= 3 }.minByOrNull(::off)?.let { return Memory(it, true) }
    val old = learned.filter { it.date <= today.minusDays(7) }.sortedBy { it.date }
    if (old.size < 5) return null
    return Memory(old[Math.floorMod(today.toEpochDay(), old.size.toLong()).toInt()], false)
}

/** Never lose what was written meanwhile, e.g. by replying to the notification. */
fun mergeLearned(existing: String, draft: String): String = when {
    existing.isBlank() -> draft.trim()
    draft.isBlank() || existing.trim() == draft.trim() -> existing
    else -> existing.trimEnd() + "\n" + draft.trim()
}
