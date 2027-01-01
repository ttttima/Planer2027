package com.tima.planer2027.ui.year

import com.tima.planer2027.Words
import com.tima.planer2027.data.DayData
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.PLAN_YEAR
import com.tima.planer2027.data.Task
import com.tima.planer2027.data.YEAR_END
import com.tima.planer2027.data.YEAR_START
import com.tima.planer2027.forms
import com.tima.planer2027.tr
import com.tima.planer2027.ui.monthName
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** A day with at least this score keeps the streak. */
internal const val STREAK_SCORE = 65

internal data class Streaks(val current: Int, val longest: Int)

/** Today is still running: until it is good enough it neither adds to the current streak nor breaks it. */
internal fun streaks(scores: Map<LocalDate, Int>, today: LocalDate): Streaks {
    fun good(d: LocalDate) = (scores[d] ?: -1) >= STREAK_SCORE
    var longest = 0
    var run = 0
    var previous: LocalDate? = null
    scores.keys.filter { it <= today && good(it) }.sorted().forEach { d ->
        run = if (previous?.plusDays(1) == d) run + 1 else 1
        previous = d
        longest = maxOf(longest, run)
    }
    var current = 0
    var d = if (good(today)) today else today.minusDays(1)
    while (good(d)) { current++; d = d.minusDays(1) }
    return Streaks(current, longest)
}

internal fun averageScore(scores: Collection<Int>): Int? = if (scores.isEmpty()) null else scores.average().roundToInt()

/** The first of the best days. */
internal fun bestDay(scores: Map<LocalDate, Int>): Pair<LocalDate, Int>? =
    scores.entries.minWithOrNull(compareBy({ -it.value }, { it.key }))?.toPair()

internal data class MonthCard(val month: Int, val average: Int?, val scored: Int)

internal data class YearOverview(
    /** Without days after today: those can be planned but have no result yet. */
    val scores: Map<LocalDate, Int>,
    val average: Int?, val best: Pair<LocalDate, Int>?, val streaks: Streaks, val months: List<MonthCard>,
)

internal fun yearOverview(all: Map<LocalDate, Int>, today: LocalDate): YearOverview {
    val scores = all.filterKeys { it.year == PLAN_YEAR && it <= today }
    val byMonth = scores.entries.groupBy { it.key.monthValue }
    return YearOverview(
        scores, averageScore(finished(scores, today).values), bestDay(scores), streaks(scores, today),
        (1..12).map { m -> byMonth[m].orEmpty().associate { it.toPair() }.let { MonthCard(m, averageScore(finished(it, today).values), it.size) } },
    )
}

/** Without today, which is still running and would pull an average down; today alone if there is nothing else. */
private fun <T> finished(days: Map<LocalDate, T>, today: LocalDate): Map<LocalDate, T> = days.filterKeys { it < today }.ifEmpty { days }

/** How many days of the year have begun, 0..365. */
internal fun daysBegun(today: LocalDate): Int =
    (ChronoUnit.DAYS.between(YEAR_START, today) + 1).coerceIn(0, YEAR_START.lengthOfYear().toLong()).toInt()

internal fun yearProgressText(today: LocalDate): String = when {
    today < YEAR_START -> ChronoUnit.DAYS.between(today, YEAR_START).toInt().let { tr("Begins in ", "Zaczyna się za ") + daysText(it) }
    today > YEAR_END -> tr("The year is complete", "Rok zakończony")
    else -> tr("Day ${daysBegun(today)} of ${YEAR_START.lengthOfYear()}", "Dzień ${daysBegun(today)} z ${YEAR_START.lengthOfYear()}")
}

/**
 * Twelve small calendars of square cells, [columns] side by side, in whole pixels so the squares stay crisp.
 * [gutter] is the least space between two of them, [label] the height of a month's name, [between] the space between two rows.
 */
internal class YearGrid(private val width: Int, val columns: Int, gutter: Int, private val label: Int, between: Int) {
    /** From one cell to the next, with the gap. */
    val pitch = ((width - gutter * (columns - 1)) / columns / 7).coerceAtLeast(2)
    val gap = (pitch / 6).coerceAtLeast(1)
    val cell = pitch - gap
    val monthWidth = 7 * pitch - gap
    private val weeks = (1..12).map { calendarWeeks(YearMonth.of(PLAN_YEAR, it)).size }
    /** A row is as high as its longest month. */
    private val tops = weeks.chunked(columns).runningFold(0) { y, row -> y + label + row.max() * pitch - gap + between }
    val height = tops.last() - between

    fun left(month: Int) = (month - 1) % columns * (width - monthWidth) / (columns - 1)
    /** The top of its name; the cells begin [label] lower. */
    fun top(month: Int) = tops[(month - 1) / columns]
    fun monthHeight(month: Int) = label + weeks[month - 1] * pitch - gap

    private fun lead(month: Int) = LocalDate.of(PLAN_YEAR, month, 1).dayOfWeek.value - 1
    fun x(day: LocalDate) = left(day.monthValue) + (day.dayOfWeek.value - 1) * pitch
    fun y(day: LocalDate) = top(day.monthValue) + label + (lead(day.monthValue) + day.dayOfMonth - 1) / 7 * pitch

    /** The day whose cell is nearest to a touch. */
    fun day(x: Float, y: Float): LocalDate {
        val row = (tops.dropLast(1).indexOfLast { it <= y }).coerceAtLeast(0)
        val column = (0 until columns).minBy { abs(left(it + 1) + monthWidth / 2f - x) }
        val month = YearMonth.of(PLAN_YEAR, row * columns + column + 1)
        val week = ((y - tops[row] - label) / pitch).toInt().coerceIn(0, weeks[month.monthValue - 1] - 1)
        val weekday = ((x - left(month.monthValue)) / pitch).toInt().coerceIn(0, 6)
        return month.atDay((week * 7 + weekday - lead(month.monthValue) + 1).coerceIn(1, month.lengthOfMonth()))
    }
}

/** Cards side by side: 2, 3 or 4, all of which divide twelve, each wide enough for its text. Content is never wider than 720dp. */
internal fun galleryColumns(screenWidthDp: Int, fontScale: Float): Int =
    (minOf(screenWidthDp, 720) / (160 * fontScale.coerceAtLeast(1f))).toInt().coerceIn(2, 4)

/** Whole weeks, Monday first; null outside the month. */
internal fun calendarWeeks(month: YearMonth): List<List<LocalDate?>> {
    val lead = month.atDay(1).dayOfWeek.value - 1
    val cells = List<LocalDate?>(lead) { null } + (1..month.lengthOfMonth()).map(month::atDay)
    return cells.chunked(7).map { it + List(7 - it.size) { null } }
}

/** [average] is per day that has a value, so a month that is still running compares fairly. */
internal data class MetricSummary(val total: Int, val average: Int, val days: Int)

internal data class MonthSummary(
    val average: Int?, val best: Pair<LocalDate, Int>?, val scored: Int,
    val metrics: Map<Metric, MetricSummary>,
    /** Days with a workout, null when nothing was ever entered. */
    val workouts: Int?,
)

internal fun monthSummary(month: YearMonth, days: Map<LocalDate, DayData>, scores: Map<LocalDate, Int>, today: LocalDate): MonthSummary {
    fun counts(d: LocalDate) = YearMonth.from(d) == month && d <= today
    val past = days.values.filter { counts(it.date) }
    val own = scores.filterKeys(::counts)
    return MonthSummary(
        averageScore(finished(own, today).values), bestDay(own), own.size,
        Metric.entries.mapNotNull { m ->
            val v = past.mapNotNull { d -> d[m]?.let { d.date to it } }.toMap()
            if (v.isEmpty()) null else m to MetricSummary(v.values.sum(), finished(v, today).values.average().roundToInt(), v.size)
        }.toMap(),
        past.mapNotNull { it[Metric.WORKOUT_MIN] }.ifEmpty { null }?.count { it > 0 },
    )
}

/** A month to compare with, as [change] wants it. Polish needs the preposition in it: "w styczniu", but "we wrześniu". */
internal fun inMonth(month: Int): String = if (!Words.polish) monthName(month) else listOf(
    "w styczniu", "w lutym", "w marcu", "w kwietniu", "w maju", "w czerwcu", "w lipcu", "w sierpniu", "we wrześniu", "w październiku", "w listopadzie", "w grudniu",
)[month - 1]

/** How this month's daily average differs from the one before. */
internal data class Change(val text: String, val better: Boolean?)

internal fun change(now: Int?, before: Int?, beforeName: String, lessIsBetter: Boolean = false, format: (Int) -> String): Change? {
    if (now == null || before == null) return null
    val d = now - before
    // A difference too small to show is none.
    if (format(abs(d)) == format(0)) return Change(tr("Same as $beforeName", "Tyle samo co $beforeName"), null)
    return Change("${format(abs(d))} ${if (d > 0) tr("more than", "więcej niż") else tr("less than", "mniej niż")} $beforeName", (d < 0) == lessIsBetter)
}

/** Open tasks from today on, then the ones whose day has passed; each in date order. */
internal fun openTasks(month: YearMonth, days: Map<LocalDate, DayData>, today: LocalDate): Pair<List<Task>, List<Task>> =
    days.values.filter { YearMonth.from(it.date) == month }.sortedBy { it.date }
        .flatMap { d -> d.tasks.filter { !it.done } }.partition { it.day >= today }

/** Days a new task can be planned for: none once the month is over. */
internal fun plannableDays(month: YearMonth, today: LocalDate): List<LocalDate> =
    (1..month.lengthOfMonth()).map(month::atDay).filter { it >= today }

/** [noun] is English and takes an "s"; the others are the Polish forms. */
internal fun counted(n: Int, noun: String, one: String, few: String, many: String) = "$n " + tr(if (n == 1) noun else "${noun}s", forms(n, one, few, many))
internal fun daysText(n: Int) = counted(n, "day", "dzień", "dni", "dni")
internal fun scoredText(n: Int) = daysText(n) + tr(" scored", " z wynikiem")

/** Short enough for a seventh of a phone's width, unlike "niedz." */
internal fun weekdayText(day: DayOfWeek): String =
    if (Words.polish) listOf("Pn", "Wt", "Śr", "Cz", "Pt", "Sb", "Nd")[day.value - 1] else day.getDisplayName(TextStyle.SHORT, Words.locale)
