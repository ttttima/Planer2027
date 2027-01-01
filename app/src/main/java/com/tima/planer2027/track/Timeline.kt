package com.tima.planer2027.track

import android.app.usage.UsageEvents.Event
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

// Pure functions over time spans, in epoch milliseconds: unit tested, no Android calls.

internal const val MINUTE_MS = 60_000L
internal const val HOUR_MS = 60 * MINUTE_MS

internal data class Span(val start: Long, val end: Long) {
    val length get() = end - start
}

/** Sorted, without overlaps; spans closer than [gap] become one. */
internal fun List<Span>.merged(gap: Long = 0): List<Span> {
    val out = ArrayList<Span>()
    for (s in filter { it.end > it.start }.sortedBy { it.start }) {
        val last = out.lastOrNull()
        if (last != null && s.start - last.end <= gap) out[out.lastIndex] = Span(last.start, maxOf(last.end, s.end)) else out += s
    }
    return out
}

/** The time in both lists. Both must be [merged]. */
internal fun intersect(a: List<Span>, b: List<Span>): List<Span> = buildList {
    var i = 0; var j = 0
    while (i < a.size && j < b.size) {
        val start = maxOf(a[i].start, b[j].start); val end = minOf(a[i].end, b[j].end)
        if (end > start) add(Span(start, end))
        if (a[i].end < b[j].end) i++ else j++
    }
}

/** The time in [a] but not in [b]. Both must be [merged]. */
internal fun subtract(a: List<Span>, b: List<Span>): List<Span> = a.flatMap { s ->
    var from = s.start
    buildList {
        for (cut in b) {
            if (cut.end <= from || cut.start >= s.end) continue
            if (cut.start > from) add(Span(from, cut.start))
            from = cut.end
        }
        if (from < s.end) add(Span(from, s.end))
    }
}

internal fun dayStart(date: LocalDate, zone: ZoneId): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()
internal fun dayOf(time: Long, zone: ZoneId): LocalDate = java.time.Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
internal fun daySpan(date: LocalDate, zone: ZoneId) = Span(dayStart(date, zone), dayStart(date.plusDays(1), zone))

/** Milliseconds of [span] on each local day. */
internal fun splitByDay(span: Span, zone: ZoneId): Map<LocalDate, Long> = buildMap {
    var from = span.start
    while (from < span.end) {
        val day = dayOf(from, zone)
        val to = minOf(span.end, dayStart(day.plusDays(1), zone))
        put(day, to - from)
        from = to
    }
}

internal fun minutesIn(spans: List<Span>, window: Span): Int =
    (spans.sumOf { (minOf(it.end, window.end) - maxOf(it.start, window.start)).coerceAtLeast(0) } / MINUTE_MS).toInt()

// ---- usage events ----

internal data class RawEvent(val type: Int, val pkg: String, val cls: String, val time: Long)

/**
 * [on]: the screen was on. [usable]: on and unlocked. [apps]: in the foreground while usable.
 * [unlocks] is null if the phone reports none (before Android 9, or without a lock screen).
 */
internal class Timeline(val on: List<Span>, val usable: List<Span>, val apps: Map<String, List<Span>>, val unlocks: List<Long>?)

private class Switch {
    private var since: Long? = null
    val isOn get() = since != null
    val spans = ArrayList<Span>()
    fun set(on: Boolean, time: Long) {
        val s = since
        if (on && s == null) since = time
        if (!on && s != null) { spans += Span(s, maxOf(s, time)); since = null }
    }
}

internal fun readTimeline(raw: List<RawEvent>, now: Long): Timeline {
    val events = raw.filter { it.time <= now }.sortedBy { it.time }
    val hasScreen = events.any { it.type == Event.SCREEN_INTERACTIVE || it.type == Event.SCREEN_NON_INTERACTIVE }
    val firstLock = events.firstOrNull { it.type == Event.KEYGUARD_SHOWN || it.type == Event.KEYGUARD_HIDDEN }
    val screen = Switch(); val usable = Switch()
    val activities = HashMap<Pair<String, String>, Switch>()
    // A closed activity reports "stopped" late, when another one of the same class may already be in front.
    val paused = HashMap<Pair<String, String>, Int>()
    val unlocks = ArrayList<Long>()
    var locked = firstLock?.type == Event.KEYGUARD_HIDDEN
    var previous = 0L
    // A phone can log "screen on" before "started up", so after a start the first app in front means it is on.
    var starting = false
    fun allOff(time: Long) { screen.set(false, time); activities.values.forEach { it.set(false, time) }; paused.clear() }
    for (e in events) {
        when (e.type) {
            Event.SCREEN_INTERACTIVE, Event.SCREEN_NON_INTERACTIVE -> starting = false
            Event.DEVICE_STARTUP -> starting = true
            Event.ACTIVITY_RESUMED -> if (starting && hasScreen) screen.set(true, e.time)
        }
        when (e.type) {
            Event.SCREEN_INTERACTIVE -> screen.set(true, e.time)
            Event.SCREEN_NON_INTERACTIVE, Event.DEVICE_SHUTDOWN -> allOff(e.time)
            // Without a shutdown event (empty battery) nothing is known after the last event.
            Event.DEVICE_STARTUP -> { allOff(previous); usable.set(false, previous); locked = firstLock != null }
            Event.KEYGUARD_SHOWN -> locked = true
            Event.KEYGUARD_HIDDEN -> { if (locked) unlocks += e.time; locked = false }
            // The same numbers as MOVE_TO_FOREGROUND and MOVE_TO_BACKGROUND before Android 10.
            Event.ACTIVITY_RESUMED -> activities.getOrPut(e.pkg to e.cls) { Switch() }.set(true, e.time)
            Event.ACTIVITY_PAUSED -> { val key = e.pkg to e.cls; activities[key]?.set(false, e.time); paused[key] = (paused[key] ?: 0) + 1 }
            Event.ACTIVITY_STOPPED -> {
                val key = e.pkg to e.cls; val n = paused[key] ?: 0
                if (n > 0) paused[key] = n - 1 else activities[key]?.set(false, e.time)
            }
        }
        usable.set(screen.isOn && !locked, e.time)
        previous = e.time
    }
    allOff(now); usable.set(false, now)
    val apps = activities.entries.groupBy({ it.key.first }, { it.value.spans }).mapValues { it.value.flatten().merged() }
    // Before Android 9 there are no screen events: any app in front stands for the screen being used.
    val on = if (hasScreen) screen.spans.merged() else apps.values.flatten().merged()
    val use = if (hasScreen) usable.spans.merged() else on
    return Timeline(on, use, apps.mapValues { intersect(it.value, use) }, if (firstLock != null) unlocks else null)
}

// ---- sleep ----

private const val WAKE_UP_MS = 5 * MINUTE_MS
private const val GLANCE_GAP_MS = 30 * MINUTE_MS
private const val MIN_SLEEP_MS = 3 * HOUR_MS
/** Longer than this is a phone nobody used, not a person asleep. */
private const val MAX_SLEEP_MS = 14 * HOUR_MS

/** When a night that ends on [date] can start. */
internal fun nightStart(date: LocalDate, zone: ZoneId): Long = date.minusDays(1).atTime(20, 0).atZone(zone).toInstant().toEpochMilli()

/**
 * Minutes asleep in the night ending on [date], from when the screen was [on] (merged): the longest stretch with the screen off,
 * looking past wake-ups of a few minutes. null if there is none, or if it has not ended yet.
 */
internal fun sleepMinutes(on: List<Span>, date: LocalDate, zone: ZoneId): Int? {
    fun at(hour: Int) = date.atTime(LocalTime.of(hour, 0)).atZone(zone).toInstant().toEpochMilli()
    val night = Span(nightStart(date, zone), at(14))
    class Stretch(val start: Long, val end: Long, val asleep: Long)
    val found = ArrayList<Stretch>()
    var start = night.start; var asleep = 0L; var lastWake = night.start
    // Several glances at the phone close together are one wake-up.
    for (awake in intersect(on, listOf(night)).merged(GLANCE_GAP_MS)) {
        asleep += awake.start - lastWake
        lastWake = awake.end
        found += Stretch(start, awake.start, asleep)
        if (awake.length > WAKE_UP_MS) { start = awake.end; asleep = 0 }
    }
    return found.filter { it.end >= at(3) && it.start < at(9) && it.asleep >= MIN_SLEEP_MS && it.end - it.start <= MAX_SLEEP_MS }
        .maxOfOrNull { it.asleep }?.let { (it / MINUTE_MS).toInt() }
}
