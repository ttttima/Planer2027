package com.tima.planer2027.track

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit
import com.tima.planer2027.data.YEAR_END
import com.tima.planer2027.data.YEAR_START
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZoneId

/** One reading of the step counter, which counts since boot number [boot]. */
internal data class StepReading(val boot: Int, val steps: Long, val time: Long)

/** After a longer silence nobody can say which day the steps belong to. */
private const val MAX_STEP_GAP_MS = 36 * HOUR_MS

/**
 * New steps per day since [last]. Steps over midnight are shared out by time. A day is present with 0 only if it was
 * watched from its start, so that 0 always means "no steps" and not "unknown".
 */
internal fun newSteps(last: StepReading?, now: StepReading, bootTime: Long, zone: ZoneId): Map<LocalDate, Int> {
    val today = dayOf(now.time, zone)
    val count: Long; val since: Long
    when {
        last == null -> {
            // Steps since boot are today's only if the phone started today.
            if (bootTime < dayStart(today, zone)) return emptyMap()
            count = now.steps; since = bootTime
        }
        last.boot != now.boot -> { count = now.steps; since = maxOf(last.time, bootTime) }
        now.steps < last.steps -> { count = now.steps; since = last.time }
        else -> { count = now.steps - last.steps; since = last.time }
    }
    val span = Span(minOf(since, now.time), now.time)
    if (span.length > MAX_STEP_GAP_MS) return emptyMap()
    val parts = splitByDay(span, zone).ifEmpty { mapOf(today to 1L) }
    val total = parts.values.sum()
    val shares = parts.mapValuesTo(LinkedHashMap()) { (_, ms) -> (count * ms / total).toInt() }
    val lastDay = shares.keys.last()
    shares[lastDay] = shares.getValue(lastDay) + (count - shares.values.sumOf { it.toLong() }).toInt()
    val watchedFrom = last?.time ?: Long.MAX_VALUE
    return shares.filter { (day, n) -> n > 0 || watchedFrom < dayStart(day, zone) }
}

internal object Steps {
    private val main = Handler(Looper.getMainLooper())
    private var keepAlive: SensorEventListener? = null

    private fun sensor(context: Context): Pair<SensorManager, Sensor>? {
        val manager = context.applicationContext.getSystemService(SensorManager::class.java) ?: return null
        return manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)?.let { manager to it }
    }

    fun supported(context: Context) = sensor(context) != null

    /** Some phones count only while an app listens, so one listener stays for as long as the process lives. */
    @Synchronized
    fun listen(context: Context) {
        if (keepAlive != null || !Trackers.has(context, Access.STEPS)) return
        val (manager, sensor) = sensor(context) ?: return
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) = Unit
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL, main)) keepAlive = listener
    }

    /** Steps since boot; null if the sensor does not answer. */
    suspend fun read(context: Context): Long? {
        if (!Trackers.has(context, Access.STEPS)) return null
        val (manager, sensor) = sensor(context) ?: return null
        val answer = CompletableDeferred<Long>()
        // A new listener is told the current count at once.
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) { answer.complete(event.values[0].toLong()) }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        return try {
            if (!manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_FASTEST, main)) null
            else withTimeoutOrNull(3_000) { answer.await() }
        } finally {
            manager.unregisterListener(listener)
        }
    }

    /** Reads the sensor and returns the totals of the days that changed. */
    suspend fun collect(context: Context, zone: ZoneId): Map<LocalDate, Int> {
        val steps = read(context) ?: return emptyMap()
        val prefs = trackPrefs(context)
        val boot = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
        val now = StepReading(boot, steps, System.currentTimeMillis())
        val last = if (prefs.contains("steps_time")) StepReading(prefs.getInt("steps_boot", 0), prefs.getLong("steps_value", 0), prefs.getLong("steps_time", 0)) else null
        val added = newSteps(last, now, now.time - SystemClock.elapsedRealtime(), zone)
        val oldest = dayOf(now.time, zone).minusDays(3)
        // Baseline and totals are saved together, so steps are never counted twice or lost in between.
        prefs.edit(commit = true) {
            putInt("steps_boot", boot); putLong("steps_value", steps); putLong("steps_time", now.time)
            added.forEach { (day, n) -> putInt(key(day), prefs.getInt(key(day), 0) + n) }
            prefs.all.keys.filter { it.startsWith(DAY) && it.removePrefix(DAY).toLong() < oldest.toEpochDay() }.forEach { remove(it) }
        }
        return generateSequence(oldest) { it.plusDays(1) }.take(4)
            .filter { it in YEAR_START..YEAR_END && prefs.contains(key(it)) }.associateWith { prefs.getInt(key(it), 0) }
    }

    private const val DAY = "steps_day_"
    private fun key(day: LocalDate) = DAY + day.toEpochDay()
}
