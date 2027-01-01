package com.tima.planer2027.track

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.edit
import com.tima.planer2027.data.AppUsage
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.YEAR_END
import com.tima.planer2027.data.YEAR_START
import com.tima.planer2027.planer
import java.time.LocalDate
import java.time.ZoneId

/**
 * Screen time is the time the screen was on and unlocked, whatever was open, the launcher included: a glance at the lock
 * screen does not count, and two apps side by side count once. The app list leaves out the launcher and the system UI.
 */
internal object Usage {
    private const val LAST_DAY = "usage_last_day"
    private const val TOP_APPS = 10

    /** Stores screen time, unlocks and apps, and returns the nights estimated from the screen. */
    suspend fun collect(context: Context, zone: ZoneId): Map<LocalDate, Int> {
        if (!Trackers.has(context, Access.USAGE)) return emptyMap()
        val prefs = trackPrefs(context); val repo = context.planer.repo
        val now = System.currentTimeMillis(); val today = dayOf(now, zone)
        // The last day seen was not over then; before the first run, everything Android still remembers.
        val lastSeen = if (prefs.contains(LAST_DAY)) LocalDate.ofEpochDay(prefs.getLong(LAST_DAY, 0)) else null
        val first = maxOf(minOf(lastSeen ?: YEAR_START, today), YEAR_START); val last = minOf(today, YEAR_END)
        if (first > last) return emptyMap()

        // From a day earlier: the night before, and whether the screen was on at midnight.
        val events = query(context, dayStart(first.minusDays(1), zone), now)
        val oldest = events.minOfOrNull { it.time } ?: return emptyMap()
        val timeline = readTimeline(events, now)
        val hidden = launchers(context) + "com.android.systemui" + "android"
        val labels = HashMap<String, String>()
        val nights = HashMap<LocalDate, Int>()

        for (day in generateSequence(first) { it.plusDays(1) }.takeWhile { it <= last }) {
            val window = daySpan(day, zone)
            val minutes = minutesIn(timeline.usable, window)
            if (oldest > window.start && day != today) {
                // Android has forgotten the start of this day. What was stored while it was fresh is better than less.
                val stored = repo.dayNow(day).metrics[Metric.SCREEN_MIN]?.auto
                if (day != lastSeen || stored == null || minutes < stored) continue
            }
            repo.setAuto(day, buildMap {
                put(Metric.SCREEN_MIN, minutes)
                timeline.unlocks?.let { all -> put(Metric.UNLOCKS, all.count { it >= window.start && it < window.end }) }
            })
            repo.setApps(day, timeline.apps.filterKeys { it !in hidden }.mapValues { minutesIn(it.value, window) }.filterValues { it >= 1 }
                .entries.sortedByDescending { it.value }.take(TOP_APPS)
                .map { (pkg, min) -> AppUsage(pkg, labels.getOrPut(pkg) { label(context, pkg) }, min) })
            if (oldest <= nightStart(day, zone)) sleepMinutes(timeline.on, day, zone)?.let { nights[day] = it }
        }
        prefs.edit { putLong(LAST_DAY, today.toEpochDay()) }
        return nights
    }

    /** After moving to a new phone its events say nothing about earlier days, which came over with the data. */
    fun startToday(context: Context, zone: ZoneId) = trackPrefs(context).edit { putLong(LAST_DAY, LocalDate.now(zone).toEpochDay()) }

    internal fun query(context: Context, from: Long, to: Long): List<RawEvent> {
        val events = context.getSystemService(UsageStatsManager::class.java)?.queryEvents(from, to) ?: return emptyList()
        val e = UsageEvents.Event()
        return buildList { while (events.getNextEvent(e)) add(RawEvent(e.eventType, e.packageName.orEmpty(), e.className.orEmpty(), e.timeStamp)) }
    }

    /** The settings app also answers to "home", as an emergency fallback with a negative priority. */
    private fun launchers(context: Context): Set<String> =
        context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .filter { it.priority >= 0 }.mapTo(HashSet()) { it.activityInfo.packageName }

    internal fun label(context: Context, pkg: String): String = try {
        context.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() }
    } catch (_: PackageManager.NameNotFoundException) { pkg }
}
