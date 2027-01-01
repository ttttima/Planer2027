package com.tima.planer2027.ui.year

import com.tima.planer2027.data.DayData
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.MetricValue
import com.tima.planer2027.data.Task
import com.tima.planer2027.ui.litresText
import com.tima.planer2027.ui.minutesText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

class YearLogicTest {
    private fun d(m: Int, day: Int) = LocalDate.of(2027, m, day)
    private fun day(date: LocalDate, vararg v: Pair<Metric, Int>, tasks: List<Task> = emptyList()) =
        date to DayData(date, v.associate { it.first to MetricValue(manual = it.second) }, tasks)

    @Test fun `an unfinished today does not break the streak, a missed day does`() {
        val s = mapOf(d(1, 30) to 65, d(1, 31) to 90, d(2, 1) to 70)
        assertEquals(Streaks(3, 3), streaks(s + (d(2, 2) to 20), d(2, 2)))
        assertEquals(Streaks(4, 4), streaks(s + (d(2, 2) to 65), d(2, 2)))
        assertEquals(Streaks(0, 3), streaks(s, d(2, 3)))
        // 64 is not enough, and a day without a score is a gap.
        assertEquals(Streaks(1, 2), streaks(mapOf(d(3, 1) to 80, d(3, 2) to 80, d(3, 3) to 64, d(3, 5) to 80, d(3, 7) to 80), d(3, 7)))
        assertEquals(Streaks(0, 0), streaks(emptyMap(), d(1, 1)))
    }

    @Test fun `overview ignores days to come and takes the first best day`() {
        val o = yearOverview(mapOf(d(1, 1) to 50, d(1, 2) to 81, d(2, 1) to 81, d(2, 9) to 100), d(2, 1))
        assertEquals(66, o.average) // Without today, which is not over.
        assertEquals(d(1, 2) to 81, o.best)
        assertEquals(MonthCard(1, 66, 2), o.months[0])
        assertEquals(MonthCard(2, 81, 1), o.months[1])
        assertEquals(MonthCard(12, null, 0), o.months[11])
    }

    @Test fun `year progress is right at and outside its ends`() {
        assertEquals(listOf(0, 1, 365, 365), listOf(d(1, 1).minusDays(1), d(1, 1), d(12, 31), d(12, 31).plusDays(5)).map(::daysBegun))
        assertEquals("Begins in 1 day", yearProgressText(d(1, 1).minusDays(1)))
        assertEquals("The year is complete", yearProgressText(d(12, 31).plusDays(1)))
    }

    @Test fun `calendar holds every day once under its weekday`() {
        (1..12).map { YearMonth.of(2027, it) }.forEach { m ->
            val weeks = calendarWeeks(m)
            assertEquals((1..m.lengthOfMonth()).map(m::atDay), weeks.flatten().filterNotNull())
            weeks.forEach { w ->
                assertEquals(7, w.size)
                w.forEachIndexed { i, c -> if (c != null) assertEquals(DayOfWeek.of(i + 1), c.dayOfWeek) }
            }
        }
        // February 2027 starts on a Monday and has exactly four weeks.
        assertEquals(4, calendarWeeks(YearMonth.of(2027, 2)).size)
        assertEquals(5, calendarWeeks(YearMonth.of(2027, 1)).size)
    }

    @Test fun `every pixel of the year is its own square and is found by touch`() {
        // A small phone, a big one, and a wide window.
        for (g in listOf(YearGrid(296, 3, 16, 20, 16), YearGrid(911, 3, 42, 60, 42), YearGrid(1312, 6, 32, 40, 32))) {
            val days = generateSequence(d(1, 1)) { it.plusDays(1) }.takeWhile { it.year == 2027 }.toList()
            assertEquals(365, days.map { g.x(it) to g.y(it) }.toSet().size)
            days.forEach {
                assertEquals(it, g.day(g.x(it) + 0.5f, g.y(it) + 0.5f))
                assertEquals(it, g.day(g.x(it) + g.cell - 0.5f, g.y(it) + g.cell - 0.5f))
            }
            assertTrue(days.all { g.x(it) >= 0 && g.x(it) + g.cell <= g.width() && g.y(it) + g.cell <= g.height })
            assertTrue(g.left(2) - g.left(1) > g.monthWidth)
        }
    }
    private fun YearGrid.width() = left(columns) + monthWidth

    @Test fun `touches outside the cells go to the nearest day`() {
        val g = YearGrid(296, 3, 16, 20, 16)
        assertEquals(d(1, 1), g.day(-4f, -4f))
        assertEquals(d(12, 31), g.day(999f, 9999f))
        // The empty cells before the first and after the last of a month, and the space between two months.
        assertEquals(d(1, 1), g.day(g.left(1) + 1f, g.top(1) + 21f))
        assertEquals(d(12, 31), g.day(g.left(12) + g.monthWidth - 1f, g.y(d(12, 31)) + 1f))
        assertEquals(d(1, 10), g.day(g.left(1) + g.monthWidth + 1f, g.y(d(1, 10)) + 1f))
        assertEquals(d(2, 8), g.day(g.left(2) - 1f, g.y(d(2, 8)) + 1f))
    }

    @Test fun `gallery rows are full at every width`() {
        assertEquals(listOf(2, 2, 3, 4, 4, 3), listOf(360 to 1f, 360 to 1.3f, 600 to 1f, 720 to 1f, 1280 to 0.85f, 1280 to 1.3f).map { galleryColumns(it.first, it.second) })
    }

    @Test fun `month summary averages only known days of that month up to today`() {
        val days = mapOf(
            day(d(1, 31), Metric.SCREEN_MIN to 999),
            day(d(2, 1), Metric.SCREEN_MIN to 100, Metric.WORKOUT_MIN to 0),
            day(d(2, 2)),
            day(d(2, 3), Metric.SCREEN_MIN to 201, Metric.WORKOUT_MIN to 40),
            day(d(2, 9), Metric.WATER_ML to 500),
        )
        val s = monthSummary(YearMonth.of(2027, 2), days, mapOf(d(1, 31) to 99, d(2, 1) to 40, d(2, 3) to 61, d(2, 9) to 100), d(2, 3))
        assertEquals(40, s.average) // Without today, which is not over.
        assertEquals(d(2, 3) to 61, s.best)
        assertEquals(MetricSummary(301, 100, 2), s.metrics[Metric.SCREEN_MIN])
        assertEquals(1, s.workouts)
        assertNull(s.metrics[Metric.WATER_ML])
        assertNull(monthSummary(YearMonth.of(2027, 3), days, emptyMap(), d(2, 3)).workouts)
    }

    @Test fun `change knows that less screen time is better`() {
        assertEquals(Change("20m less than January", true), change(100, 120, "January", true, ::minutesText))
        assertEquals(Change("20m less than January", false), change(100, 120, "January", false, ::minutesText))
        assertEquals(Change("1h more than January", false), change(120, 60, "January", true, ::minutesText))
        assertEquals(Change("Same as January", null), change(5, 5, "January", true, ::minutesText))
        assertEquals(Change("Same as January", null), change(2000, 2003, "January", format = ::litresText))
        assertNull(change(5, null, "January", format = ::minutesText))
    }

    @Test fun `open tasks are split at today`() {
        fun t(id: Long, date: LocalDate, done: Boolean = false) = Task(id, date, "q$id", done)
        val days = mapOf(
            day(d(4, 30), tasks = listOf(t(9, d(4, 30)))),
            day(d(5, 9), tasks = listOf(t(3, d(5, 9)))),
            day(d(5, 4), tasks = listOf(t(1, d(5, 4)))),
            day(d(5, 5), tasks = listOf(t(2, d(5, 5)), t(4, d(5, 5), true))),
        )
        val (next, missed) = openTasks(YearMonth.of(2027, 5), days, d(5, 5))
        assertEquals(listOf(2L, 3L), next.map { it.id })
        assertEquals(listOf(1L), missed.map { it.id })
        assertEquals(27, plannableDays(YearMonth.of(2027, 5), d(5, 5)).size)
        assertEquals(0, plannableDays(YearMonth.of(2027, 4), d(5, 5)).size)
    }
}
