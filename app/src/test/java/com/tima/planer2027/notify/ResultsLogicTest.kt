package com.tima.planer2027.notify

import com.tima.planer2027.data.DayData
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.MetricValue
import com.tima.planer2027.data.ScorePart
import com.tima.planer2027.data.Scoring
import com.tima.planer2027.data.Settings
import com.tima.planer2027.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ResultsLogicTest {
    private val warsaw = ZoneId.of("Europe/Warsaw")
    private val eleven = LocalTime.of(23, 0)
    private fun now(s: String, zone: ZoneId = warsaw): ZonedDateTime = LocalDateTime.parse(s).atZone(zone)
    private fun day(s: String) = LocalDate.parse(s)

    @Test fun todayUntilTheMinuteThenTomorrow() {
        assertEquals(day("2027-03-10"), nextResults(now("2027-03-10T22:59:59"), eleven)!!.day)
        assertEquals(day("2027-03-11"), nextResults(now("2027-03-10T23:00:00"), eleven)!!.day)
        assertEquals(LocalDateTime.parse("2027-03-11T23:00"), nextResults(now("2027-03-10T23:30:00"), eleven)!!.at)
    }

    @Test fun onlyIn2027() {
        assertEquals(day("2027-01-01"), nextResults(now("2026-08-01T12:00:00"), eleven)!!.day)
        assertEquals(day("2027-12-31"), nextResults(now("2027-12-31T22:00:00"), eleven)!!.day)
        assertNull(nextResults(now("2027-12-31T23:00:00"), eleven))
        assertNull(nextResults(now("2028-02-01T12:00:00"), eleven))
    }

    @Test fun afterMidnightBelongsToTheDayBefore() {
        val late = LocalTime.of(0, 30)
        assertEquals(Planned(day("2027-03-09"), LocalDateTime.parse("2027-03-10T00:30")), nextResults(now("2027-03-10T00:10:00"), late))
        assertEquals(day("2027-03-10"), nextResults(now("2027-03-10T00:30:00"), late)!!.day)
        assertEquals(day("2027-12-31"), nextResults(now("2028-01-01T00:10:00"), late)!!.day)
        assertFalse(isOverdue(Planned(day("2027-03-09"), LocalDateTime.parse("2027-03-10T00:30")), now("2027-03-10T00:10:00")))
    }

    @Test fun timeSkippedByDstStillComesOnce() {
        // Clocks jump from 02:00 to 03:00 on 28 March 2027.
        val gap = LocalTime.of(2, 30)
        val p = nextResults(now("2027-03-28T01:59:00"), gap)!!
        assertEquals(day("2027-03-27"), p.day)
        assertEquals("2027-03-28T03:30", p.at.atZone(warsaw).toLocalDateTime().toString())
        assertEquals(day("2027-03-28"), nextResults(now("2027-03-28T03:30:00"), gap)!!.day)
        // And an hour that comes twice is used once.
        val second = ZonedDateTime.ofLocal(LocalDateTime.parse("2027-10-31T02:10"), warsaw, java.time.ZoneOffset.ofHours(1))
        assertEquals(day("2027-10-31"), nextResults(second, gap)!!.day)
    }

    @Test fun missedResultsAreKeptUntilNoon() {
        val p = Planned(day("2027-03-10"), LocalDateTime.parse("2027-03-10T23:00"))
        assertFalse(isOverdue(p, now("2027-03-10T22:59:00")))
        assertTrue(isOverdue(p, now("2027-03-10T23:00:00")))
        assertTrue(isOverdue(p, now("2027-03-11T08:00:00")))
        assertFalse(isOverdue(p, now("2027-03-11T12:00:00")))
        // Flying east over 23:00.
        assertTrue(isOverdue(p, now("2027-03-10T19:30:00").withZoneSameInstant(ZoneId.of("Asia/Tokyo"))))
    }

    @Test fun widgetAsksThroughTheNight() {
        assertNull(openResultsDay(LocalDateTime.parse("2027-03-10T22:59"), eleven))
        assertEquals(day("2027-03-10"), openResultsDay(LocalDateTime.parse("2027-03-10T23:00"), eleven))
        assertEquals(day("2027-03-10"), openResultsDay(LocalDateTime.parse("2027-03-11T04:59"), eleven))
        assertNull(openResultsDay(LocalDateTime.parse("2027-03-11T05:00"), eleven))
        assertEquals(day("2027-12-31"), openResultsDay(LocalDateTime.parse("2028-01-01T00:30"), eleven))
        assertNull(openResultsDay(LocalDateTime.parse("2028-01-01T23:30"), eleven))
    }

    @Test fun codesNeverCollide() {
        val days = (0L..364).map { day("2027-01-01").plusDays(it) }
        val codes = days.flatMap { d -> (0..3).map { requestCode(d, it) } }
        assertEquals(codes.size, codes.toSet().size)
        assertTrue(codes.min() > 100) // below are the fixed ones of alarms and widget
    }

    @Test fun learnedIsAppended() {
        assertEquals("a", appendLearned(" ", " a "))
        assertEquals("a\nb", appendLearned("a\n", "b "))
        assertEquals("a", appendLearned("a", "  "))
    }

    @Test fun textTellsNumbersAndWhatIsMissing() {
        val s = Settings()
        val d = DayData(
            day("2027-02-03"), mapOf(Metric.WATER_ML to MetricValue(manual = 1500), Metric.SCREEN_MIN to MetricValue(auto = 95)),
            listOf(Task(1, day("2027-02-03"), "x", false)),
        )
        val t = resultsText(d, Scoring.score(d, s.goals, s.weights), s)
        assertTrue(t.title, t.title.startsWith("Day 34: "))
        assertTrue(t.full, "Steps --" in t.full && "Screen 1h 35m" in t.full)
        assertTrue(t.full, "Still missing: 0.5 L of water, workout, 1 quest\nWhat did you learn today?" in t.full)
        val off = s.copy(weights = s.weights + (ScorePart.WORKOUT to 0))
        val l = resultsText(d.copy(learned = "one\ntwo"), Scoring.score(d, s.goals, s.weights), off, saved = true)
        assertTrue(l.title.startsWith("Saved. "))
        assertEquals("Learned: one two", l.line)
        assertFalse("workout," in l.full)
        val empty = DayData(day("2027-01-01"))
        assertEquals("Day 1: no score yet", resultsText(empty, Scoring.score(empty, s.goals, s.weights), s).title)
    }
}
