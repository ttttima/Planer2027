package com.tima.planer2027.ui.year

import com.tima.planer2027.data.DayData
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.PLAN_YEAR
import com.tima.planer2027.data.Task
import com.tima.planer2027.data.YEAR_END
import com.tima.planer2027.data.YEAR_START
import java.time.LocalDate
import java.time.YearMonth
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
    today < YEAR_START -> ChronoUnit.DAYS.between(today, YEAR_START).toInt().let { "Begins in ${counted(it, "day")}" }
    today > YEAR_END -> "The year is complete"
    else -> "Day ${daysBegun(today)} of ${YEAR_START.lengthOfYear()}"
}

/** The day whose cell is nearest to a touch; rows are months and columns days. */
internal fun heatmapDay(x: Float, y: Float, cellWidth: Float, rowHeight: Float): LocalDate {
    val month = YearMonth.of(PLAN_YEAR, (y / rowHeight).toInt().coerceIn(0, 11) + 1)
    return month.atDay((x / cellWidth).toInt().coerceIn(0, month.lengthOfMonth() - 1) + 1)
}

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

/** How this month's daily average differs from the one before. */
internal data class Change(val text: String, val better: Boolean?)

internal fun change(now: Int?, before: Int?, beforeName: String, lessIsBetter: Boolean = false, format: (Int) -> String): Change? {
    if (now == null || before == null) return null
    val d = now - before
    // A difference too small to show is none.
    if (format(abs(d)) == format(0)) return Change("Same as $beforeName", null)
    return Change("${format(abs(d))} ${if (d > 0) "more" else "less"} than $beforeName", (d < 0) == lessIsBetter)
}

/** Open quests from today on, then the ones whose day has passed; each in date order. */
internal fun openQuests(month: YearMonth, days: Map<LocalDate, DayData>, today: LocalDate): Pair<List<Task>, List<Task>> =
    days.values.filter { YearMonth.from(it.date) == month }.sortedBy { it.date }
        .flatMap { d -> d.tasks.filter { !it.done } }.partition { it.day >= today }

/** Days a new quest can be planned for: none once the month is over. */
internal fun plannableDays(month: YearMonth, today: LocalDate): List<LocalDate> =
    (1..month.lengthOfMonth()).map(month::atDay).filter { it >= today }

internal fun counted(n: Int, noun: String) = "$n $noun${if (n == 1) "" else "s"}"
