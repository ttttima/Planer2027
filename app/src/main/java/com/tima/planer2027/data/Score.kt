package com.tima.planer2027.data

import com.tima.planer2027.tr
import kotlin.math.roundToInt

/** What the day score is made of. [key] is stored in settings. */
enum class ScorePart(val key: String, private val en: String, private val pl: String, val defaultWeight: Int) {
    SCREEN("screen", "Screen time", "Czas ekranu", 20),
    OUTDOOR("outdoor", "Outdoors", "Na dworze", 15),
    WATER("water", "Water", "Woda", 15),
    WORKOUT("workout", "Workout", "Trening", 15),
    STEPS("steps", "Steps", "Kroki", 10),
    SLEEP("sleep", "Sleep", "Sen", 10),
    TASKS("tasks", "Tasks", "Zadania", 5),
    HABITS("habits", "Habits", "Nawyki", 5),
    LEARNED("learned", "Learned", "Nauka", 5);

    val label get() = tr(en, pl)
}

data class Goals(
    val screenMin: Int = 180,
    val outdoorMin: Int = 60,
    val waterMl: Int = 2000,
    val workoutMin: Int = 30,
    val steps: Int = 8000,
    val sleepMin: Int = 480,
)

/** [fraction] 0..1, or null when there is no data, in which case the part does not count. */
data class PartScore(val part: ScorePart, val fraction: Float?, val weight: Int) {
    /** Points this part adds if every part counted. */
    val points: Float get() = (fraction ?: 0f) * weight
}

/** [total] is 0-100, or null for a day with nothing measured and nothing entered. */
data class DayScore(val total: Int?, val parts: List<PartScore>)

object Scoring {
    fun score(day: DayData, goals: Goals, weights: Map<ScorePart, Int>): DayScore {
        val parts = ScorePart.entries.map { PartScore(it, fraction(it, day, goals), (weights[it] ?: it.defaultWeight).coerceAtLeast(0)) }
        val hasData = day.metrics.any { (m, v) -> m != Metric.MOOD && v.value != null } ||
            day.tasks.any { it.done } || day.habits.any { it.done } || day.learned.isNotBlank()
        val counted = parts.filter { it.fraction != null && it.weight > 0 }
        val weight = counted.sumOf { it.weight }
        if (!hasData || weight == 0) return DayScore(null, parts)
        return DayScore((counted.sumOf { it.points.toDouble() } / weight * 100).roundToInt().coerceIn(0, 100), parts)
    }

    private fun fraction(part: ScorePart, day: DayData, g: Goals): Float? = when (part) {
        // Full points up to the goal, none at twice the goal.
        ScorePart.SCREEN -> day[Metric.SCREEN_MIN]?.let { (2f - it.toFloat() / g.screenMin.coerceAtLeast(1)).coerceIn(0f, 1f) }
        ScorePart.OUTDOOR -> reach(day[Metric.OUTDOOR_MIN], g.outdoorMin)
        // These are things only the user does: nothing entered means not done, once there was an app to enter them in.
        ScorePart.WATER -> reach(day[Metric.WATER_ML] ?: unused(day), g.waterMl)
        ScorePart.WORKOUT -> reach(day[Metric.WORKOUT_MIN] ?: unused(day), g.workoutMin)
        ScorePart.STEPS -> reach(day[Metric.STEPS], g.steps)
        ScorePart.SLEEP -> reach(day[Metric.SLEEP_MIN], g.sleepMin)
        ScorePart.TASKS -> if (day.tasks.isEmpty()) null else day.tasks.count { it.done }.toFloat() / day.tasks.size
        ScorePart.HABITS -> if (day.habits.isEmpty()) null else day.habits.count { it.done }.toFloat() / day.habits.size
        ScorePart.LEARNED -> if (day.learned.isNotBlank()) 1f else unused(day)?.toFloat()
    }

    private fun unused(day: DayData): Int? = if (day.usedApp) 0 else null

    private fun reach(value: Int?, goal: Int): Float? = value?.let { (it.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f) }

    /** S, A, B, C, D or F, and a plain word for it. */
    fun rank(score: Int): Pair<String, String> = when {
        score >= 95 -> "S" to tr("Outstanding", "Wybitnie")
        score >= 80 -> "A" to tr("Great", "Świetnie")
        score >= 65 -> "B" to tr("Good", "Dobrze")
        score >= 50 -> "C" to tr("Fair", "Nieźle")
        score >= 30 -> "D" to tr("Low", "Słabo")
        else -> "F" to tr("Rough", "Ciężko")
    }
}
