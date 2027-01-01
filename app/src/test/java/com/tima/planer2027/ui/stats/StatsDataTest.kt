package com.tima.planer2027.ui.stats

import com.tima.planer2027.data.AppUsage
import com.tima.planer2027.data.DayData
import com.tima.planer2027.data.Goals
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.MetricValue
import com.tima.planer2027.data.ScorePart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StatsDataTest {
    private val goals = Goals()
    private val weights = ScorePart.entries.associateWith { it.defaultWeight }
    private fun d(m: Int, day: Int) = LocalDate.of(2027, m, day)
    private fun day(date: LocalDate, vararg m: Pair<Metric, Int>, apps: List<AppUsage> = emptyList()) =
        DayData(date, m.associate { (k, v) -> k to MetricValue(auto = v) }, apps = apps)
    private fun stats(p: Period, today: LocalDate, vararg days: DayData) =
        buildStats(p, rangeOf(p, today), days.associateBy { it.date }, goals, weights, today)
    private fun PeriodStats.of(k: StatKind) = series.first { it.kind == k }

    @Test fun weekOfNewYearStartsInDecember() {
        val r = rangeOf(Period.WEEK, d(1, 1))
        assertEquals(LocalDate.of(2026, 12, 28), r.from)
        assertEquals("28 Dec - 3 Jan", rangeTitle(Period.WEEK, r))
        assertFalse(canGoBack(r, d(1, 1)))
        assertFalse(canGoForward(r, d(1, 1)))
        assertEquals(2027, insightYear(r))
        assertEquals(DateRange(d(2, 1), d(2, 28)), shiftRange(Period.MONTH, rangeOf(Period.MONTH, d(3, 31)), -1))
    }

    @Test fun missingDaysAreGapsAndZeroIsAValue() {
        val s = stats(Period.WEEK, d(3, 7), day(d(3, 1), Metric.STEPS to 0), day(d(3, 2)), day(d(3, 3), Metric.STEPS to 9000)).of(StatKind.STEPS)
        assertEquals(listOf(0.0, null, 9000.0, null, null, null, null), s.points.map { it.value })
        assertEquals(4500.0, s.summary!!.average, 0.0)
        assertEquals(2, s.summary.days)
        assertEquals(1, s.summary.goalDays)
    }

    @Test fun runningDayIsShownButNotAveraged() {
        val s = stats(Period.WEEK, d(3, 3), day(d(3, 2), Metric.SCREEN_MIN to 200), day(d(3, 3), Metric.SCREEN_MIN to 5)).of(StatKind.SCREEN)
        assertEquals(5.0, s.points[2].value!!, 0.0)
        assertTrue(s.points[2].running)
        assertEquals(200.0, s.summary!!.average, 0.0)
        assertEquals(0, s.summary.goalDays)
        assertTrue(s.summary.todayLeftOut)
        assertTrue(stats(Period.WEEK, d(3, 3), day(d(3, 3), Metric.SCREEN_MIN to 5)).of(StatKind.SCREEN).summary!!.onlyToday)
    }

    @Test fun futureDaysNeverCount() =
        assertTrue(stats(Period.WEEK, d(3, 1), day(d(3, 2), Metric.WATER_ML to 500)).isEmpty)

    @Test fun lessScreenTimeIsBetter() {
        val s = stats(Period.WEEK, d(3, 12), day(d(3, 2), Metric.SCREEN_MIN to 200), day(d(3, 8), Metric.SCREEN_MIN to 120), day(d(3, 9), Metric.SCREEN_MIN to 180)).of(StatKind.SCREEN)
        assertEquals(d(3, 8), s.summary!!.bestDate)
        assertEquals(2, s.summary.goalDays)
        assertEquals(Change("Down 50m on the week before (3h 20m over 1 day)", true), changeOf(StatKind.SCREEN, s.summary, Period.WEEK))
    }

    @Test fun yearAveragesRecordedDaysPerMonth() {
        val s = stats(Period.YEAR, d(4, 1), day(d(1, 5), Metric.SLEEP_MIN to 400), day(d(1, 9), Metric.SLEEP_MIN to 500), day(d(3, 1), Metric.SLEEP_MIN to 300)).of(StatKind.SLEEP)
        assertEquals(12, s.points.size)
        assertEquals(450.0, s.points[0].value!!, 0.0)
        assertEquals(2, s.points[0].days)
        assertNull(s.points[1].value)
        assertEquals(400.0, s.summary!!.average, 0.0)
    }

    @Test fun axesHoldTheirValuesInFewRoundSteps() {
        for (k in StatKind.entries) for (max in listOf(0.0, 1.0, 61.0, 1439.0, 2000.0, 24001.0, 2e9)) {
            val a = axisFor(k, max)
            assertTrue("$k $max $a", a.top > 0 && a.lines.size in 2..6)
            if (k != StatKind.SCORE && k != StatKind.MOOD && max < 1e9) assertTrue("$k $max $a", a.top >= max)
        }
        assertEquals(Axis(180, 60), axisFor(StatKind.SCREEN, 180.0))
        assertEquals("1.5h", StatKind.SCREEN.axisText(90))
    }

    @Test fun appsAddUpByPackageUnderTheLatestName() {
        val apps = topApps(listOf(
            day(d(1, 2), apps = listOf(AppUsage("a", "New", 10), AppUsage("b", "B", 25))),
            day(d(1, 1), apps = listOf(AppUsage("a", "Old", 20))),
        ))
        assertEquals(listOf(AppTotal("a", "New", 30, 2), AppTotal("b", "B", 25, 1)), apps)
    }

    @Test fun workoutInsightNeedsFiveDaysEachAndLeavesOutItsOwnPoints() {
        fun facts(n: Int) = (1..n).map { i ->
            val steps = Metric.STEPS to 4000
            factsOf(if (i <= 5) day(d(1, i), steps, Metric.WORKOUT_MIN to 30) else day(d(1, i), steps), goals, weights)
        }
        assertTrue(insights(facts(9), goals).isEmpty())
        val text = insights(facts(10), goals).single().text
        // The days differ only in the workout, so a fair comparison is a tie.
        val (a, b) = Regex("averaged (\\d+), on 5 other days (\\d+)").find(text)!!.destructured
        assertEquals(a, b)
    }

    @Test fun insightsSplitIntoFindingAndSmallPrint() {
        val two = Insight(Topic.WORKOUT, "Mood averaged 3.4 of 5. Points are left out.")
        assertEquals("Mood averaged 3.4 of 5." to "Points are left out.", two.finding to two.detail)
        val one = Insight(Topic.OUTDOOR, "On other days 2.9 of 5.")
        assertEquals(one.text to "", one.finding to one.detail)
    }

    @Test fun bestWeekdayWaitsForAllSeven() {
        fun facts(n: Long) = (0 until n).map { d(1, 4).plusDays(it) }.map { factsOf(day(it, Metric.WATER_ML to if (it.dayOfWeek.value == 6) 2000 else 500), goals, weights) }
        assertTrue(insights(facts(34), goals).isEmpty())
        assertTrue(insights(facts(35), goals).single().text.startsWith("Saturday is your best weekday"))
    }

    @Test fun descriptionListsOnlyRecordedDays() {
        val s = stats(Period.WEEK, d(3, 7), day(d(3, 1), Metric.WATER_ML to 1500)).of(StatKind.WATER)
        assertEquals("Water chart, 1 of 7 days with data. Goal at least 2 L. Mon 1 Mar: 1.5 L", chartDescription(Period.WEEK, s))
    }

    @Test fun axisLabelsNeverTouch() {
        assertEquals(1, labelStep(20f, 20f))
        assertEquals(7, labelStep(41f, 8f))
    }
}
