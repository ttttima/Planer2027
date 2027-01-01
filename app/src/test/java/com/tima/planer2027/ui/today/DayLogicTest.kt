package com.tima.planer2027.ui.today

import com.tima.planer2027.data.DayData
import com.tima.planer2027.data.Goals
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.MetricValue
import com.tima.planer2027.data.ScorePart
import com.tima.planer2027.data.Scoring
import com.tima.planer2027.data.Settings
import com.tima.planer2027.track.Access
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class DayLogicTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun yearEdges() {
        assertEquals("2027 begins tomorrow", yearProgress(d("2026-12-31")).first)
        assertEquals("Day 1 of 365", yearProgress(d("2027-01-01")).first)
        assertEquals("Day 365 of 365" to 1f, yearProgress(d("2027-12-31")))
        assertEquals("2027 is complete" to 1f, yearProgress(d("2028-01-01")))
        assertEquals(d("2027-12-31"), clampToYear(d("2031-05-05")))
    }

    @Test fun questsNeverMoveToADayWithoutAPage() {
        assertNull(nextPlanDay(d("2027-12-31"), today = d("2027-06-01")))
        // On New Year's Eve tomorrow's Today tab will show it.
        assertEquals(d("2028-01-01"), nextPlanDay(d("2027-12-31"), today = d("2027-12-31")))
    }

    @Test fun typedDurations() {
        assertEquals(90, parseDuration("1", "30"))
        assertEquals(90, parseDuration("", "90"))
        assertEquals(0, parseDuration("0", ""))
        assertEquals(1440, parseDuration("24", "0"))
        assertNull(parseDuration("24", "1"))
        assertNull(parseDuration("", ""))
        assertNull(parseDuration("-1", "90"))
    }

    @Test fun typedAmounts() {
        assertEquals(5200, parseAmount(Metric.DISTANCE_M, "5,2"))
        assertEquals(5234, parseAmount(Metric.DISTANCE_M, amountInput(Metric.DISTANCE_M, 5234)))
        assertEquals("10", amountInput(Metric.DISTANCE_M, 10_000))
        assertNull(parseAmount(Metric.DISTANCE_M, "99999999"))
        assertNull(parseAmount(Metric.DISTANCE_M, "1.2.3"))
        assertNull(parseAmount(Metric.STEPS, "999999"))
        assertNull(parseAmount(Metric.STEPS, ""))
    }

    @Test fun trackerNeedsBothAccessAndSwitch() {
        fun state(m: Metric, s: Settings, vararg granted: Access, supported: Set<Access> = Access.entries.toSet()) =
            trackerState(m, s, { it in granted }, { it in supported })
        assertEquals(TrackerState.OFF, state(Metric.OUTDOOR_MIN, Settings(), Access.LOCATION))
        assertEquals(TrackerState.ON, state(Metric.OUTDOOR_MIN, Settings(trackOutdoors = true), Access.LOCATION))
        assertEquals(TrackerState.OFF, state(Metric.STEPS, Settings(), Access.HEALTH_CONNECT))
        assertEquals(TrackerState.ON, state(Metric.STEPS, Settings(useHealthConnect = true), Access.HEALTH_CONNECT))
        assertEquals(TrackerState.UNSUPPORTED, state(Metric.STEPS, Settings(), supported = setOf(Access.USAGE)))
    }

    @Test fun sumExplainsTheTotalWithoutMissingParts() {
        val s = Settings()
        val day = DayData(d("2027-01-01"), mapOf(Metric.WATER_ML to MetricValue(manual = 1000)))
        // Water 7.5 of 15; workout and learned count as 0 of 20; nothing else has data.
        val score = Scoring.score(day, s.goals, s.weights)
        assertEquals("7.5 of 35 points = 21", scoreSum(score))
        assertNull(scoreSum(Scoring.score(DayData(day.date), s.goals, s.weights)))
        assertEquals("No data / 1h", partText(ScorePart.OUTDOOR, day, Goals()))
    }

    @Test fun averageSkipsDaysWithoutScoreAndTheDayItself() {
        val day = d("2027-01-10")
        val scores = mapOf(day to 0, day.minusDays(1) to 80, day.minusDays(7) to 61, day.minusDays(8) to 0)
        assertEquals(71, averageBefore(day, scores))
        assertNull(averageBefore(day, emptyMap()))
    }

    @Test fun everyRankHasALine() = (0..100).forEach { rankLine(Scoring.rank(it).first, d("2027-01-01").plusDays(it.toLong())) }

    @Test fun slowEchoDoesNotUndoTyping() {
        var t = Draft("").typed("a").saving().typed("ab").saving()
        t = t.stored("a")
        assertEquals("ab", t.text)
        t = t.typed("abc").stored("ab")
        assertEquals("abc", t.text)
        assertEquals(true, t.dirty)
    }

    @Test fun changeFromElsewhereShowsUnlessTyping() {
        assertEquals("reply", Draft("old").stored("reply").text)
        assertEquals("mine", Draft("old").typed("mine").stored("reply").text)
        // Also after an own save has come back.
        assertEquals("reply", Draft("").typed("a").saving().stored("a").stored("reply").text)
    }
}
