package com.tima.planer2027.ui.stats

import com.tima.planer2027.data.AppUsage
import com.tima.planer2027.data.DayData
import com.tima.planer2027.data.Goals
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.PLAN_YEAR
import com.tima.planer2027.data.ScorePart
import com.tima.planer2027.data.Scoring
import com.tima.planer2027.data.YEAR_START
import com.tima.planer2027.ui.litresText
import com.tima.planer2027.ui.minutesText
import com.tima.planer2027.ui.monthName
import com.tima.planer2027.ui.numberText
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

enum class Period(val label: String) { WEEK("Week"), MONTH("Month"), YEAR("Year") }

data class DateRange(val from: LocalDate, val to: LocalDate) {
    operator fun contains(d: LocalDate) = d in from..to
}

fun rangeOf(period: Period, anchor: LocalDate): DateRange = when (period) {
    Period.WEEK -> anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).let { DateRange(it, it.plusDays(6)) }
    Period.MONTH -> DateRange(anchor.withDayOfMonth(1), anchor.with(TemporalAdjusters.lastDayOfMonth()))
    Period.YEAR -> DateRange(anchor.withDayOfYear(1), anchor.with(TemporalAdjusters.lastDayOfYear()))
}

fun shiftRange(period: Period, range: DateRange, by: Long): DateRange = rangeOf(
    period,
    when (period) {
        Period.WEEK -> range.from.plusWeeks(by)
        Period.MONTH -> range.from.plusMonths(by)
        Period.YEAR -> range.from.plusYears(by)
    },
)

fun canGoBack(range: DateRange, today: LocalDate) = range.from > minOf(YEAR_START, today)
fun canGoForward(range: DateRange, today: LocalDate) = range.to < today

fun rangeTitle(period: Period, r: DateRange): String = when (period) {
    Period.WEEK -> {
        val end = if (r.to.year == PLAN_YEAR) "d MMM" else "d MMM yyyy"
        "${r.from.pattern(if (r.from.month == r.to.month) "d" else "d MMM")} - ${r.to.pattern(end)}"
    }
    Period.MONTH -> "${monthName(r.from.monthValue)} ${r.from.year}"
    Period.YEAR -> "${r.from.year}"
}

private fun LocalDate.pattern(p: String) = format(DateTimeFormatter.ofPattern(p, Locale.ENGLISH))

/** The year insights are drawn from: the planner's own year if the range touches it. */
fun insightYear(range: DateRange): Int = if (PLAN_YEAR in range.from.year..range.to.year) PLAN_YEAR else range.from.year

/** Everything [buildStats] needs: the range, the one before it, and the year so far for insights. */
fun neededDays(period: Period, range: DateRange, today: LocalDate): DateRange {
    val year = insightYear(range)
    return DateRange(
        minOf(shiftRange(period, range, -1).from, LocalDate.of(year, 1, 1)),
        maxOf(range.from, minOf(today, maxOf(range.to, LocalDate.of(year, 12, 31)))),
    )
}

/** What a chart shows. [atMost]: lower is better. */
enum class StatKind(val title: String, val atMost: Boolean = false, val hasTotal: Boolean = true) {
    SCORE("Score", hasTotal = false),
    SCREEN("Screen time", atMost = true),
    OUTDOOR("Outdoors"),
    WATER("Water"),
    WORKOUT("Workout"),
    STEPS("Steps"),
    SLEEP("Sleep"),
    MOOD("Mood", hasTotal = false);

    /** null for mood, which has no goal. */
    fun goal(g: Goals): Int? = when (this) {
        SCORE -> GREAT
        SCREEN -> g.screenMin
        OUTDOOR -> g.outdoorMin
        WATER -> g.waterMl
        WORKOUT -> g.workoutMin
        STEPS -> g.steps
        SLEEP -> g.sleepMin
        MOOD -> null
    }

    fun met(value: Double, goal: Int) = if (atMost) value <= goal else value >= goal

    fun text(v: Double): String = when (this) {
        SCORE -> "${v.roundToInt()}"
        SCREEN, OUTDOOR, WORKOUT, SLEEP -> minutesText(v.roundToInt())
        WATER -> litresText(v.roundToInt())
        STEPS -> numberText(v.roundToInt())
        MOOD -> if (v % 1.0 == 0.0) moodName(v.toInt()) else String.format(Locale.US, "%.1f of 5", v)
    }

    fun axisText(v: Int): String = when (this) {
        SCORE -> "$v"
        SCREEN, OUTDOOR, WORKOUT, SLEEP -> if (v < 60) "${v}m" else "${decimal(v / 60.0)}h"
        WATER -> litresText(v)
        STEPS -> if (v < 1000) "$v" else "${decimal(v / 1000.0)}k"
        MOOD -> if (v == 0) "" else moodName(v)
    }

    companion object { const val GREAT = 80 }
}

private fun decimal(v: Double) = String.format(Locale.US, "%.1f", v).removeSuffix(".0")

fun moodName(v: Int) = when (v) { 1 -> "Awful"; 2 -> "Bad"; 3 -> "Okay"; 4 -> "Good"; else -> "Great" }

data class Axis(val top: Int, val step: Int) { val lines: List<Int> get() = (0..top step step).toList() }

/** A round scale of at most four steps that holds [max]. */
fun axisFor(kind: StatKind, max: Double): Axis {
    if (kind == StatKind.SCORE) return Axis(100, 25)
    if (kind == StatKind.MOOD) return Axis(5, 1)
    val minutes = kind != StatKind.WATER && kind != StatKind.STEPS
    val steps = if (minutes) sequenceOf(5, 15, 30, 60, 120, 180, 240, 300, 360) else emptySequence()
    val decades = generateSequence(if (minutes) 600L else 100L) { it * 10 }.flatMap { d -> listOf(d, d * 2, d * 5) }.map { it.coerceAtMost(500_000_000L).toInt() }
    val step = (steps + decades).first { it >= 500_000_000 || max <= it * 4.0 }
    return Axis(step * ceil(max / step).toInt().coerceIn(1, 4), step)
}

/** One bar: a day, or the average day of a month. [value] null: no data, drawn as a gap. */
data class Point(val from: LocalDate, val to: LocalDate, val value: Double?, val days: Int, val running: Boolean)

/**
 * Made from finished days. Today is half a day, so it counts only when there is nothing else ([onlyToday]),
 * and [todayLeftOut] says that it was skipped.
 */
data class Summary(
    val average: Double, val best: Double, val bestDate: LocalDate, val total: Double,
    val goalDays: Int?, val days: Int, val onlyToday: Boolean, val todayLeftOut: Boolean,
    val previousAverage: Double?, val previousDays: Int,
)

/** [summary] null: nothing recorded in this period. */
data class Series(val kind: StatKind, val points: List<Point>, val goal: Int?, val axis: Axis, val summary: Summary?)
data class AppTotal(val packageName: String, val label: String, val minutes: Int, val days: Int)
enum class Topic { WORKOUT, WEEKDAY, SLEEP, OUTDOOR }
data class Insight(val topic: Topic, val text: String) {
    /** The first sentence, and the small print after it. */
    val finding get() = text.substringBefore(". ").removeSuffix(".") + "."
    val detail get() = text.substringAfter(". ", "")
}
data class PeriodStats(
    val period: Period, val range: DateRange, val series: List<Series>, val apps: List<AppTotal>,
    val insights: List<Insight>, val insightYear: Int, val scoredDays: Int,
) {
    val isEmpty get() = series.all { it.summary == null } && apps.isEmpty()
}

/** A day with its score, also without the points of one part so that comparing by that part is fair. */
class DayFacts(val day: DayData, val score: Int?, val withoutWorkout: Int?, val withoutSleep: Int?) {
    val date get() = day.date
    fun value(kind: StatKind): Double? = when (kind) {
        StatKind.SCORE -> score
        StatKind.SCREEN -> day[Metric.SCREEN_MIN]
        StatKind.OUTDOOR -> day[Metric.OUTDOOR_MIN]
        StatKind.WATER -> day[Metric.WATER_ML]
        StatKind.WORKOUT -> day[Metric.WORKOUT_MIN]
        StatKind.STEPS -> day[Metric.STEPS]
        StatKind.SLEEP -> day[Metric.SLEEP_MIN]
        StatKind.MOOD -> day[Metric.MOOD]?.takeIf { it in 1..5 }
    }?.toDouble()
}

fun factsOf(day: DayData, goals: Goals, weights: Map<ScorePart, Int>): DayFacts {
    fun total(w: Map<ScorePart, Int>) = Scoring.score(day, goals, w).total
    return DayFacts(day, total(weights), total(weights + (ScorePart.WORKOUT to 0)), total(weights + (ScorePart.SLEEP to 0)))
}

fun buildStats(period: Period, range: DateRange, days: Map<LocalDate, DayData>, goals: Goals, weights: Map<ScorePart, Int>, today: LocalDate): PeriodStats {
    val facts = days.values.filter { it.date <= today }.sortedBy { it.date }.map { factsOf(it, goals, weights) }
    val now = facts.filter { it.date in range }
    val before = shiftRange(period, range, -1).let { p -> facts.filter { it.date in p } }
    val year = insightYear(range)
    val finished = facts.filter { it.date < today && it.date.year == year }
    return PeriodStats(
        period, range, StatKind.entries.map { series(it, period, range, now, before, goals, today) }, topApps(now.map { it.day }),
        insights(finished, goals), year, finished.count { it.score != null },
    )
}

private fun series(kind: StatKind, period: Period, range: DateRange, now: List<DayFacts>, before: List<DayFacts>, goals: Goals, today: LocalDate): Series {
    val known = now.mapNotNull { f -> f.value(kind)?.let { f.date to it } }
    val points = if (period == Period.YEAR) {
        (1..12).map { m ->
            val first = LocalDate.of(range.from.year, m, 1)
            val counted = counted(known.filter { it.first.monthValue == m }, today)
            Point(first, first.plusMonths(1).minusDays(1), counted.average(), counted.size, false)
        }
    } else {
        val byDate = known.toMap()
        (0..ChronoUnit.DAYS.between(range.from, range.to)).map { i ->
            val d = range.from.plusDays(i)
            Point(d, d, byDate[d], if (d in byDate) 1 else 0, d == today)
        }
    }
    val goal = kind.goal(goals)
    val axis = axisFor(kind, maxOf(points.maxOf { it.value ?: 0.0 }, goal?.toDouble() ?: 0.0))
    return Series(kind, points, goal, axis, summarize(kind, known, before.mapNotNull { f -> f.value(kind)?.let { f.date to it } }, goal, today))
}

private fun counted(known: List<Pair<LocalDate, Double>>, today: LocalDate) = known.filter { it.first < today }.ifEmpty { known }
private fun List<Pair<LocalDate, Double>>.average(): Double? = if (isEmpty()) null else sumOf { it.second } / size

fun summarize(kind: StatKind, known: List<Pair<LocalDate, Double>>, before: List<Pair<LocalDate, Double>>, goal: Int?, today: LocalDate): Summary? {
    val counted = counted(known, today)
    val average = counted.average() ?: return null
    val best = if (kind.atMost) counted.minBy { it.second } else counted.maxBy { it.second }
    return Summary(
        average, best.second, best.first, counted.sumOf { it.second }, goal?.let { g -> counted.count { kind.met(it.second, g) } }, counted.size,
        onlyToday = counted.size == 1 && counted[0].first == today, todayLeftOut = counted.size < known.size,
        previousAverage = before.average(), previousDays = before.size,
    )
}

/** [better] null: no real change. */
data class Change(val text: String, val better: Boolean?)

fun changeOf(kind: StatKind, s: Summary, period: Period): Change? {
    val old = s.previousAverage ?: return null
    val than = "the ${period.label.lowercase()} before"
    val from = "(${kind.text(old)} over ${daysText(s.previousDays)})"
    // Compared as shown, so the text never says "up" between two equal numbers.
    if (kind.text(old) == kind.text(s.average)) return Change("Same average as $than $from", null)
    val diff = s.average - old
    val size = if (kind == StatKind.MOOD) String.format(Locale.US, "%.1f", abs(diff)).let { if (it == "0.0") "under 0.1" else it } else kind.text(abs(diff))
    val unit = if (kind == StatKind.SCORE) if (size == "1") " point" else " points" else ""
    return Change("${if (diff > 0) "Up" else "Down"} $size$unit on $than $from", (diff < 0) == kind.atMost)
}

fun daysText(n: Int) = if (n == 1) "1 day" else "$n days"

fun topApps(days: List<DayData>, limit: Int = 8): List<AppTotal> =
    days.sortedBy { it.date }.flatMap { d -> d.apps.filter { it.minutes > 0 } }.groupBy(AppUsage::packageName)
        .map { (pkg, uses) -> AppTotal(pkg, uses.last().label.ifBlank { pkg }, uses.sumOf { it.minutes }, uses.size) }
        .sortedWith(compareByDescending<AppTotal> { it.minutes }.thenBy { it.label }).take(limit)

/** Fewer days than this on either side say nothing. */
const val MIN_GROUP = 5

/** [days]: finished days only. */
fun insights(days: List<DayFacts>, goals: Goals): List<Insight> = buildList {
    // Nothing entered means no workout, as in the score.
    compare(days, { (it.day[Metric.WORKOUT_MIN] ?: 0) > 0 }, { it.withoutWorkout })?.let { (yes, no) ->
        add(Insight(Topic.WORKOUT, "On ${yes.size} workout days your score averaged ${yes.mean()}, on ${no.size} other days ${no.mean()}. The workout's own points are left out."))
    }
    bestWeekday(days)?.let { add(Insight(Topic.WEEKDAY, it)) }
    val rested: (DayFacts) -> Boolean? = { f -> f.day[Metric.SLEEP_MIN]?.let { it >= goals.sleepMin } }
    compare(days, rested, { it.withoutSleep })?.let { (yes, no) ->
        add(Insight(Topic.SLEEP, "After ${yes.size} nights that met your sleep goal your score averaged ${yes.mean()}, after ${no.size} shorter nights ${no.mean()}. Points for sleep are left out."))
    }
    compare(days, { f -> f.day[Metric.OUTDOOR_MIN]?.let { it >= goals.outdoorMin } }, { it.value(StatKind.MOOD)?.toInt() })?.let { (yes, no) ->
        add(Insight(Topic.OUTDOOR, "On ${yes.size} days that met your outdoor goal your mood averaged ${yes.mood()}, on ${no.size} other days ${no.mood()}."))
    }
}

private fun List<Int>.mean() = average().roundToInt()
private fun List<Int>.mood() = String.format(Locale.US, "%.1f of 5", average())

/** Splits by [test] (null: unknown, left out) or returns null if a side is too small. */
private fun compare(days: List<DayFacts>, test: (DayFacts) -> Boolean?, measure: (DayFacts) -> Int?): Pair<List<Int>, List<Int>>? {
    val sides = days.mapNotNull { d -> test(d)?.let { t -> measure(d)?.let { t to it } } }.groupBy({ it.first }, { it.second })
    val yes = sides[true].orEmpty(); val no = sides[false].orEmpty()
    return if (yes.size >= MIN_GROUP && no.size >= MIN_GROUP) yes to no else null
}

private fun bestWeekday(days: List<DayFacts>): String? {
    val groups = days.filter { it.score != null }.groupBy({ it.date.dayOfWeek }, { it.score!! })
    // "Best" needs all seven to compete.
    if (groups.size < 7 || groups.values.any { it.size < MIN_GROUP }) return null
    val (best, high) = groups.maxBy { it.value.average() }
    val (worst, low) = groups.minBy { it.value.average() }
    if (high.mean() == low.mean()) return null
    return "${name(best)} is your best weekday: average score ${high.mean()} over ${high.size} days. ${name(worst)} is the lowest: ${low.mean()} over ${low.size} days."
}
private fun name(d: DayOfWeek) = d.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

fun pointLabel(period: Period, p: Point): String = when (period) {
    Period.WEEK -> p.from.pattern("EEE")
    Period.MONTH -> "${p.from.dayOfMonth}"
    Period.YEAR -> p.from.pattern("MMM")
}

/** Show every n-th label so that labels of [labelWidth] never touch. */
fun labelStep(labelWidth: Float, slot: Float): Int = listOf(1, 2, 3, 5, 7, 10).firstOrNull { it * slot >= labelWidth } ?: 15

fun pointName(period: Period, p: Point): String =
    if (period == Period.YEAR) "${monthName(p.from.monthValue)} ${p.from.year}" else p.from.pattern(if (p.from.year == PLAN_YEAR) "EEE d MMM" else "EEE d MMM yyyy")

fun pointValue(period: Period, kind: StatKind, p: Point): String = when {
    p.value == null -> "No data"
    period == Period.YEAR -> "${kind.text(p.value)} average over ${daysText(p.days)}"
    p.running -> "${kind.text(p.value)} so far"
    else -> kind.text(p.value)
}

/** The chart in words, for screen readers. */
fun chartDescription(period: Period, s: Series): String {
    val known = s.points.filter { it.value != null }
    if (known.isEmpty()) return "${s.kind.title} chart, no data"
    val goal = s.goal?.let { " Goal ${if (s.kind.atMost) "at most" else "at least"} ${s.kind.text(it.toDouble())}." }.orEmpty()
    return "${s.kind.title} chart, ${known.size} of ${s.points.size} ${if (period == Period.YEAR) "months" else "days"} with data.$goal " +
        known.joinToString(". ") { "${pointName(period, it)}: ${pointValue(period, s.kind, it)}" }
}
