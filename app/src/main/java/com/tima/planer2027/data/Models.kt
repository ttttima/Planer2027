package com.tima.planer2027.data

import java.time.LocalDate

/** The year this planner covers. */
const val PLAN_YEAR = 2027
val YEAR_START: LocalDate = LocalDate.of(PLAN_YEAR, 1, 1)
val YEAR_END: LocalDate = LocalDate.of(PLAN_YEAR, 12, 31)

/** Every number tracked per day. [key] is stored in the database: never rename one. */
enum class Metric(val key: String) {
    SCREEN_MIN("screen_min"),
    UNLOCKS("unlocks"),
    STEPS("steps"),
    OUTDOOR_MIN("outdoor_min"),
    WATER_ML("water_ml"),
    SLEEP_MIN("sleep_min"),
    WORKOUT_MIN("workout_min"),
    DISTANCE_M("distance_m"),
    CALORIES("calories"),
    /** 1 (awful) to 5 (great). Not part of the score. */
    MOOD("mood"),
}

/** [auto] comes from a tracker, [manual] from the user. The user's value always wins. */
data class MetricValue(val auto: Int? = null, val manual: Int? = null) {
    val value: Int? get() = manual ?: auto
}

data class Task(val id: Long, val day: LocalDate, val title: String, val done: Boolean, val priority: Int = 0)

/** [daysMask]: bit 0 = Monday ... bit 6 = Sunday. [icon] is a Sprite name. */
data class Habit(val id: Long, val name: String, val icon: String, val daysMask: Int = 127) {
    fun isDue(date: LocalDate) = daysMask shr (date.dayOfWeek.value - 1) and 1 == 1
}
data class HabitStatus(val habit: Habit, val done: Boolean)

/** [month] 1-12, or 0 for a goal for the whole year. [progress] 0-100. */
data class Goal(val id: Long, val month: Int, val title: String, val progress: Int) {
    val done get() = progress >= 100
}

data class AppUsage(val packageName: String, val label: String, val minutes: Int)
data class MonthPage(val month: Int, val intention: String = "", val reflection: String = "")

data class DayData(
    val date: LocalDate,
    val metrics: Map<Metric, MetricValue> = emptyMap(),
    val tasks: List<Task> = emptyList(),
    /** Habits due on this day. */
    val habits: List<HabitStatus> = emptyList(),
    val learned: String = "",
    val note: String = "",
    val apps: List<AppUsage> = emptyList(),
    /** False for days before the app was installed, which are known only from what Android remembers. */
    val usedApp: Boolean = true,
) {
    operator fun get(m: Metric): Int? = metrics[m]?.value
}

/** One searchable "what did I learn" entry. */
data class JournalEntry(val date: LocalDate, val learned: String, val note: String, val score: Int?)
