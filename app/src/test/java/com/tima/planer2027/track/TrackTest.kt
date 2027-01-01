package com.tima.planer2027.track

import android.app.usage.UsageEvents.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class TrackTest {
    private val zone = ZoneId.of("Europe/Warsaw")
    private val day = LocalDate.of(2027, 3, 10)
    private val eve = day.minusDays(1)
    private fun at(date: LocalDate, h: Int, m: Int = 0) = LocalDateTime.of(date.year, date.month, date.dayOfMonth, h, m).atZone(zone).toInstant().toEpochMilli()
    private fun span(h1: Int, m1: Int, h2: Int, m2: Int) = Span(at(day, h1, m1), at(day, h2, m2))
    private fun event(type: Int, time: Long, pkg: String = "android", cls: String = "") = RawEvent(type, pkg, cls, time)

    // ---- spans ----
    @Test fun `overlapping and touching spans merge`() {
        assertEquals(listOf(Span(0, 30), Span(40, 50)), listOf(Span(40, 50), Span(10, 30), Span(0, 20), Span(5, 8), Span(7, 7)).merged())
        assertEquals(listOf(Span(0, 50)), listOf(Span(0, 30), Span(40, 50)).merged(gap = 10))
    }

    @Test fun `intersect and subtract`() {
        val a = listOf(Span(0, 10), Span(20, 30)); val b = listOf(Span(5, 22), Span(25, 26))
        assertEquals(listOf(Span(5, 10), Span(20, 22), Span(25, 26)), intersect(a, b))
        assertEquals(listOf(Span(0, 5), Span(22, 25), Span(26, 30)), subtract(a, b))
    }

    @Test fun `split at local midnight, also when the clocks change`() {
        assertEquals(mapOf(eve to 30 * MINUTE_MS, day to 15 * MINUTE_MS), splitByDay(Span(at(eve, 23, 30), at(day, 0, 15)), zone))
        val spring = LocalDate.of(2027, 3, 28)
        assertEquals(23 * HOUR_MS, splitByDay(Span(at(spring.minusDays(1), 23), at(spring.plusDays(1), 1)), zone)[spring])
    }

    // ---- usage events ----
    @Test fun `screen time needs screen on and unlocked, over midnight`() {
        val t = readTimeline(listOf(
            event(Event.KEYGUARD_SHOWN, at(eve, 20)),
            event(Event.SCREEN_INTERACTIVE, at(eve, 23, 40)),
            event(Event.KEYGUARD_HIDDEN, at(eve, 23, 50)),
            event(Event.SCREEN_NON_INTERACTIVE, at(day, 0, 20)),
            event(Event.KEYGUARD_SHOWN, at(day, 0, 21)),
            event(Event.SCREEN_INTERACTIVE, at(day, 3)),
            event(Event.SCREEN_NON_INTERACTIVE, at(day, 3, 1)),
        ), at(day, 12))
        assertEquals(10, minutesIn(t.usable, daySpan(eve, zone)))
        assertEquals(20, minutesIn(t.usable, daySpan(day, zone)))
        assertEquals(listOf(at(eve, 23, 50)), t.unlocks)
        assertEquals(2, t.on.size)
    }

    @Test fun `activities of one app count once and side by side apps do not add screen time`() {
        val t = readTimeline(listOf(
            event(Event.SCREEN_INTERACTIVE, at(day, 10)),
            event(Event.ACTIVITY_RESUMED, at(day, 10), "a", "One"),
            event(Event.ACTIVITY_RESUMED, at(day, 10, 5), "a", "Two"),
            event(Event.ACTIVITY_RESUMED, at(day, 10, 5), "b", "Main"),
            event(Event.ACTIVITY_STOPPED, at(day, 10, 10), "a", "One"),
            event(Event.ACTIVITY_PAUSED, at(day, 10, 20), "a", "Two"),
            // b never reports a pause: the screen going off ends it.
            event(Event.SCREEN_NON_INTERACTIVE, at(day, 10, 30)),
            event(Event.SCREEN_INTERACTIVE, at(day, 11)),
        ), at(day, 11, 10))
        val today = daySpan(day, zone)
        assertEquals(20, minutesIn(t.apps.getValue("a"), today))
        assertEquals(25, minutesIn(t.apps.getValue("b"), today))
        assertEquals(40, minutesIn(t.usable, today))
        assertNull(t.unlocks)
    }

    @Test fun `an empty battery ends the screen at the last event`() {
        val t = readTimeline(listOf(
            event(Event.SCREEN_INTERACTIVE, at(day, 10)),
            event(Event.ACTIVITY_RESUMED, at(day, 10, 5), "a", "One"),
            event(Event.DEVICE_STARTUP, at(day, 15)),
        ), at(day, 16))
        assertEquals(listOf(span(10, 0, 10, 5)), t.usable)
    }

    @Test fun `screen on logged before the start of the phone still counts`() {
        val t = readTimeline(listOf(
            event(Event.SCREEN_INTERACTIVE, at(day, 10)), event(Event.DEVICE_SHUTDOWN, at(day, 10)), event(Event.DEVICE_STARTUP, at(day, 10)),
            event(Event.ACTIVITY_RESUMED, at(day, 10), "a", "One"),
        ), at(day, 10, 30))
        assertEquals(listOf(span(10, 0, 10, 30)), t.usable)
    }

    @Test fun `a late stop of a closed screen does not end its successor of the same class`() {
        val t = readTimeline(listOf(
            event(Event.SCREEN_INTERACTIVE, at(day, 10)),
            event(Event.ACTIVITY_RESUMED, at(day, 10), "a", "One"), event(Event.ACTIVITY_PAUSED, at(day, 10, 5), "a", "One"),
            event(Event.ACTIVITY_RESUMED, at(day, 10, 5), "a", "One"), event(Event.ACTIVITY_STOPPED, at(day, 10, 6), "a", "One"),
            event(Event.ACTIVITY_PAUSED, at(day, 10, 25), "a", "One"),
        ), at(day, 11))
        assertEquals(25, minutesIn(t.apps.getValue("a"), daySpan(day, zone)))
    }

    @Test fun `old Android without screen events uses the apps in front`() {
        val t = readTimeline(listOf(
            event(Event.ACTIVITY_RESUMED, at(day, 10), "a", "One"), event(Event.ACTIVITY_PAUSED, at(day, 10, 10), "a", "One"),
            event(Event.ACTIVITY_RESUMED, at(day, 10, 5), "b", "One"), event(Event.ACTIVITY_PAUSED, at(day, 10, 15), "b", "One"),
        ), at(day, 12))
        assertEquals(15, minutesIn(t.usable, daySpan(day, zone)))
    }

    // ---- sleep ----
    @Test fun `sleep looks past a short wake-up but not a long one`() {
        val evening = Span(at(eve, 19), at(eve, 23)); val morning = span(7, 0, 7, 30)
        assertEquals(8 * 60 - 3, sleepMinutes(listOf(evening, span(3, 0, 3, 3), morning), day, zone))
        assertEquals(5 * 60, sleepMinutes(listOf(evening, span(1, 30, 2, 0), morning), day, zone))
        // Two glances with little in between are 12 minutes awake.
        assertEquals(4 * 60, sleepMinutes(listOf(evening, span(2, 48, 2, 49), span(2, 59, 3, 0), morning), day, zone))
    }

    @Test fun `no sleep is made up`() {
        val evening = Span(at(eve, 19), at(eve, 23))
        assertNull("not over yet", sleepMinutes(listOf(evening), day, zone))
        assertNull("phone not used", sleepMinutes(listOf(Span(at(eve, 10), at(eve, 11)), span(13, 0, 13, 10)), day, zone))
        assertNull("evening out", sleepMinutes(listOf(Span(at(day, 0, 30), at(day, 1)), span(2, 0, 2, 30)), day, zone))
        assertNull("phone away at work", sleepMinutes(listOf(Span(at(eve, 20), at(day, 9, 30)), span(13, 0, 13, 30)), day, zone))
        assertNull(sleepMinutes(emptyList(), day, zone))
    }

    @Test fun `measured sleep of two devices counts once and without time awake`() {
        val night = Span(at(eve, 23), at(day, 7))
        val watch = SleepSession(night, listOf(span(2, 0, 2, 30)))
        assertEquals(mapOf(day to 450), sleepPerDay(listOf(watch), zone))
        assertEquals(mapOf(day to 480), sleepPerDay(listOf(watch, SleepSession(span(1, 0, 6, 0), emptyList())), zone))
    }

    // ---- steps ----
    private val longAgo = at(day.minusDays(9), 8)

    @Test fun `first reading only sets the baseline unless the phone started today`() {
        val now = StepReading(5, 4000, at(day, 12))
        assertEquals(emptyMap<LocalDate, Int>(), newSteps(null, now, longAgo, zone))
        assertEquals(mapOf(day to 4000), newSteps(null, now, at(day, 6), zone))
    }

    @Test fun `steps after a reboot start from zero again`() {
        val last = StepReading(5, 9000, at(day, 9))
        assertEquals(mapOf(day to 300), newSteps(last, StepReading(6, 300, at(day, 12)), at(day, 11), zone))
        // More steps than before the reboot must not look like a small difference.
        assertEquals(mapOf(day to 9100), newSteps(last, StepReading(6, 9100, at(day, 20)), at(day, 10), zone))
        // Rebooted after midnight: nothing belongs to yesterday.
        assertEquals(mapOf(day to 500), newSteps(StepReading(5, 9000, at(eve, 22)), StepReading(6, 500, at(day, 8)), at(day, 7), zone))
    }

    @Test fun `steps over midnight are shared by time and none get lost`() {
        val got = newSteps(StepReading(5, 1000, at(eve, 23, 50)), StepReading(5, 1101, at(day, 0, 5)), longAgo, zone)
        assertEquals(mapOf(eve to 67, day to 34), got)
    }

    @Test fun `zero steps only for a day watched from its start`() {
        assertEquals(mapOf(day to 0), newSteps(StepReading(5, 10, at(eve, 23)), StepReading(5, 10, at(day, 1)), longAgo, zone))
        assertEquals(emptyMap<LocalDate, Int>(), newSteps(StepReading(5, 10, at(day, 9)), StepReading(5, 10, at(day, 10)), longAgo, zone))
    }

    @Test fun `steps after a long silence or a clock set back`() {
        assertEquals(emptyMap<LocalDate, Int>(), newSteps(StepReading(5, 10, at(day.minusDays(3), 9)), StepReading(5, 9999, at(day, 10)), longAgo, zone))
        assertEquals(mapOf(day to 90), newSteps(StepReading(5, 10, at(day, 11)), StepReading(5, 100, at(day, 10)), longAgo, zone))
    }

    // ---- outdoors ----
    @Test fun `outdoors needs a strong sky`() {
        assertTrue(isOutdoors(SkyView(38f, 12, 5f), false))
        assertFalse("by a window", isOutdoors(SkyView(28f, 5, 25f), false))
        assertTrue("under trees", isOutdoors(SkyView(28f, 5, 25f), true))
        assertFalse("inside", isOutdoors(SkyView(18f, 0), true))
        assertTrue("before the first fix", isOutdoors(SkyView(39f, 0), false))
        assertFalse("in a car", isOutdoors(SkyView(40f, 14, 4f, speed = 25f), true))
        assertEquals(35f, signalOf(listOf(10f, 20f, 30f, 35f, 35f, 40f)), 0f)
        assertEquals(0f, signalOf(listOf(40f, 40f, 40f)), 0f)
    }

    @Test fun `receiver stays off when nothing can have changed`() {
        assertEquals(Skip.STILL_INDOORS, skipSample(false, false, 0, 4))
        assertNull(skipSample(false, false, 20, 0))
        assertNull(skipSample(false, true, 0, 0))
        assertNull(skipSample(null, false, 0, 9))
        assertNull("sitting in the park", skipSample(true, false, 0, 5))
        assertEquals(Skip.LYING_STILL, skipSample(true, false, 0, STILL_SAMPLES))
        assertEquals(listOf(true, true, false), (1..3).map { skipSample(false, false, null, it) != null })
    }

    @Test fun `time outdoors between samples`() {
        val now = at(day, 12); val five = 5 * MINUTE_MS
        assertEquals(Span(now - five, now), outdoorSpan(true, true, five, now))
        assertEquals(five / 2, outdoorSpan(false, true, five, now)!!.length)
        assertEquals(now - five, outdoorSpan(true, false, five, now)!!.start)
        assertEquals("a long gap does not count", MAX_CREDIT_MS, outdoorSpan(true, true, 5 * HOUR_MS, now)!!.length)
        assertNull(outdoorSpan(false, false, five, now))
        assertNull(outdoorSpan(null, true, five, now))
        assertNull(outdoorSpan(true, null, five, now))
    }
}
