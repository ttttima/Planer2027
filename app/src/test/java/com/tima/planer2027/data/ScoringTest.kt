package com.tima.planer2027.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ScoringTest {
    private val date = LocalDate.of(2027, 1, 1)
    private val goals = Goals()
    private val weights = ScorePart.entries.associateWith { it.defaultWeight }
    private fun day(vararg m: Pair<Metric, Int>, learned: String = "", tasks: List<Task> = emptyList()) =
        DayData(date, m.associate { (k, v) -> k to MetricValue(auto = v) }, tasks, learned = learned)
    private fun total(d: DayData, w: Map<ScorePart, Int> = weights) = Scoring.score(d, goals, w).total

    private val perfect = arrayOf(
        Metric.SCREEN_MIN to 100, Metric.OUTDOOR_MIN to 90, Metric.WATER_ML to 2500,
        Metric.WORKOUT_MIN to 45, Metric.STEPS to 12000, Metric.SLEEP_MIN to 500,
    )

    @Test fun emptyDayHasNoScore() = assertNull(total(DayData(date)))
    @Test fun moodAloneIsNoScore() = assertNull(total(day(Metric.MOOD to 5)))
    @Test fun openTaskAloneIsNoScore() = assertNull(total(day(tasks = listOf(Task(1, date, "x", false)))))
    @Test fun perfectDayIs100() = assertEquals(100, total(day(*perfect, learned = "Kotlin")))
    @Test fun worstDayIs0() = assertEquals(0, total(day(Metric.SCREEN_MIN to 900, Metric.STEPS to 0)))
    @Test fun screenTimeFadesToZeroAtTwiceTheGoal() {
        val only = weights.mapValues { if (it.key == ScorePart.SCREEN) 20 else 0 }
        assertEquals(100, total(day(Metric.SCREEN_MIN to 180), only))
        assertEquals(50, total(day(Metric.SCREEN_MIN to 270), only))
        assertEquals(0, total(day(Metric.SCREEN_MIN to 360), only))
    }
    @Test fun missingSensorsDoNotCount() =
        assertEquals(100, total(day(Metric.WATER_ML to 2000, Metric.WORKOUT_MIN to 30, learned = "x")))
    @Test fun manualWinsOverAuto() = assertEquals(5, MetricValue(auto = 9, manual = 5).value)
    @Test fun habitDays() {
        val weekdays = Habit(1, "x", "FLAME", 31)
        assertEquals(true, weekdays.isDue(date)) // Friday
        assertEquals(false, weekdays.isDue(date.plusDays(1)))
    }
    @Test fun allWeightsZeroIsNoScore() = assertNull(total(day(*perfect), weights.mapValues { 0 }))
    @Test fun daysBeforeTheInstallCountOnlyWhatIsKnown() {
        val d = day(Metric.SCREEN_MIN to 100, Metric.SLEEP_MIN to 480)
        assertEquals(46, total(d))
        assertEquals(100, total(d.copy(usedApp = false)))
    }
}
