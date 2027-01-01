package com.tima.planer2027.notify

import com.tima.planer2027.data.DayData
import com.tima.planer2027.data.DayScore
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.ScorePart
import com.tima.planer2027.data.Scoring
import com.tima.planer2027.data.Settings
import com.tima.planer2027.data.YEAR_END
import com.tima.planer2027.data.YEAR_START
import com.tima.planer2027.track.TrailStats
import com.tima.planer2027.ui.kmText
import com.tima.planer2027.ui.litresText
import com.tima.planer2027.ui.minutesText
import com.tima.planer2027.ui.numberText
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime

/** Results for [day], due at the wall clock time [at]. */
internal data class Planned(val day: LocalDate, val at: LocalDateTime)

/** Somebody who picks 00:30 means the day that just ended, not the one that is half an hour old. */
private const val NIGHT_ENDS = 4

internal fun resultsTime(s: Settings): LocalTime = LocalTime.of(s.resultsHour.coerceIn(0, 23), s.resultsMinute.coerceIn(0, 59))

internal fun resultsAt(day: LocalDate, time: LocalTime): LocalDateTime =
    day.plusDays(if (time.hour < NIGHT_ENDS) 1 else 0).atTime(time)

/** The first results after [now], or null when the year is over. */
internal fun nextResults(now: ZonedDateTime, time: LocalTime): Planned? {
    var day = maxOf(now.toLocalDate().minusDays(1), YEAR_START)
    while (day <= YEAR_END) {
        val at = resultsAt(day, time)
        // atZone moves a time that DST skips forward, so that day still gets its results.
        if (at.atZone(now.zone).toInstant() > now.toInstant()) return Planned(day, at)
        day = day.plusDays(1)
    }
    return null
}

/** Planned but never shown: late alarm, phone off, killed process, or a flight east. Pointless after noon the next day. */
internal fun isOverdue(p: Planned, now: ZonedDateTime): Boolean =
    now.toLocalDateTime().let { it >= p.at && it < p.day.plusDays(1).atTime(12, 0) }

/** The day whose results are open for an answer now, for the widget. Stays through the night. */
internal fun openResultsDay(now: LocalDateTime, time: LocalTime): LocalDate? =
    listOf(now.toLocalDate(), now.toLocalDate().minusDays(1)).firstOrNull {
        it in YEAR_START..YEAR_END && now >= resultsAt(it, time) && now < it.plusDays(1).atTime(5, 0)
    }

internal fun appendLearned(old: String, new: String): String =
    if (old.isBlank()) new.trim() else if (new.isBlank()) old else old.trimEnd() + "\n" + new.trim()

/** Different for every kind and day, or one PendingIntent would overwrite another. [kind] is below 16. */
internal fun requestCode(day: LocalDate, kind: Int): Int = Math.toIntExact(day.toEpochDay() * 16 + kind)

internal fun waterMissing(day: DayData, s: Settings) = (day[Metric.WATER_ML] ?: 0) < s.goals.waterMl
internal fun workoutMissing(day: DayData, s: Settings) = (day[Metric.WORKOUT_MIN] ?: 0) < workoutGoal(s)
internal fun workoutGoal(s: Settings) = s.goals.workoutMin.coerceAtLeast(1)

internal data class ResultsText(val title: String, val line: String, val full: String)

internal fun resultsText(day: DayData, score: DayScore, s: Settings, saved: Boolean = false, trail: TrailStats? = null): ResultsText {
    val total = score.total
    val title = (if (saved) "Saved. " else "") + "Day ${day.date.dayOfYear}: " +
        (if (total == null) "no score yet" else "$total - ${Scoring.rank(total).second}")
    fun v(m: Metric, f: (Int) -> String) = day[m]?.let(f) ?: "--"
    val numbers = listOf(
        "Screen ${v(Metric.SCREEN_MIN, ::minutesText)}  |  Outdoors ${v(Metric.OUTDOOR_MIN, ::minutesText)}",
        "Water ${v(Metric.WATER_ML, ::litresText)}  |  Workout ${v(Metric.WORKOUT_MIN, ::minutesText)}",
        "Steps ${v(Metric.STEPS, ::numberText)}  |  Sleep ${v(Metric.SLEEP_MIN, ::minutesText)}",
    )
    // A part with no weight is one the user does not care about.
    fun counts(p: ScorePart) = (s.weights[p] ?: p.defaultWeight) > 0
    val tasks = day.tasks.count { !it.done }
    val habits = day.habits.count { !it.done }
    val missing = listOfNotNull(
        "${litresText(s.goals.waterMl - (day[Metric.WATER_ML] ?: 0))} of water".takeIf { counts(ScorePart.WATER) && waterMissing(day, s) },
        "workout".takeIf { counts(ScorePart.WORKOUT) && workoutMissing(day, s) },
        "$tasks ${if (tasks == 1) "task" else "tasks"}".takeIf { counts(ScorePart.TASKS) && tasks > 0 },
        "$habits ${if (habits == 1) "habit" else "habits"}".takeIf { counts(ScorePart.HABITS) && habits > 0 },
    )
    val learned = day.learned.trim()
    val line = if (learned.isEmpty()) "What did you learn today?" else "Learned: " + learned.replace('\n', ' ')
    val way = trail?.let { t -> listOfNotNull("Moved ${kmText(t.metres)}", t.homeMin?.let { "At home ${minutesText(it)}" }).joinToString("  |  ") }
    val full = numbers + listOfNotNull(way, "Still missing: ${missing.joinToString()}".takeIf { missing.isNotEmpty() }) +
        if (learned.isEmpty()) line else "Learned: $learned"
    return ResultsText(title, line, full.joinToString("\n"))
}
